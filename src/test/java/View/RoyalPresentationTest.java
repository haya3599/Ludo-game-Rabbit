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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.sound.sampled.SourceDataLine;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.EventQueue;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.Color;
import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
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
            window.setContentPane(screen);
            window.setSize(900, 640);
            try {
                window.setVisible(true);
                Component original = window.getGlassPane();
                boolean originalVisibility = original.isVisible();
                inspectDialog(window, "Royal Event",
                        () -> screen.showRoyalEvent(new GameplayEvent.Cue(GameplayEvent.Type.CORRECT,
                                new GridPoint(0, 0), "Correct answer!", new RoyalOutcome(CORRECT, 1))), dialog -> {
                        assertTrue(dialog.isModal());
                        assertTrue(window.getGlassPane().isVisible());
                        assertNotSame(original, window.getGlassPane());
                        assertTrue(find(dialog, JTextArea.class).getText().contains("forward 1 step"));
                        click(button(dialog, JButton.class, "Continue"));
                        assertFalse(dialog.isShowing());
                });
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

    @ParameterizedTest
    @CsvSource({"500,350", "620,430"})
    void wrappedAnswersHaveKeyboardTraversalAndRequireExplicitConfirmation(int width, int height) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            try {
                window.setSize(400, 300);
                window.setVisible(true);
                String choice = "An answer with several lines. ".repeat(7) + "unbrokentext".repeat(10);
                Question question = new Question(Difficulty.MEDIUM, "Read the full question. ".repeat(14),
                        List.of(choice, "Second", "Third", "Fourth"), 1);
                AtomicInteger answer = new AtomicInteger(-2);
                Rectangle workArea = new Rectangle(0, 0, width, height);
                inspectDialog(window, "Royal Challenge", () -> answer.set(RoyalQuestionDialog.show(
                        window.getContentPane(), question, "Sapphire", Color.BLUE, workArea)), dialog -> {
                    assertTrue(workArea.contains(dialog.getBounds()));
                    JScrollPane scroll = find(dialog, JScrollPane.class);
                    assertNotNull(scroll);
                    assertEquals(scroll.getViewport().getWidth(), scroll.getViewport().getView().getWidth());
                    JTextArea prompt = find(dialog, JTextArea.class);
                    assertNotNull(prompt);
                    assertTrue(prompt.getHeight() > 3 * prompt.getFontMetrics(prompt.getFont()).getHeight());
                    assertTrue(prompt.getFocusTraversalKeys(java.awt.KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS)
                            .contains(KeyStroke.getKeyStroke("TAB")));
                    assertTrue(prompt.getFocusTraversalKeys(java.awt.KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS)
                            .contains(KeyStroke.getKeyStroke("shift TAB")));
                    assertTrue(invokeKey(prompt, JComponent.WHEN_FOCUSED, "PAGE_DOWN"));
                    assertTrue(scroll.getVerticalScrollBar().getValue() > 0);
                    assertTrue(invokeKey(prompt, JComponent.WHEN_FOCUSED, "PAGE_UP"));
                    assertEquals(0, scroll.getVerticalScrollBar().getValue());
                    JToggleButton first = button(dialog, JToggleButton.class, "A. " + choice);
                    JToggleButton second = button(dialog, JToggleButton.class, "B. Second");
                    JToggleButton third = button(dialog, JToggleButton.class, "C. Third");
                    JToggleButton fourth = button(dialog, JToggleButton.class, "D. Fourth");
                    JButton confirm = button(dialog, JButton.class, "Confirm Answer");
                    JButton skip = button(dialog, JButton.class, "Skip Question");
                    assertTrue(first.getHeight() > second.getHeight());
                    assertTrue(first.getAccessibleContext().getAccessibleDescription().contains("Confirm Answer"));
                    assertFalse(confirm.isEnabled());
                    assertNull(dialog.getRootPane().getDefaultButton());
                    activate(first, "SPACE");
                    assertTrue(first.isSelected());
                    activate(second, "ENTER");
                    assertTrue(second.isSelected());
                    assertFalse(first.isSelected());
                    assertTrue(dialog.isShowing());
                    List<Component> order = List.of(prompt, first, second, third, fourth, confirm, skip);
                    for (int i = 1; i < order.size(); i++) {
                        assertSame(order.get(i), dialog.getFocusTraversalPolicy().getComponentAfter(dialog, order.get(i - 1)));
                        assertSame(order.get(i - 1), dialog.getFocusTraversalPolicy().getComponentBefore(dialog, order.get(i)));
                    }
                    assertNotNull(confirm.getAccessibleContext().getAccessibleDescription());
                    focus(confirm);
                    Rectangle visible = SwingUtilities.convertRectangle(confirm.getParent(), confirm.getBounds(),
                            scroll.getViewport());
                    assertTrue(new Rectangle(scroll.getViewport().getExtentSize()).contains(visible));
                    activate(confirm, "ENTER");
                });
                assertEquals(1, answer.get());
            } finally {
                window.dispose();
            }
        });
    }

    @Test
    void escapeKeepsTheSelectedAnswerAndWindowCloseRequiresExplicitSkip() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            try {
                window.setSize(400, 300);
                window.setVisible(true);
                Question question = new Question(Difficulty.HARD, "Choose A", List.of("A", "B", "C", "D"), 0);
                AtomicInteger answer = new AtomicInteger(-2);
                inspectDialog(window, "Royal Challenge", () -> answer.set(RoyalQuestionDialog.show(
                        window.getContentPane(), question, "Sapphire")), dialog -> {
                    JToggleButton selected = button(dialog, JToggleButton.class, "A. A");
                    activate(selected, "ENTER");
                    inspectDialog(dialog, "Skip Royal Challenge?", () -> {
                        assertTrue(invokeKey(dialog.getRootPane(), JComponent.WHEN_IN_FOCUSED_WINDOW, "ESCAPE"));
                    }, confirmation -> {
                        JOptionPane message = find(confirmation, JOptionPane.class);
                        assertNotNull(message);
                        assertTrue(String.join(" ", (String[]) message.getMessage()).contains("move back 3 steps"));
                        JButton keep = button(confirmation, JButton.class, "Keep Answering");
                        assertSame(keep, message.getInitialValue());
                        transferWhileHeld(keep, button(confirmation, JButton.class, "Skip Question"),
                                KeyEvent.VK_ENTER, false);
                        assertSame(JOptionPane.UNINITIALIZED_VALUE, message.getValue());
                        activate(keep, "ENTER");
                        assertFalse(confirmation.isShowing(), "Keep Answering must close the confirmation itself.");
                    });
                    assertTrue(dialog.isShowing());
                    assertTrue(selected.isSelected());
                    assertEquals(-2, answer.get(), "The question must still be waiting for an answer.");
                    awaitFocus(selected);
                    inspectDialog(dialog, "Skip Royal Challenge?",
                            () -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)),
                            confirmation -> button(confirmation, JButton.class, "Skip Question").doClick(0));
                    assertFalse(dialog.isShowing());
                });
                assertEquals(-1, answer.get());
            } finally {
                window.dispose();
            }
        });
    }

    @ParameterizedTest
    @CsvSource({"ENTER,false", "ENTER,true", "SPACE,false", "SPACE,true"})
    void heldKeyCannotActivateEitherControlDuringTabTraversal(String key, boolean backward) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            try {
                window.setSize(600, 550);
                window.setVisible(true);
                Question question = new Question(Difficulty.MEDIUM, "Choose A", List.of("A", "B", "C", "D"), 0);
                AtomicInteger result = new AtomicInteger(-2);
                inspectDialog(window, "Royal Challenge", () -> result.set(RoyalQuestionDialog.show(
                        window.getContentPane(), question, "Sapphire")), dialog -> {
                    JToggleButton first = button(dialog, JToggleButton.class, "A. A");
                    JToggleButton second = button(dialog, JToggleButton.class, "B. B");
                    JToggleButton third = button(dialog, JToggleButton.class, "C. C");
                    JToggleButton fourth = button(dialog, JToggleButton.class, "D. D");
                    JButton confirm = button(dialog, JButton.class, "Confirm Answer");
                    JButton skip = button(dialog, JButton.class, "Skip Question");
                    AtomicInteger selections = new AtomicInteger();
                    AtomicInteger submissions = new AtomicInteger();
                    AtomicInteger dismissals = new AtomicInteger();
                    for (AbstractButton option : List.of(first, second, third, fourth)) {
                        option.addActionListener(event -> selections.incrementAndGet());
                    }
                    confirm.addActionListener(event -> submissions.incrementAndGet());
                    skip.addActionListener(event -> dismissals.incrementAndGet());

                    click(first);
                    assertTrue(first.isSelected());
                    assertEquals(1, selections.get());

                    int code = KeyStroke.getKeyStroke(key).getKeyCode();
                    transferWhileHeld(third, backward ? second : fourth, code, backward);
                    assertTrue(first.isSelected());
                    assertEquals(1, selections.get());

                    transferWhileHeld(confirm, backward ? fourth : skip, code, backward);
                    assertTrue(dialog.isShowing());
                    assertEquals(0, submissions.get());
                    assertEquals(0, dismissals.get());
                    assertEquals(1, selections.get());

                    focus(confirm);
                    keyEvent(confirm, KeyEvent.KEY_PRESSED, code, 0);
                    keyEvent(confirm, KeyEvent.KEY_PRESSED, code, 0);
                    assertEquals(0, submissions.get());
                    keyEvent(confirm, KeyEvent.KEY_RELEASED, code, 0);
                    assertEquals(1, submissions.get());
                    assertFalse(dialog.isShowing());
                });
                assertEquals(0, result.get());
            } finally {
                window.dispose();
            }
        });
    }

    private static void transferWhileHeld(Component from, Component to, int key, boolean backward) {
        focus(from);
        keyEvent(from, KeyEvent.KEY_PRESSED, key, 0);
        int modifiers = backward ? InputEvent.SHIFT_DOWN_MASK : 0;
        keyEvent(from, KeyEvent.KEY_PRESSED, KeyEvent.VK_TAB, modifiers);
        awaitFocus(to);
        keyEvent(to, KeyEvent.KEY_RELEASED, KeyEvent.VK_TAB, modifiers);
        keyEvent(to, KeyEvent.KEY_PRESSED, key, 0);
        keyEvent(to, KeyEvent.KEY_RELEASED, key, 0);
    }

    @ParameterizedTest
    @ValueSource(ints = {KeyEvent.VK_ENTER, KeyEvent.VK_SPACE})
    void missedReleaseAfterDeactivationRequiresReleaseBeforeRearming(int key) {
        RoyalDialogSupport.ActivationKeys activation = new RoyalDialogSupport.ActivationKeys();
        JButton original = new JButton();
        JButton focusedAfterReturn = new JButton();
        activation.windowFocusChanged(true);
        activation.press(key, original);
        activation.cancelTarget(original);
        activation.windowFocusChanged(false);
        activation.windowFocusChanged(true);

        int otherKey = key == KeyEvent.VK_ENTER ? KeyEvent.VK_SPACE : KeyEvent.VK_ENTER;
        activation.press(otherKey, focusedAfterReturn);
        assertSame(focusedAfterReturn, activation.release(otherKey));

        // Neither a repeat nor a new press with a missed release can be trusted yet.
        activation.press(key, focusedAfterReturn);
        activation.press(key, focusedAfterReturn);
        assertNull(activation.release(key));

        activation.press(key, focusedAfterReturn);
        assertSame(focusedAfterReturn, activation.release(key));
        assertNull(activation.release(key));
    }

    @ParameterizedTest
    @ValueSource(ints = {KeyEvent.VK_ENTER, KeyEvent.VK_SPACE})
    void observedReleaseWhileInactiveAllowsFirstFreshPress(int key) {
        RoyalDialogSupport.ActivationKeys activation = new RoyalDialogSupport.ActivationKeys();
        JButton button = new JButton();
        activation.windowFocusChanged(true);
        activation.press(key, button);
        activation.windowFocusChanged(false);
        assertNull(activation.release(key));
        activation.windowFocusChanged(true);
        assertNull(activation.release(key));
        activation.press(key, button);
        assertSame(button, activation.release(key));
    }

    @Test
    void reopenedQuestionHasFreshKeyStateAndRemovesFocusListeners() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            KeyboardFocusManager keyboard = KeyboardFocusManager.getCurrentKeyboardFocusManager();
            List<PropertyChangeListener> windowListeners = List.of(keyboard.getPropertyChangeListeners("focusedWindow"));
            List<PropertyChangeListener> focusListeners = List.of(keyboard.getPropertyChangeListeners("focusOwner"));
            Question question = new Question(Difficulty.MEDIUM, "Choose A", List.of("A", "B", "C", "D"), 0);
            AtomicInteger answer = new AtomicInteger(-2);
            Runnable open = () -> answer.set(RoyalQuestionDialog.show(window.getContentPane(), question, "Sapphire"));
            try {
                window.setSize(600, 550);
                window.setVisible(true);
                inspectDialog(window, "Royal Challenge", open, dialog -> {
                    JToggleButton first = button(dialog, JToggleButton.class, "A. A");
                    click(first);
                    focus(first);
                    keyEvent(first, KeyEvent.KEY_PRESSED, KeyEvent.VK_ENTER, 0);
                    click(button(dialog, JButton.class, "Confirm Answer"));
                    assertFalse(dialog.isShowing());
                });
                assertEquals(0, answer.get());
                assertEquals(windowListeners, List.of(keyboard.getPropertyChangeListeners("focusedWindow")));
                assertEquals(focusListeners, List.of(keyboard.getPropertyChangeListeners("focusOwner")));

                inspectDialog(window, "Royal Challenge", open, dialog -> {
                    JToggleButton second = button(dialog, JToggleButton.class, "B. B");
                    focus(second);
                    keyEvent(second, KeyEvent.KEY_RELEASED, KeyEvent.VK_ENTER, 0);
                    assertFalse(second.isSelected());
                    activate(second, "ENTER");
                    assertTrue(second.isSelected());
                    activate(button(dialog, JButton.class, "Confirm Answer"), "ENTER");
                    assertFalse(dialog.isShowing());
                });
                assertEquals(1, answer.get());
                assertEquals(windowListeners, List.of(keyboard.getPropertyChangeListeners("focusedWindow")));
                assertEquals(focusListeners, List.of(keyboard.getPropertyChangeListeners("focusOwner")));
            } finally {
                window.dispose();
            }
        });
    }

    private static void click(AbstractButton button) {
        int x = button.getWidth() / 2;
        int y = button.getHeight() / 2;
        button.dispatchEvent(new MouseEvent(button, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON1_DOWN_MASK,
                x, y, 1, false, MouseEvent.BUTTON1));
        button.dispatchEvent(new MouseEvent(button, MouseEvent.MOUSE_RELEASED, 0, 0,
                x, y, 1, false, MouseEvent.BUTTON1));
    }

    @ParameterizedTest
    @CsvSource({"ENTER,false", "SPACE,false", "ENTER,true", "SPACE,true"})
    void heldKeyCannotContinueAcrossQuestionAndResultHandoffs(String key, boolean skipQuestion) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            Player respondent = new Player("Sapphire", PlayerColor.BLUE);
            GameScreen screen = new GameScreen(List.of(respondent));
            Question question = new Question(Difficulty.MEDIUM, "Choose A", List.of("A", "B", "C", "D"), 0);
            int code = KeyStroke.getKeyStroke(key).getKeyCode();
            try {
                window.setContentPane(screen);
                window.setSize(625, 550);
                window.setVisible(true);
                AtomicInteger result = new AtomicInteger(-2);
                inspectDialog(window, "Royal Challenge", () -> result.set(screen.askQuestion(question, respondent)),
                        dialog -> {
                            if (skipQuestion) {
                                inspectDialog(dialog, "Skip Royal Challenge?",
                                        () -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)),
                                        warning -> holdAndClick(button(warning, JButton.class, "Skip Question"), code));
                            } else {
                                click(button(dialog, JToggleButton.class, "A. A"));
                                holdAndClick(button(dialog, JButton.class, "Confirm Answer"), code);
                            }
                            assertFalse(dialog.isShowing());
                        });
                assertEquals(skipQuestion ? -1 : 0, result.get());

                GameplayEvent.Cue answer = royalCue(skipQuestion ? GameplayEvent.Type.INCORRECT : GameplayEvent.Type.CORRECT,
                        skipQuestion ? INCORRECT : CORRECT);
                inspectDialog(window, "Royal Event", () -> screen.showRoyalEvent(answer), dialog ->
                        continueExactlyOnce(dialog, verifyHeldKeyDoesNotContinue(dialog, code), key));

                GameplayEvent.Cue surprise = royalCue(GameplayEvent.Type.SURPRISE_POSITIVE, EXTRA_ROLL);
                inspectDialog(window, "Royal Event", () -> screen.showRoyalEvent(surprise), dialog ->
                        holdAndClick(button(dialog, JButton.class, "Continue"), code));
                inspectDialog(window, "Royal Event", () -> screen.showRoyalEvent(surprise), dialog ->
                        continueExactlyOnce(dialog, verifyHeldKeyDoesNotContinue(dialog, code), key));
            } finally {
                window.dispose();
            }
        });
    }

    @Test
    void releaseOnBoardClearsGuardAndReplacingMatchDiscardsRemainingGuard() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            Player player = new Player("Sapphire", PlayerColor.BLUE);
            GameScreen first = new GameScreen(List.of(player));
            GameScreen nextMatch = new GameScreen(List.of(player));
            RoyalDialogSupport.ActivationKeys firstKeys = first.royalKeyboardHandoff().resume();
            GameplayEvent.Cue cue = royalCue(GameplayEvent.Type.CORRECT, CORRECT);
            try {
                JTextArea boardMessage = new JTextArea();
                first.add(boardMessage, java.awt.BorderLayout.NORTH);
                window.setContentPane(first);
                window.setSize(625, 550);
                window.setVisible(true);
                inspectDialog(window, "Royal Event", () -> first.showRoyalEvent(cue), dialog ->
                        holdAndClick(button(dialog, JButton.class, "Continue"), KeyEvent.VK_ENTER));
                focus(boardMessage);
                keyEvent(boardMessage, KeyEvent.KEY_RELEASED, KeyEvent.VK_ENTER, 0);
                inspectDialog(window, "Royal Event", () -> first.showRoyalEvent(cue), dialog -> {
                    activate(button(dialog, JButton.class, "Continue"), "ENTER");
                    assertFalse(dialog.isShowing());
                });

                inspectDialog(window, "Royal Event", () -> first.showRoyalEvent(cue), dialog ->
                        holdAndClick(button(dialog, JButton.class, "Continue"), KeyEvent.VK_SPACE));
                assertTrue(firstKeys.hasReleaseGuards());
                window.setContentPane(nextMatch);
                window.validate();
                assertFalse(firstKeys.hasReleaseGuards());
                inspectDialog(window, "Royal Event", () -> nextMatch.showRoyalEvent(cue), dialog -> {
                    activate(button(dialog, JButton.class, "Continue"), "SPACE");
                    assertFalse(dialog.isShowing());
                });
            } finally {
                window.dispose();
            }
        });
    }

    private static GameplayEvent.Cue royalCue(GameplayEvent.Type type, RoyalOutcome.Kind outcome) {
        return new GameplayEvent.Cue(type, new GridPoint(0, 0), "Royal feedback", new RoyalOutcome(outcome, 0));
    }

    private static void holdAndClick(JButton button, int key) {
        focus(button);
        keyEvent(button, KeyEvent.KEY_PRESSED, key, 0);
        click(button);
    }

    private static JButton verifyHeldKeyDoesNotContinue(JDialog dialog, int key) {
        JTextArea subtitle = find(dialog, JTextArea.class);
        assertNotNull(subtitle);
        JButton next = button(dialog, JButton.class, "Continue");
        focus(subtitle);
        keyEvent(subtitle, KeyEvent.KEY_PRESSED, KeyEvent.VK_TAB, 0);
        awaitFocus(next);
        keyEvent(next, KeyEvent.KEY_RELEASED, KeyEvent.VK_TAB, 0);
        keyEvent(next, KeyEvent.KEY_PRESSED, key, 0);
        keyEvent(next, KeyEvent.KEY_RELEASED, key, 0);
        assertTrue(dialog.isShowing());
        return next;
    }

    private static void continueExactlyOnce(JDialog dialog, JButton next, String key) {
        AtomicInteger actions = new AtomicInteger();
        next.addActionListener(event -> actions.incrementAndGet());
        activate(next, key);
        assertFalse(dialog.isShowing());
        assertEquals(1, actions.get());
    }

    @ParameterizedTest
    @CsvSource({"CORRECT,CORRECT,Correct Answer!", "INCORRECT,INCORRECT,Incorrect Answer",
            "SURPRISE_POSITIVE,EXTRA_ROLL,Royal Reward"})
    void compactResultsKeepTheirTextAndContinueAvailable(GameplayEvent.Type type, RoyalOutcome.Kind outcome,
                                                        String heading) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            JFrame window = new JFrame();
            EffectSettings settings = new EffectSettings();
            settings.set(values(true, true, 55, true));
            GameScreen screen = new GameScreen(List.of(), BoardGeometry.easy(), settings, null);
            try {
                window.setContentPane(screen);
                window.setSize(500, 400);
                window.setVisible(true);
                Rectangle workArea = new Rectangle(0, 0, 500, 300);
                GameplayEvent.Cue cue = new GameplayEvent.Cue(type, new GridPoint(0, 0), heading,
                        new RoyalOutcome(outcome, 0));
                inspectDialog(window, "Royal Event", () -> RoyalEventDialog.show(screen, cue, settings, null, workArea),
                        dialog -> {
                            assertTrue(workArea.contains(dialog.getBounds()));
                            assertNotNull(findLabel(dialog, heading));
                            assertNotNull(find(dialog, RoyalRabbitAvatar.class));
                            JTextArea subtitle = find(dialog, JTextArea.class);
                            assertNotNull(subtitle);
                            assertEquals(script(outcome, 0).subtitle(), subtitle.getText());
                            assertTrue(subtitle.getHeight() >= subtitle.getPreferredSize().height);
                            JButton next = button(dialog, JButton.class, "Continue");
                            assertSame(next, dialog.getFocusTraversalPolicy().getComponentAfter(dialog, subtitle));
                            assertFalse(invokeKey(dialog.getRootPane(), JComponent.WHEN_IN_FOCUSED_WINDOW, "ESCAPE"));
                            dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
                            assertTrue(dialog.isShowing());
                            transferWhileHeld(next, subtitle, KeyEvent.VK_SPACE, false);
                            assertTrue(dialog.isShowing());
                            activate(next, "ENTER");
                            assertFalse(dialog.isShowing());
                        });
            } finally {
                window.dispose();
            }
        });
    }

    private static void activate(AbstractButton button, String key) {
        focus(button);
        int code = KeyStroke.getKeyStroke(key).getKeyCode();
        keyEvent(button, KeyEvent.KEY_PRESSED, code, 0);
        keyEvent(button, KeyEvent.KEY_RELEASED, code, 0);
    }

    private static void focus(Component target) {
        target.requestFocus();
        awaitFocus(target);
    }

    private static void awaitFocus(Component target) {
        KeyboardFocusManager keyboard = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        if (target.isFocusOwner()) return;
        var loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
        PropertyChangeListener listener = event -> {
            if (event.getNewValue() == target) EventQueue.invokeLater(loop::exit);
        };
        Timer timeout = new Timer(2_000, event -> loop.exit());
        timeout.setRepeats(false);
        keyboard.addPropertyChangeListener("focusOwner", listener);
        timeout.start();
        try {
            loop.enter();
            assertSame(target, keyboard.getFocusOwner(), "Expected focus on " + target.getAccessibleContext().getAccessibleName());
        } finally {
            timeout.stop();
            keyboard.removePropertyChangeListener("focusOwner", listener);
        }
    }

    private static void keyEvent(Component target, int id, int code, int modifiers) {
        assertTrue(target.isFocusOwner(), "Key events require the actual focus owner.");
        EventQueue queue = Toolkit.getDefaultToolkit().getSystemEventQueue();
        var loop = queue.createSecondaryLoop();
        queue.postEvent(new KeyEvent(target, id, System.currentTimeMillis(), modifiers, code, KeyEvent.CHAR_UNDEFINED));
        EventQueue.invokeLater(loop::exit);
        assertTrue(loop.enter());
    }

    private static boolean invokeKey(JComponent component, int condition, String binding) {
        KeyStroke key = KeyStroke.getKeyStroke(binding);
        Object action = component.getInputMap(condition).get(key);
        return action != null && SwingUtilities.notifyAction(component.getActionMap().get(action), key,
                new KeyEvent(component, KeyEvent.KEY_PRESSED, 0, 0, key.getKeyCode(), KeyEvent.CHAR_UNDEFINED),
                component, 0);
    }

    private static <T extends AbstractButton> T button(Component root, Class<T> type, String name) {
        T found = namedButton(root, type, name);
        assertNotNull(found, name);
        return found;
    }

    private static <T extends AbstractButton> T namedButton(Component root, Class<T> type, String name) {
        if (type.isInstance(root) && name.equals(root.getAccessibleContext().getAccessibleName())) {
            return type.cast(root);
        }
        if (root instanceof Container parent) {
            for (Component child : parent.getComponents()) {
                T found = namedButton(child, type, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void inspectDialog(Window owner, String title, Runnable open, Consumer<JDialog> verify) {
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
