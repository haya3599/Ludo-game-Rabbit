package View;

import Model.BoardGeometry;
import Model.GameplayEvent;
import Model.GridPoint;
import Model.RoyalOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.sound.sampled.SourceDataLine;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static View.AudioManager.Sound.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class AudioNarrationMixerTest {
    private static final int FRAMES = 256;
    private static final String PUCK = "/puck.wav";
    private static final String REPLACEMENT = "/replacement.wav";
    private static final String NEWEST = "/newest.wav";

    @Test
    void puckInterruptsStartAndRejectsAnotherStartWhileSpeaking() throws Exception {
        try (var mixer = new Mixer(false)) {
            mixer.audio.startMatch();
            mixer.audio.play(START);
            mixer.output.expectBlock(8_000);

            SwingUtilities.invokeAndWait(() -> {
                mixer.audio.narrate(PUCK);
                mixer.audio.play(START);
            });
            mixer.output.advance();
            for (int block = 0; block < 5; block++) {
                mixer.output.expectBlock(5_000);
                mixer.output.advance();
            }
            mixer.audio.play(STEP);
            short[] backing = mixer.output.block();
            assertEquals(350, backing[0]);
            assertTrue(backing[FRAMES - 1] > backing[0] && backing[FRAMES - 1] < 1_000);
        }
    }

    @Test
    void musicAndEffectsDuckAndRecoverGraduallyAroundSpeech() throws Exception {
        try (var mixer = new Mixer(true)) {
            mixer.audio.startMatch();
            mixer.output.expectBlock(2_000);
            mixer.audio.play(STEP);
            mixer.output.advance();
            mixer.output.expectBlock(3_000);

            var speech = mixer.audio.narrate(PUCK);
            mixer.output.advance();
            short[] attack = mixer.output.block();
            assertEquals(8_000, attack[0]);
            assertTrue(attack[FRAMES - 1] < attack[0]);
            mixer.output.advance();
            for (int block = 1; block < 5; block++) {
                short[] during = mixer.output.block();
                if (block >= 3) assertEquals(5_850, during[0]);
                mixer.output.advance();
            }
            short[] release = mixer.output.block();
            assertEquals(850, release[0]);
            assertTrue(release[FRAMES - 1] > release[0]);
            for (int block = 0; block < 16; block++) {
                mixer.output.advance();
                short[] next = mixer.output.block();
                assertTrue(next[0] >= release[0] && next[0] <= 3_000);
                release = next;
            }
            assertEquals(3_000, release[0]);
            assertEquals(3_000, release[FRAMES - 1]);

            speech.close();
            mixer.output.advance();
            mixer.output.expectBlock(3_000);
        }
    }

    @Test
    void closingDialogStopsSubmittingSpeechAndLeavesOnlyTheBackingTrack() throws Exception {
        try (var mixer = new Mixer(true)) {
            mixer.audio.startMatch();
            mixer.output.expectBlock(2_000);
            var speech = mixer.audio.narrate(PUCK);
            mixer.output.advance();
            assertTrue(mixer.output.block()[0] > 5_000);

            SwingUtilities.invokeAndWait(speech::close);
            assertTrue(speech.isCancelled());
            mixer.output.advance();
            short[] next = mixer.output.block();
            assertTrue(next[0] > 0 && next[0] < 2_000);
            assertTrue(next[FRAMES - 1] > next[0]);
        }
    }

    @Test
    void continuingAnAudibleRoyalResultCancelsSpeechAndRestoresTheBoardAndMusic() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        try (var mixer = new Mixer(true)) {
            mixer.audio.startMatch();
            mixer.output.expectBlock(2_000);
            SwingUtilities.invokeAndWait(() -> {
                JFrame window = new JFrame();
                GameScreen screen = new GameScreen(List.of(), BoardGeometry.easy(), mixer.settings, mixer.audio);
                window.setContentPane(screen);
                window.setSize(900, 640);
                try {
                    window.setVisible(true);
                    var originalShade = window.getGlassPane();
                    var cue = new GameplayEvent.Cue(GameplayEvent.Type.CORRECT, new GridPoint(0, 0),
                            "Correct answer!", new RoyalOutcome(RoyalOutcome.Kind.CORRECT, 2));
                    RoyalPresentationTest.inspectDialog(window, "Royal Event", () -> screen.showRoyalEvent(cue),
                            dialog -> {
                                mixer.output.advance();
                                try {
                                    assertTrue(mixer.output.block()[0] > 5_000, "The modal must be speaking.");
                                } catch (InterruptedException exception) {
                                    Thread.currentThread().interrupt();
                                    throw new AssertionError(exception);
                                }
                                JButton next = RoyalPresentationTest.button(dialog, JButton.class, "Continue");
                                next.doClick(0);
                                assertFalse(dialog.isShowing());
                            });
                    assertSame(originalShade, window.getGlassPane());
                    mixer.output.advance();
                    try {
                        short[] recovery = mixer.output.block();
                        assertTrue(recovery[0] > 0 && recovery[0] < 2_000);
                        assertTrue(recovery[FRAMES - 1] > recovery[0]);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(exception);
                    }
                } finally {
                    window.dispose();
                }
            });
        }
    }

    @Test
    void rapidReplacementKeepsOnlyNewestSpeechAndOldHandlesCannotCancelIt() throws Exception {
        try (var mixer = new Mixer(false)) {
            mixer.audio.startMatch();
            var first = mixer.audio.narrate(PUCK);
            mixer.output.expectBlock(5_000);

            var second = mixer.audio.narrate(REPLACEMENT);
            var newest = mixer.audio.narrate(NEWEST);
            first.close();
            second.close();
            assertTrue(first.isCancelled());
            assertTrue(second.isCancelled());
            assertFalse(newest.isCancelled());
            mixer.output.advance();
            mixer.output.expectBlock(7_000);
        }
    }

    @Test
    void muteCancelsSpeechAndFlushesWithoutResumingItOnUnmute() throws Exception {
        try (var mixer = new Mixer(false)) {
            mixer.audio.startMatch();
            var speech = mixer.audio.narrate(PUCK);
            mixer.output.expectBlock(5_000);

            mixer.settings.set(values(true, false));
            mixer.audio.settingsChanged();
            mixer.output.advance();
            mixer.output.expect("flush");
            assertTrue(speech.isCancelled());
            assertTrue(mixer.audio.narrate(REPLACEMENT).isCancelled());
            mixer.audio.play(START);
            mixer.settings.set(values(false, false));
            mixer.audio.settingsChanged();
            mixer.audio.play(STEP);
            mixer.output.expectBlock(1_000);
        }
    }

    @Test
    void resultsLeaveAndRematchDiscardPriorSpeechAndReleaseTheDevice() throws Exception {
        try (var mixer = new Mixer(false)) {
            mixer.audio.startMatch();
            var speech = mixer.audio.narrate(PUCK);
            mixer.output.expectBlock(5_000);

            mixer.audio.finishMatch();
            mixer.output.advance();
            mixer.output.expect("flush");
            mixer.output.expectBlock(9_000);
            assertTrue(speech.isCancelled());

            mixer.audio.leaveMatch();
            mixer.audio.play(GOODBYE);
            mixer.output.advance();
            mixer.output.expect("close");
            mixer.output.expectBlock(8_500);

            mixer.audio.startMatch();
            mixer.audio.play(START);
            mixer.output.advance();
            mixer.output.expect("close");
            mixer.output.expectBlock(8_000);

            var rematchSpeech = mixer.audio.narrate(PUCK);
            mixer.output.advance();
            mixer.output.expectBlock(5_000);
            mixer.audio.leaveMatch();
            mixer.audio.play(GOODBYE);
            mixer.output.advance();
            mixer.output.expect("close");
            mixer.output.expectBlock(8_500);
            assertTrue(rematchSpeech.isCancelled());

            mixer.audio.close();
            mixer.output.advance();
            mixer.output.expect("close");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void cancellationPreservesQueuedNumberedMusicAndAShortEffect(boolean replace) throws Exception {
        try (var mixer = new Mixer(true, true, false)) {
            mixer.audio.startMatch();
            short[] first = mixer.output.block();
            assertArrayEquals(numbered(2_000, FRAMES), first);
            mixer.audio.play(STEP);
            var speech = mixer.audio.narrate(PUCK);
            mixer.output.advance();
            short[] second = mixer.output.block();
            double attack = FRAMES / (AudioManager.FORMAT.getSampleRate() * .025);
            for (int i = 0; i < FRAMES; i++) {
                double duck = attack * i / FRAMES;
                int music = (int) ((2_000 + FRAMES + i) * (1 - .75 * duck));
                int effect = i < 31 ? (int) ((1_000 + i) * (1 - .65 * duck)) : 0;
                assertEquals(5_000 + music + effect, second[i]);
            }
            if (replace) mixer.audio.narrate(NEWEST);
            else speech.close();
            mixer.output.advance();
            short[] third = mixer.output.block();
            double endDuck = replace ? Math.min(1, 2 * attack)
                    : Math.max(0, attack - FRAMES / (AudioManager.FORMAT.getSampleRate() * .18));
            for (int i = 0; i < FRAMES; i++) {
                double duck = attack + (endDuck - attack) * i / FRAMES;
                int music = (int) ((2_000 + 2 * FRAMES + i) * (1 - .75 * duck));
                assertEquals((replace ? 7_000 : 0) + music, third[i]);
            }
            mixer.output.assertRetained(first, second, third);
        }
    }

    @Test
    void cancellationAfterRenderingRetriesMusicAndTheEntireShortEffect() throws Exception {
        try (var mixer = new Mixer(true, true, true)) {
            mixer.audio.startMatch();
            mixer.audio.play(STEP);
            var speech = mixer.audio.narrate(PUCK);
            mixer.output.setup.countDown();
            assertTrue(mixer.output.opening.await(5, TimeUnit.SECONDS));

            SwingUtilities.invokeAndWait(speech::close);
            mixer.output.allowOpen.countDown();
            short[] expected = numbered(2_000, FRAMES);
            for (int index = 0; index < 31; index++) expected[index] += (short) (1_000 + index);
            short[] first = mixer.output.block();
            assertArrayEquals(expected, first);
            mixer.output.advance();
            short[] second = mixer.output.block();
            assertArrayEquals(numbered(2_000 + FRAMES, FRAMES), second);
            mixer.output.assertRetained(first, second);
        }
    }

    private static EffectSettings.Values values(boolean muted, boolean music) {
        return new EffectSettings.Values(muted, true, music, 100, 100, 100, false, true);
    }

    private static short[] tone(int sample, int blocks) {
        short[] data = new short[FRAMES * blocks];
        Arrays.fill(data, (short) sample);
        return data;
    }

    private static short[] numbered(int start, int frames) {
        short[] data = new short[frames];
        for (int index = 0; index < frames; index++) data[index] = (short) (start + index);
        return data;
    }

    private static final class Mixer implements AutoCloseable {
        private final EffectSettings settings = EffectSettings.inMemory();
        private final SteppedOutput output;
        private final AudioManager audio;

        Mixer(boolean music) {
            this(music, false, false);
        }

        Mixer(boolean music, boolean numberedBacking, boolean gateOpen) {
            output = new SteppedOutput(gateOpen);
            settings.set(values(false, music));
            audio = new AudioManager(settings, () -> output.line, resource -> switch (resource) {
                case "/audio/music.wav" -> numberedBacking ? numbered(2_000, FRAMES * 16) : tone(2_000, 1);
                case "/audio/step.wav" -> numberedBacking ? numbered(1_000, 31) : tone(1_000, 24);
                case "/audio/start.wav" -> tone(8_000, 10);
                case "/audio/goodbye.wav" -> tone(8_500, 10);
                case "/audio/complete.wav" -> {
                    output.awaitSetup();
                    yield tone(9_000, 10);
                }
                case PUCK, "/audio/royal/correct-2.wav" -> tone(5_000, 5);
                case REPLACEMENT -> tone(6_000, 5);
                case NEWEST -> tone(7_000, 5);
                default -> throw new AssertionError(resource);
            });
        }

        @Override
        public void close() {
            audio.close();
            output.setup.countDown();
            output.allowOpen.countDown();
            output.advance();
        }
    }

    /** Two-block FIFO with observable playback and discards. Permits step the mixer between writes. */
    private static final class SteppedOutput {
        private final BlockingQueue<Object> events = new LinkedBlockingQueue<>();
        private final Semaphore permits = new Semaphore(0);
        private final CountDownLatch setup;
        private final CountDownLatch opening = new CountDownLatch(1);
        private final CountDownLatch allowOpen;
        private final ArrayDeque<short[]> queued = new ArrayDeque<>();
        private final List<short[]> played = new ArrayList<>();
        private final List<short[]> discarded = new ArrayList<>();
        private final SourceDataLine line = (SourceDataLine) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{SourceDataLine.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "open" -> awaitOpen();
                        case "write" -> {
                            assertFalse(SwingUtilities.isEventDispatchThread());
                            byte[] pcm = (byte[]) args[0];
                            short[] samples = new short[FRAMES];
                            for (int i = 0; i < samples.length; i++) {
                                samples[i] = (short) ((pcm[2 * i] & 255) | pcm[2 * i + 1] << 8);
                            }
                            enqueue(samples);
                            events.add(samples);
                            assertTrue(permits.tryAcquire(5, TimeUnit.SECONDS), "The test did not advance the mixer.");
                            return args[2];
                        }
                        case "flush", "close" -> {
                            discardQueued();
                            events.add(method.getName());
                        }
                        default -> { }
                    }
                    return null;
                });

        SteppedOutput(boolean gateOpen) {
            setup = new CountDownLatch(gateOpen ? 1 : 0);
            allowOpen = new CountDownLatch(gateOpen ? 1 : 0);
        }

        void awaitSetup() {
            try {
                assertTrue(setup.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError(exception);
            }
        }

        void awaitOpen() throws InterruptedException {
            opening.countDown();
            assertTrue(allowOpen.await(5, TimeUnit.SECONDS));
        }

        private synchronized void enqueue(short[] samples) {
            if (queued.size() == 2) played.add(queued.removeFirst());
            queued.addLast(samples);
        }

        private synchronized void discardQueued() {
            discarded.addAll(queued);
            queued.clear();
        }

        synchronized void assertRetained(short[]... expected) {
            assertTrue(discarded.isEmpty(), "Cancellation discarded queued backing PCM.");
            var retained = new ArrayList<>(played);
            retained.addAll(queued);
            assertEquals(expected.length, retained.size());
            for (int i = 0; i < expected.length; i++) assertArrayEquals(expected[i], retained.get(i));
        }

        void advance() {
            permits.release();
        }

        void expect(String operation) throws InterruptedException {
            assertEquals(operation, events.poll(5, TimeUnit.SECONDS));
        }

        short[] block() throws InterruptedException {
            return assertInstanceOf(short[].class, events.poll(5, TimeUnit.SECONDS));
        }

        void expectBlock(int value) throws InterruptedException {
            short[] expected = new short[FRAMES];
            Arrays.fill(expected, (short) value);
            assertArrayEquals(expected, block());
        }
    }
}
