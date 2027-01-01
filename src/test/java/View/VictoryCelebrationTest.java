package View;

import Model.Game;
import Model.GameConfig;
import Model.Player;
import Model.PlayerColor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.sound.sampled.SourceDataLine;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class VictoryCelebrationTest {
    @Test
    void confettiMovesWhileReducedMotionKeepsTheSameCrownAndBanner() {
        VictoryCelebration effect = new VictoryCelebration(0, PlayerColor.RED);
        long early = 900_000_000L;
        long later = 1_650_000_000L;
        int[] reduced = paint(effect, early, true);
        int[] expired = paint(effect, VictoryCelebration.DURATION_NANOS, false);
        assertArrayEquals(reduced, paint(effect, later, true));
        assertFalse(Arrays.equals(reduced, expired), "Reduced motion should still display the winner treatment");
        assertFalse(Arrays.equals(paint(effect, early, false), paint(effect, later, false)));
        assertFalse(Arrays.equals(paint(effect, early, false), reduced));
        assertArrayEquals(expired, paint(effect, VictoryCelebration.DURATION_NANOS + later, true));
        assertTrue(Arrays.stream(expired).allMatch(pixel -> pixel == new Color(27, 11, 45).getRGB()));
    }

    @Test
    void overlayExpiresAndCanBeCanceledImmediately() {
        GameFeedback feedback = new GameFeedback();
        long start = 5_000_000L;
        feedback.celebrate(start, PlayerColor.RED);
        assertTrue(feedback.tick(start + VictoryCelebration.DURATION_NANOS - 1));
        assertNotNull(feedback.celebration());
        assertTrue(feedback.tick(start + VictoryCelebration.DURATION_NANOS));
        assertNull(feedback.celebration());
        assertFalse(feedback.tick(start + VictoryCelebration.DURATION_NANOS + 1));
        feedback.celebrate(start, PlayerColor.BLUE);
        feedback.clear();
        assertNull(feedback.celebration());
    }

    @Test
    void resultsUseTheFirstRankOnceAndHomeWorksDuringTheCelebration() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Game game = Game.start(new GameConfig(List.of(new GameConfig.Slot("Noa", PlayerColor.RED),
                    new GameConfig.Slot("Sam", PlayerColor.BLUE))));
            GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
            CardLayout cards = new CardLayout();
            JPanel root = new JPanel(cards);
            root.add(new JPanel(), "home");
            root.add(screen, "match");
            root.addNotify();
            try {
                cards.show(root, "match");
                screen.startMatchPresentation();
                screen.setOnLeave(() -> cards.show(root, "home"));
                AtomicBoolean left = new AtomicBoolean();
                screen.setOnDeactivated(() -> left.set(true));
                Player winner = game.getPlayers().get(1);
                screen.showResults(List.of(winner, game.getPlayers().get(0)));
                JLabel firstRank = children(screen).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                        .filter(label -> label.getText().startsWith("1.  ")).findFirst().orElseThrow();
                assertTrue(firstRank.getText().startsWith("1.  Sam"));
                JButton home = children(screen).filter(JButton.class::isInstance).map(JButton.class::cast)
                        .filter(button -> button.getText().equals("Back to Home")).findFirst().orElseThrow();

                screen.showResults(game.getPlayers());
                assertTrue(children(screen).anyMatch(component -> component == firstRank));
                assertTrue(home.isEnabled());
                home.doClick(0);
                assertTrue(left.get());
                assertFalse(screen.isShowing());
            } finally {
                root.removeNotify();
            }
        });
    }

    @Test
    void mixerPlaysOneFullResultsCueAtTheEffectsVolume() throws Exception {
        EffectSettings settings = settings(false, true, 37);
        short[] cue = AudioManager.decode(AudioManager.class.getResourceAsStream(AudioManager.resource(AudioManager.Sound.COMPLETE)));
        assertEquals(6.3, cue.length / AudioManager.FORMAT.getSampleRate(), .001);
        int writes = (cue.length + 255) / 256;
        CountDownLatch complete = new CountDownLatch(writes);
        CountDownLatch matchAudio = new CountDownLatch(1);
        AtomicBoolean flushed = new AtomicBoolean();
        AtomicInteger offset = new AtomicInteger();
        AtomicInteger opens = new AtomicInteger();
        short[] actual = new short[cue.length];
        SourceDataLine line = output(bytes -> {
            if (!flushed.get()) {
                matchAudio.countDown();
                return;
            }
            for (int i = 0; i < bytes.length && offset.get() < actual.length; i += 2) {
                actual[offset.getAndIncrement()] = (short) ((bytes[i] & 0xff) | bytes[i + 1] << 8);
            }
            complete.countDown();
        }, () -> flushed.set(true));
        try (AudioManager audio = new AudioManager(settings, () -> {
            opens.incrementAndGet();
            return line;
        })) {
            audio.startMatch();
            audio.play(AudioManager.Sound.START);
            assertTrue(matchAudio.await(4, TimeUnit.SECONDS));
            audio.finishMatch();
            audio.finishMatch();
            assertTrue(complete.await(4, TimeUnit.SECONDS));
            assertEquals(1, opens.get());
            assertFalse(Arrays.equals(actual, new short[actual.length]));
            short[] expected = new short[cue.length];
            for (int i = 0; i < cue.length; i++) expected[i] = (short) (cue[i] * .37);
            assertArrayEquals(expected, actual);
        }
    }

    @ParameterizedTest
    @CsvSource({"true,true,55", "false,false,55", "false,true,0"})
    void mixerSuppressesTheResultsCueWhenSoundEffectsAreInaudible(boolean muted, boolean enabled, int volume) throws Exception {
        CountDownLatch played = new CountDownLatch(1);
        try (AudioManager audio = new AudioManager(settings(muted, enabled, volume),
                () -> output(bytes -> played.countDown(), () -> {}))) {
            audio.startMatch();
            audio.finishMatch();
            assertFalse(played.await(180, TimeUnit.MILLISECONDS));
        }
    }

    private static EffectSettings settings(boolean muted, boolean effects, int volume) {
        EffectSettings settings = new EffectSettings();
        settings.set(new EffectSettings.Values(muted, effects, false, volume, 0, 100, false, true));
        return settings;
    }

    private static SourceDataLine output(java.util.function.Consumer<byte[]> onWrite, Runnable onFlush) {
        return (SourceDataLine) Proxy.newProxyInstance(VictoryCelebrationTest.class.getClassLoader(),
                new Class<?>[]{SourceDataLine.class}, (proxy, method, args) -> {
                    if (method.getName().equals("flush")) onFlush.run();
                    if (!method.getName().equals("write")) return null;
                    onWrite.accept((byte[]) args[0]);
                    return args[2];
                });
    }

    private static int[] paint(VictoryCelebration effect, long now, boolean reduced) {
        BufferedImage image = new BufferedImage(900, 700, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(27, 11, 45));
        graphics.fillRect(0, 0, 900, 700);
        Rectangle emblem = new Rectangle(380, 140, 140, 140);
        Rectangle winner = new Rectangle(352, 423, 100, 28);
        Rectangle viewport = new Rectangle(275, 420, 350, 140);
        var name = new VictoryCelebration.WinnerName("Noa", new Font(Font.SANS_SERIF, Font.BOLD, 21),
                winner.x, winner.y + 20, winner, viewport);
        effect.paintWinnerGlow(graphics, name, reduced, now);
        effect.paint(graphics, new Rectangle(0, 0, 900, 700), new Rectangle(250, 74, 400, 525), emblem, name,
                reduced, now, GameScreen.CelebrationMode.FULL);
        graphics.dispose();
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < pixels.length; i++) pixels[i] |= 0xff000000;
        return pixels;
    }

    private static Stream<Component> children(Container root) {
        return Arrays.stream(root.getComponents()).flatMap(child -> child instanceof Container nested
                ? Stream.concat(Stream.of(child), children(nested)) : Stream.of(child));
    }
}
