package View;

import Model.BoardGeometry;
import Model.GameplayEvent;
import Model.GridPoint;
import Model.Difficulty;
import Model.Player;
import Model.PlayerColor;
import Model.Question;
import Model.RoyalOutcome;
import org.junit.jupiter.api.Test;

import javax.sound.sampled.SourceDataLine;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.Color;
import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static Model.RoyalOutcome.Kind.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class RoyalPresentationTest {
    @Test
    void subtitlesDescribeResolvedStepsAndSurpriseConsequences() {
        assertTrue(script(CORRECT, 1).subtitle().endsWith("forward 1 step."));
        assertEquals("Wonderful! You got it right! Your royal piece moves forward two steps!",
                script(CORRECT, 2).subtitle());
        assertTrue(script(INCORRECT, -2).subtitle().contains("moves back 2 steps."));
        assertTrue(script(CORRECT, 0).subtitle().contains("no legal movement"));
        assertTrue(script(RETREAT, -1).subtitle().contains("moves back 1 step."));
        assertTrue(script(OPPONENT_RETREAT, 0).subtitle().contains("opponent's piece cannot move"));
        assertTrue(script(NO_OPPONENT, 0).subtitle().contains("no eligible opponent"));
        assertTrue(script(CHOOSE_OPPONENT, 0).subtitle().contains("highlighted opponent"));
        assertTrue(script(FINAL_HOME, 0).subtitle().contains("final home"));
        assertTrue(script(RETURN_TO_CASTLE, 0).subtitle().contains("its castle"));
        assertTrue(script(SKIP_TURN, 0).subtitle().contains("skip your next turn"));
        assertTrue(script(EXTRA_ROLL, 0).subtitle().contains("Regular and UltraBoost"));
    }

    @Test
    void allReachableAnnouncementsHaveMixerCompatibleRecordings() {
        for (RoyalOutcome.Kind kind : RoyalOutcome.Kind.values()) {
            int max = switch (kind) {
                case CORRECT, INCORRECT, RETREAT, OPPONENT_RETREAT -> 3;
                default -> 0;
            };
            for (int count = 0; count <= max; count++) {
                String path = script(kind, count).recording();
                short[] samples = AudioManager.decode(getClass().getResourceAsStream(path));
                assertTrue(samples.length > 22_050, path);
                int peak = 0;
                for (short sample : samples) peak = Math.max(peak, Math.abs(sample));
                assertTrue(peak > 1_000, path);
            }
        }
    }

    @Test
    void narrationFollowsSettingsAndCancelsOnReplacementAndClose() throws Exception {
        EffectSettings settings = new EffectSettings();
        assertFalse(AudioManager.effectsAudible(values(true, true, 55, false)));
        assertFalse(AudioManager.effectsAudible(values(false, false, 55, false)));
        assertFalse(AudioManager.effectsAudible(values(false, true, 0, false)));
        assertTrue(AudioManager.effectsAudible(values(false, true, 55, true)));

        CountDownLatch wroteSpeech = new CountDownLatch(1);
        CountDownLatch resumeWrite = new CountDownLatch(1);
        CountDownLatch closed = new CountDownLatch(1);
        AtomicInteger writes = new AtomicInteger();
        SourceDataLine line = (SourceDataLine) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SourceDataLine.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "write" -> {
                        writes.incrementAndGet();
                        byte[] pcm = (byte[]) args[0];
                        for (byte value : pcm) {
                            if (value != 0) {
                                wroteSpeech.countDown();
                                resumeWrite.await(3, TimeUnit.SECONDS);
                                break;
                            }
                        }
                        yield args[2];
                    }
                    case "close" -> { closed.countDown(); yield null; }
                    default -> null;
                });
        try (AudioManager audio = new AudioManager(settings, () -> line)) {
            audio.startMatch();
            String path = script(CORRECT, 1).recording();
            AudioManager.Narration first = audio.narrate(path);
            try {
                assertTrue(wroteSpeech.await(3, TimeUnit.SECONDS));
                assertFalse(first.isCancelled());
                AudioManager.Narration next = audio.narrate(path);
                assertTrue(first.isCancelled());
                next.close();
                assertTrue(next.isCancelled());
                settings.set(values(true, true, 55, false));
                audio.settingsChanged();
                assertTrue(audio.narrate(path).isCancelled());
                int beforeClose = writes.get();
                audio.leaveMatch();
                resumeWrite.countDown();
                assertTrue(closed.await(3, TimeUnit.SECONDS));
                assertEquals(beforeClose, writes.get());
            } finally {
                resumeWrite.countDown();
            }
        }
    }

    @Test
    void continueClosesTheModalAndRestoresTheBoardWhileMuted() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            EffectSettings settings = new EffectSettings();
            settings.set(values(true, true, 55, true));
            GameScreen screen = new GameScreen(List.of(), BoardGeometry.easy(), settings, null);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            window.setContentPane(screen);
            window.setSize(900, 640);
            try {
                window.setVisible(true);
                Component original = window.getGlassPane();
                boolean originalVisibility = original.isVisible();
                Timer close = new Timer(100, event -> {
                    try {
                        JDialog dialog = (JDialog) List.of(window.getOwnedWindows()).stream()
                                .filter(Window::isShowing).findFirst().orElseThrow();
                        assertTrue(dialog.isModal());
                        assertTrue(window.getGlassPane().isVisible());
                        assertNotSame(original, window.getGlassPane());
                        assertTrue(find(dialog, JTextArea.class).getText().contains("forward 1 step"));
                        JButton next = dialog.getRootPane().getDefaultButton();
                        assertEquals("Continue", next.getText());
                        next.doClick();
                    } catch (Throwable exception) {
                        failure.set(exception);
                        for (Window owned : window.getOwnedWindows()) owned.dispose();
                    }
                });
                close.setRepeats(false);
                close.start();
                try {
                    screen.showRoyalEvent(new GameplayEvent.Cue(GameplayEvent.Type.CORRECT, new GridPoint(0, 0),
                            "Correct answer!", new RoyalOutcome(CORRECT, 1)));
                } finally {
                    close.stop();
                }
                assertNull(failure.get(), () -> String.valueOf(failure.get()));
                assertSame(original, window.getGlassPane());
                assertEquals(originalVisibility, original.isVisible());
                assertTrue(List.of(window.getOwnedWindows()).stream().noneMatch(Window::isDisplayable));
            } finally {
                window.dispose();
            }
        });
    }

    private static RoyalScript script(RoyalOutcome.Kind kind, int steps) {
        return RoyalScript.forOutcome(new RoyalOutcome(kind, steps));
    }

    @Test
    void royalDialogsIdentifyTheAffectedOpponentWhileTheOriginalPlayerIsDisplayed() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            Player original = new Player("Ruby", PlayerColor.RED);
            Player opponent = new Player("Sapphire", PlayerColor.BLUE);
            GameScreen screen = new GameScreen(List.of(original, opponent));
            screen.setCurrentPlayer(original);
            JFrame window = new JFrame();
            window.setContentPane(screen);
            window.setSize(900, 640);
            try {
                window.setVisible(true);
                Question question = new Question(Difficulty.HARD, "Choose A", List.of("A", "B", "C", "D"), 0);
                inspectDialog(window, "Royal Challenge", () -> screen.askQuestion(question, opponent), dialog -> {
                    assertNotNull(findLabel(dialog, "RESPONDENT"));
                    assertNotNull(findLabel(dialog, "HARD LEVEL"));
                    JLabel name = findLabel(dialog, "Sapphire");
                    assertNotNull(name);
                    assertNotNull(name.getIcon());
                    BufferedImage swatch = new BufferedImage(15, 15, BufferedImage.TYPE_INT_RGB);
                    var graphics = swatch.createGraphics();
                    try {
                        name.getIcon().paintIcon(name, graphics, 0, 0);
                    } finally {
                        graphics.dispose();
                    }
                    PlayerColor blue = PlayerColor.BLUE;
                    assertEquals(new Color(blue.getRed(), blue.getGreen(), blue.getBlue()).getRGB(),
                            swatch.getRGB(7, 7));
                });
                var cue = new GameplayEvent.Cue(GameplayEvent.Type.SURPRISE_POSITIVE, new GridPoint(0, 0),
                        "Bonus roll", new RoyalOutcome(EXTRA_ROLL, 0), opponent);
                inspectDialog(window, "Royal Event", () -> screen.showRoyalEvent(cue), dialog -> {
                    JLabel recipient = findLabel(dialog, "Sapphire");
                    assertNotNull(recipient);
                    assertEquals("Affected player: Sapphire", recipient.getAccessibleContext().getAccessibleName());
                });
            } finally {
                window.dispose();
            }
        });
    }

    private static void inspectDialog(JFrame owner, String title, Runnable open, Consumer<JDialog> verify) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicBoolean verified = new AtomicBoolean();
        AWTEventListener inspect = event -> {
            if (!(event instanceof WindowEvent opened) || opened.getID() != WindowEvent.WINDOW_OPENED
                    || !(opened.getWindow() instanceof JDialog dialog) || dialog.getOwner() != owner) return;
            try {
                assertTrue(dialog.isShowing());
                assertEquals(title, dialog.getTitle());
                verify.accept(dialog);
                verified.set(true);
            } catch (Throwable exception) {
                failure.set(exception);
            } finally {
                dialog.dispose();
            }
        };
        Timer timeout = new Timer(5_000, event -> {
            failure.compareAndSet(null, new AssertionError("Timed out waiting for the royal dialog."));
            for (Window owned : owner.getOwnedWindows()) owned.dispose();
        });
        timeout.setRepeats(false);
        Toolkit toolkit = Toolkit.getDefaultToolkit();
        toolkit.addAWTEventListener(inspect, AWTEvent.WINDOW_EVENT_MASK);
        timeout.start();
        try {
            open.run();
        } finally {
            timeout.stop();
            toolkit.removeAWTEventListener(inspect);
            for (Window owned : owner.getOwnedWindows()) owned.dispose();
        }
        assertNull(failure.get(), () -> String.valueOf(failure.get()));
        assertTrue(verified.get(), "The royal dialog must open and complete verification.");
    }

    private static JLabel findLabel(Component component, String text) {
        if (component instanceof JLabel label && text.equals(label.getText())) return label;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JLabel label = findLabel(child, text);
                if (label != null) return label;
            }
        }
        return null;
    }

    private static EffectSettings.Values values(boolean mute, boolean effects, int volume, boolean reducedMotion) {
        return new EffectSettings.Values(mute, effects, false, volume, 25, 100, reducedMotion, true);
    }

    private static <T extends Component> T find(Component component, Class<T> type) {
        if (type.isInstance(component)) return type.cast(component);
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                T found = find(child, type);
                if (found != null) return found;
            }
        }
        return null;
    }
}
