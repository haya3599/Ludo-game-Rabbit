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

    private enum Screen { MENU, MATCH, RESULTS }

    private final EffectSettings settings;
    private final LineProvider lineProvider;
    private final Object lock = new Object();
    private final ArrayDeque<Sound> queued = new ArrayDeque<>();
    private Screen screen = Screen.MENU;
    private boolean closed;
    private int matchVersion;
    private Narration narration;

    /** A single cancellable narration, mixed on the existing PCM worker. */
    static final class Narration implements AutoCloseable {
        private final String resource;
        private volatile boolean cancelled;
        private Voice voice;

        Narration(String resource) {
            this.resource = resource;
        }

        boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void close() {
            cancelled = true;
        }
    }

    Narration narrate(String resource) {
        Narration next = new Narration(resource);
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
        this.settings = settings;
        this.lineProvider = lineProvider;
        Thread worker = new Thread(this::runMixer, "Ludo audio");
        worker.setDaemon(true);
        worker.start();
    }

    public void play(Sound sound) {
        synchronized (lock) {
            if (closed || sound == Sound.MUSIC || sound == Sound.COMPLETE || !effectsAudible(settings.get())) return;
            Screen destination = sound == Sound.GOODBYE ? Screen.MENU : Screen.MATCH;
            if (sound != Sound.CLICK && screen != destination) return;
            if (queued.size() >= MAX_QUEUED) queued.removeFirst();
            queued.addLast(sound);
            lock.notifyAll();
        }
    }

    public void startMatch() {
        synchronized (lock) {
            if (screen == Screen.MATCH || closed) return;
            screen = Screen.MATCH;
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
            if (!effectsAudible(settings.get())) {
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
        int musicFrame = 0;
        try {
            while (true) {
                List<Sound> newSounds;
                EffectSettings.Values values;
                boolean musicRequested;
                boolean flush;
                boolean keepOutput;
                Narration speech;
                synchronized (lock) {
                    if (closed) return;
                    flush = version != matchVersion;
                    if (flush) {
                        voices.clear();
                        lastPlayed.clear();
                        musicFrame = 0;
                        version = matchVersion;
                    }
                    values = settings.get();
                    if (!effectsAudible(values)) voices.clear();
                    if (narration != null && (narration.cancelled || !effectsAudible(values))) stopNarration();
                    speech = narration;
                    musicRequested = screen == Screen.MATCH && !values.muted() && values.music() && values.musicVolume() > 0;
                    keepOutput = screen == Screen.RESULTS;
                    if (!flush && speech == null && voices.isEmpty() && queued.isEmpty() && !musicRequested) {
                        lock.wait();
                        continue;
                    }
                    newSounds = List.copyOf(queued);
                    queued.clear();
                }
                if (flush && line != null) {
                    if (keepOutput) {
                        // Drop queued match audio and start the celebration on the already open device.
                        line.flush();
                    } else {
                        line.close();
                        line = null;
                    }
                }

                for (Sound sound : newSounds) {
                    long now = System.nanoTime();
                    long previous = lastPlayed.getOrDefault(sound, now - 100_000_000L);
                    if (sound != Sound.STEP && now - previous < 32_000_000L) continue;
                    lastPlayed.put(sound, now);
                    short[] wave = samples.computeIfAbsent(sound, AudioManager::load);
                    if (wave.length == 0) continue;
                    if (voices.size() == MAX_VOICES) voices.remove(0);
                    voices.add(new Voice(wave));
                }
                short[] music = musicRequested ? samples.computeIfAbsent(Sound.MUSIC, AudioManager::load) : null;
                if (music != null && music.length == 0) {
                    music = null;
                    synchronized (lock) {
                        if (speech == null && narration == null && voices.isEmpty() && queued.isEmpty() && !closed)
                            lock.wait();
                    }
                }
                if (speech != null && speech.voice == null && !speech.cancelled) {
                    speech.voice = new Voice(decode(AudioManager.class.getResourceAsStream(speech.resource)));
                }
                if (speech != null && (speech.cancelled || speech.voice.finished())) {
                    synchronized (lock) {
                        if (narration == speech) stopNarration();
                    }
                    speech = null;
                }
                if (music == null && voices.isEmpty() && speech == null) continue;
                if (line == null) {
                    line = lineProvider.open();
                    line.open(FORMAT, buffer.length * 2);
                    line.start();
                }
                Arrays.fill(mixed, 0);
                for (Voice voice : voices) voice.mix(mixed, values.effectsVolume() / 100.0);
                voices.removeIf(Voice::finished);
                if (speech != null && !speech.cancelled) {
                    speech.voice.mix(mixed, values.effectsVolume() / 100.0);
                }
                for (int index = 0; index < FRAME_COUNT; index++) {
                    if (music != null) {
                        mixed[index] += (int) (music[musicFrame] * values.musicVolume() / 100.0);
                        musicFrame = (musicFrame + 1) % music.length;
                    }
                    int sample = Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, mixed[index]));
                    buffer[index * 2] = (byte) sample;
                    buffer[index * 2 + 1] = (byte) (sample >> 8);
                }
                line.write(buffer, 0, buffer.length);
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

    private static short[] load(Sound sound) {
        return decode(AudioManager.class.getResourceAsStream(resource(sound)));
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

        void mix(int[] output, double volume) {
            for (int i = 0; i < output.length && !finished(); i++) {
                int sample = samples[position++];
                output[i] += (int) (sample * volume);
            }
        }

        boolean finished() {
            return position == samples.length;
        }
    }
}
