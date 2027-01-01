package View;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** One background PCM mixer for short cues and optional music. */
public final class AudioManager implements AutoCloseable {
    public enum Sound {
        DICE_ROLL, DICE_SETTLE, SIX, EXTRA_TURN, SELECT, STEP, CASTLE_EXIT, LAND, CAPTURE,
        BLOCK_CREATE, BLOCK_BREAK, PROTECT, QUESTION, CORRECT, INCORRECT, SURPRISE,
        BENEFIT, PENALTY, TURN, NO_MOVE, CLICK, START, GOODBYE, HOME_ENTRY, HOME, VICTORY, COMPLETE, MUSIC
    }

    static final AudioFormat FORMAT = new AudioFormat(22_050, 16, 1, true, false);
    private static final int FRAME_COUNT = 256;
    private static final int MAX_VOICES = 4;
    private static final int MAX_QUEUED = 12;
    private static final double DUCK_ATTACK = FRAME_COUNT / (FORMAT.getSampleRate() * .025);
    private static final double DUCK_RELEASE = FRAME_COUNT / (FORMAT.getSampleRate() * .18);

    private enum Screen { MENU, MATCH, RESULTS }

    private final EffectSettings settings;
    private final LineProvider lineProvider;
    private final Function<String, short[]> sampleLoader;
    private final Object lock = new Object();
    private final ArrayDeque<Sound> queued = new ArrayDeque<>();
    private Screen screen = Screen.MENU;
    private boolean closed;
    private int matchVersion;
    private int muteVersion;
    private Narration narration;

    /** A single cancellable narration, mixed on the existing PCM worker. */
    final class Narration implements AutoCloseable {
        private final String resource;
        private final boolean royal;
        private volatile boolean cancelled;
        private Voice voice;

        Narration(String resource, boolean royal) {
            this.resource = resource;
            this.royal = royal;
        }

        boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void close() {
            synchronized (lock) {
                cancelled = true;
                lock.notifyAll();
            }
        }
    }

    Narration narrate(String resource) {
        Narration next = new Narration(resource, true);
        synchronized (lock) {
            stopNarration();
            if (screen == Screen.MATCH && !closed && effectsAudible(settings.get())) {
                narration = next;
                lock.notifyAll();
            } else {
                next.close();
            }
        }
        return next;
    }

    private void stopNarration() {
        if (narration != null) narration.close();
        narration = null;
    }

    @FunctionalInterface
    interface LineProvider {
        SourceDataLine open() throws LineUnavailableException;
    }

    public AudioManager(EffectSettings settings) {
        this(settings, () -> AudioSystem.getSourceDataLine(FORMAT));
    }

    AudioManager(EffectSettings settings, LineProvider lineProvider) {
        this(settings, lineProvider, resource -> decode(AudioManager.class.getResourceAsStream(resource)));
    }

    AudioManager(EffectSettings settings, LineProvider lineProvider, Function<String, short[]> sampleLoader) {
        this.settings = settings;
        this.lineProvider = lineProvider;
        this.sampleLoader = sampleLoader;
        Thread worker = new Thread(this::runMixer, "Ludo audio");
        worker.setDaemon(true);
        worker.start();
    }

    public void play(Sound sound) {
        synchronized (lock) {
            if (closed || sound == Sound.MUSIC || sound == Sound.COMPLETE || !effectsAudible(settings.get())) return;
            Screen destination = sound == Sound.GOODBYE ? Screen.MENU : Screen.MATCH;
            if (sound != Sound.CLICK && screen != destination) return;
            if (sound == Sound.START || sound == Sound.GOODBYE) {
                if (narration == null || narration.cancelled) {
                    narration = new Narration(resource(sound), false);
                    lock.notifyAll();
                }
                return;
            }
            if (queued.size() >= MAX_QUEUED) queued.removeFirst();
            queued.addLast(sound);
            lock.notifyAll();
        }
    }

    public void startMatch() {
        synchronized (lock) {
            if (screen == Screen.MATCH || closed) return;
            screen = Screen.MATCH;
            stopNarration();
            matchVersion++;
            queued.clear();
            lock.notifyAll();
        }
    }

    /** Switch the game mix to the one-shot results cue. */
    public void finishMatch() {
        finishMatch(true);
    }

    void finishMatch(boolean playCelebration) {
        synchronized (lock) {
            if (screen != Screen.MATCH || closed) return;
            screen = Screen.RESULTS;
            stopNarration();
            matchVersion++;
            queued.clear();
            if (playCelebration && effectsAudible(settings.get())) queued.addLast(Sound.COMPLETE);
            lock.notifyAll();
        }
    }

    /** Stop cues on navigation, including the completion cue on the results screen. */
    public void leaveMatch() {
        synchronized (lock) {
            screen = Screen.MENU;
            stopNarration();
            matchVersion++;
            queued.clear();
            lock.notifyAll();
        }
    }

    void settingsChanged() {
        synchronized (lock) {
            EffectSettings.Values values = settings.get();
            if (values.muted()) muteVersion++;
            if (!effectsAudible(values)) {
                queued.clear();
                stopNarration();
            }
            lock.notifyAll();
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            closed = true;
            stopNarration();
            queued.clear();
            lock.notifyAll();
        }
    }

    static boolean effectsAudible(EffectSettings.Values values) {
        return !values.muted() && values.effects() && values.effectsVolume() > 0;
    }

    private void runMixer() {
        Map<Sound, short[]> samples = new EnumMap<>(Sound.class);
        samples.put(Sound.COMPLETE, load(Sound.COMPLETE));
        Map<Sound, Long> lastPlayed = new EnumMap<>(Sound.class);
        List<Voice> voices = new ArrayList<>(MAX_VOICES);
        int[] mixed = new int[FRAME_COUNT];
        byte[] buffer = new byte[FRAME_COUNT * 2];
        SourceDataLine line = null;
        int version = -1;
        int lastMuteVersion = 0;
        int musicFrame = 0;
        double duck = 0;
        try {
            while (true) {
                List<Sound> newSounds;
                EffectSettings.Values values;
                boolean musicRequested;
                boolean flush;
                boolean discardOutput;
                boolean keepOutput;
                Narration speech;
                synchronized (lock) {
                    if (closed) return;
                    flush = version != matchVersion;
                    if (flush) {
                        voices.clear();
                        lastPlayed.clear();
                        musicFrame = 0;
                        duck = 0;
                        version = matchVersion;
                    }
                    values = settings.get();
                    if (!effectsAudible(values)) voices.clear();
                    if (narration != null && (narration.cancelled || !effectsAudible(values))) stopNarration();
                    speech = narration;
                    musicRequested = screen == Screen.MATCH && !values.muted() && values.music() && values.musicVolume() > 0;
                    keepOutput = screen == Screen.RESULTS;
                    discardOutput = lastMuteVersion != muteVersion;
                    lastMuteVersion = muteVersion;
                    if (!flush && !discardOutput && speech == null && voices.isEmpty()
                            && queued.isEmpty() && !musicRequested) {
                        lock.wait();
                        continue;
                    }
                    newSounds = List.copyOf(queued);
                    queued.clear();
                }
                if (flush || discardOutput) {
                    if (line != null && flush && !keepOutput) {
                        line.close();
                        line = null;
                    } else if (line != null) {
                        // Only mute and screen transitions discard the mixed queue.
                        line.flush();
                    }
                }

                for (Sound sound : newSounds) {
                    long now = System.nanoTime();
                    long previous = lastPlayed.getOrDefault(sound, now - 100_000_000L);
                    if (sound != Sound.STEP && now - previous < 32_000_000L) continue;
                    lastPlayed.put(sound, now);
                    short[] wave = samples.computeIfAbsent(sound, this::load);
                    if (wave.length == 0) continue;
                    if (voices.size() == MAX_VOICES) voices.remove(0);
                    voices.add(new Voice(wave));
                }
                short[] music = musicRequested ? samples.computeIfAbsent(Sound.MUSIC, this::load) : null;
                if (music != null && music.length == 0) music = null;
                if (speech != null && speech.voice == null && !speech.cancelled) {
                    speech.voice = new Voice(sampleLoader.apply(speech.resource));
                }
                if (speech != null && (speech.cancelled || speech.voice == null || speech.voice.finished())) {
                    synchronized (lock) {
                        if (narration == speech) narration = null;
                    }
                    speech = null;
                }
                if (music == null && voices.isEmpty() && speech == null) {
                    duck = 0;
                    synchronized (lock) {
                        if (musicRequested && !closed && matchVersion == version && muteVersion == lastMuteVersion
                                && narration == null && queued.isEmpty()) lock.wait();
                    }
                    continue;
                }
                Arrays.fill(mixed, 0);
                double nextDuck = speech != null && speech.royal
                        ? Math.min(1, duck + DUCK_ATTACK) : Math.max(0, duck - DUCK_RELEASE);
                double effects = values.effectsVolume() / 100.0;
                // Interpolate within the PCM block so changes in the backing mix do not click.
                for (Voice voice : voices) voice.mix(mixed, effects * (1 - .65 * duck),
                        effects * (1 - .65 * nextDuck));
                if (speech != null) speech.voice.mix(mixed, effects, effects);
                double musicVolume = values.musicVolume() / 100.0;
                int nextMusicFrame = musicFrame;
                for (int index = 0; index < FRAME_COUNT; index++) {
                    if (music != null) {
                        double level = duck + (nextDuck - duck) * index / FRAME_COUNT;
                        mixed[index] += (int) (music[nextMusicFrame] * musicVolume * (1 - .75 * level));
                        nextMusicFrame = (nextMusicFrame + 1) % music.length;
                    }
                    int sample = Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, mixed[index]));
                    buffer[index * 2] = (byte) sample;
                    buffer[index * 2 + 1] = (byte) (sample >> 8);
                }
                if (line == null) {
                    line = lineProvider.open();
                    line.open(FORMAT, buffer.length * 2);
                    line.start();
                }
                synchronized (lock) {
                    if (closed || matchVersion != version || muteVersion != lastMuteVersion
                            || settings.get().muted() || speech != null && speech.cancelled) continue;
                }
                // Already submitted speech drains in FIFO order with its backing. Flushing here
                // would discard music and effects from the same PCM frames.
                int submitted = line.write(buffer, 0, buffer.length) / FORMAT.getFrameSize();
                for (Voice voice : voices) voice.advance(submitted);
                voices.removeIf(Voice::finished);
                if (speech != null) speech.voice.advance(submitted);
                if (music != null) musicFrame = (musicFrame + submitted) % music.length;
                duck += (nextDuck - duck) * submitted / FRAME_COUNT;
            }
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException ignored) {
            // A missing or inaccessible audio device must not interrupt the game.
            close();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            if (line != null) line.close();
        }
    }

    static String resource(Sound sound) {
        return "/audio/" + sound.name().toLowerCase(Locale.ROOT) + ".wav";
    }

    private short[] load(Sound sound) {
        return sampleLoader.apply(resource(sound));
    }

    static short[] decode(InputStream resource) {
        if (resource == null) return new short[0];
        try (InputStream input = new BufferedInputStream(resource);
             AudioInputStream wave = AudioSystem.getAudioInputStream(input)) {
            if (!wave.getFormat().matches(FORMAT)) return new short[0];
            byte[] bytes = wave.readAllBytes();
            short[] result = new short[bytes.length / 2];
            for (int i = 0; i < result.length; i++) {
                result[i] = (short) ((bytes[2 * i] & 0xff) | (bytes[2 * i + 1] << 8));
            }
            return result;
        } catch (IOException | UnsupportedAudioFileException exception) {
            return new short[0];
        }
    }

    private static final class Voice {
        private final short[] samples;
        private int position;

        Voice(short[] samples) {
            this.samples = samples;
        }

        void mix(int[] output, double volume, double endVolume) {
            double step = (endVolume - volume) / output.length;
            for (int i = 0; i < output.length && position + i < samples.length; i++) {
                int sample = samples[position + i];
                output[i] += (int) (sample * (volume + step * i));
            }
        }

        void advance(int frames) {
            position += Math.min(frames, samples.length - position);
        }

        boolean finished() {
            return position == samples.length;
        }
    }
}
