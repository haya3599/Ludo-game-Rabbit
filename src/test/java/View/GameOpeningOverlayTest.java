package View;

import Model.Dice;
import Model.Game;
import Model.GameConfig;
import Model.PlayerColor;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class GameOpeningOverlayTest {

    @Test
    void openingBlocksRollThenRestoresItWithoutRollingAutomatically()
            throws Exception {
        Fixture fixture = new Fixture(false);
        try {
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(progress(fixture.screen) < 1.0);
                assertFalse(fixture.roll.isEnabled());

                fixture.roll.doClick(0);
                assertEquals(0, fixture.game.getLastRoll());
            });

            awaitUi(fixture.roll::isEnabled);

            SwingUtilities.invokeAndWait(() -> {
                assertEquals(1.0, progress(fixture.screen));
                assertEquals(0, fixture.game.getLastRoll());
                assertEquals(1, fixture.game.getTurnNumber());

                // Starting presentation again must not replay the opening.
                fixture.screen.startMatchPresentation();
                assertEquals(1.0, progress(fixture.screen));
                assertTrue(fixture.roll.isEnabled());
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void reducedMotionSkipsOpeningAndLeavesRollAvailable()
            throws Exception {
        Fixture fixture = new Fixture(true);
        try {
            SwingUtilities.invokeAndWait(() -> {
                assertEquals(1.0, progress(fixture.screen));
                assertFalse(animationTimer(fixture.screen).isRunning());
                assertTrue(fixture.roll.isEnabled());
                assertEquals(0, fixture.game.getLastRoll());
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void hidingScreenCancelsOpeningAndItsTimer() throws Exception {
        Fixture fixture = new Fixture(false);
        try {
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(animationTimer(fixture.screen).isRunning());

                fixture.cards.show(fixture.root, "home");

                assertFalse(fixture.screen.isShowing());
                assertEquals(1.0, progress(fixture.screen));
                assertFalse(animationTimer(fixture.screen).isRunning());
                assertEquals(0, fixture.game.getLastRoll());
            });
        } finally {
            fixture.close();
        }
    }

    private static double progress(GameScreen screen) {
        return (Double) readField(screen, "openingProgress");
    }

    private static Timer animationTimer(GameScreen screen) {
        return (Timer) readField(readField(screen, "timeline"), "timer");
    }

    private static Object readField(Object object, String name) {
        try {
            Field field = object.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(object);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void awaitUi(BooleanSupplier condition) throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        Timer timer = new Timer(15, event -> {
            if (condition.getAsBoolean()) {
                ready.countDown();
            }
        });

        SwingUtilities.invokeAndWait(timer::start);
        try {
            assertTrue(ready.await(4, TimeUnit.SECONDS),
                    "Opening did not release the Roll Dice button.");
        } finally {
            SwingUtilities.invokeAndWait(timer::stop);
        }
    }

    private static JButton findRollButton(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JButton button
                    && button.getText() != null
                    && button.getText().endsWith("Roll Dice")) {
                return button;
            }

            if (child instanceof Container container) {
                JButton found = findRollButton(container);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static final class Fixture {
        final Game game = Game.start(new GameConfig(List.of(
                new GameConfig.Slot("Noa", PlayerColor.RED),
                new GameConfig.Slot("Sam", PlayerColor.BLUE))),
                Dice.scripted(6));

        final CardLayout cards = new CardLayout();
        final JPanel root = new JPanel(cards);
        GameScreen screen;
        JButton roll;

        Fixture(boolean reducedMotion) throws Exception {
            SwingUtilities.invokeAndWait(() -> {
                EffectSettings settings = new EffectSettings();
                settings.set(new EffectSettings.Values(
                        true, false, false, 0, 0, 100,
                        reducedMotion, false));

                screen = new GameScreen(game.getPlayers(),
                        game.getBoardGeometry(), settings, null);

                screen.setOnRoll(() -> game.roll());
                screen.setRollEnabled(true);

                root.add(new JPanel(), "home");
                root.add(screen, "board");
                root.addNotify();
                cards.show(root, "board");

                roll = findRollButton(screen);
                assertNotNull(roll);
                assertTrue(screen.isShowing());

                screen.startMatchPresentation();
            });
        }

        void close() throws Exception {
            SwingUtilities.invokeAndWait(root::removeNotify);
        }
    }
}