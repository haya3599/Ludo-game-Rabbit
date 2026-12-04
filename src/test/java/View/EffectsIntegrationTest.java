package View;

import Controller.GameplayController;
import Model.BoardGeometry;
import Model.Dice;
import Model.Game;
import Model.GameConfig;
import Model.GridPoint;
import Model.Piece;
import Model.PieceLocation;
import Model.PlayerColor;
import org.junit.jupiter.api.Test;

import javax.sound.sampled.SourceDataLine;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.prefs.Preferences;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class EffectsIntegrationTest {
    @Test
    void everyCueDecodesAndMissingOrInvalidAudioIsHarmless() {
        for (AudioManager.Sound sound : AudioManager.Sound.values()) {
            String path = AudioManager.resource(sound);
            short[] decoded = AudioManager.decode(AudioManager.class.getResourceAsStream(path));
            assertTrue(decoded.length > 1_000, path);
            assertTrue(hasSignal(decoded), path);
        }
        assertArrayEquals(new short[0], AudioManager.decode(null));
        assertArrayEquals(new short[0], AudioManager.decode(new ByteArrayInputStream(new byte[]{1, 2, 3})));
    }

    @Test
    void mixerWritesOnItsWorkerAndReleasesTheOutputWhenLeaving() throws Exception {
        EffectSettings settings = new EffectSettings();
        CountDownLatch sampleWritten = new CountDownLatch(1);
        CountDownLatch outputClosed = new CountDownLatch(1);
        AtomicBoolean workerWrite = new AtomicBoolean();
        SourceDataLine line = (SourceDataLine) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SourceDataLine.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "write" -> {
                        byte[] pcm = (byte[]) args[0];
                        for (int i = 0; i < (int) args[2]; i++) {
                            if (pcm[i] != 0) {
                                workerWrite.set(!SwingUtilities.isEventDispatchThread());
                                sampleWritten.countDown();
                                break;
                            }
                        }
                        yield args[2];
                    }
                    case "close" -> { outputClosed.countDown(); yield null; }
                    default -> null;
                });
        try (AudioManager audio = new AudioManager(settings, () -> line)) {
            SwingUtilities.invokeAndWait(() -> {
                audio.startMatch();
                audio.play(AudioManager.Sound.STEP);
            });
            assertTrue(sampleWritten.await(3, TimeUnit.SECONDS));
            assertTrue(workerWrite.get());
            SwingUtilities.invokeAndWait(audio::leaveMatch);
            assertTrue(outputClosed.await(3, TimeUnit.SECONDS));
        }
    }

    @Test
    void allSettingsPersistAndMusicIsOffByDefault() throws Exception {
        Preferences node = Preferences.userRoot().node("ludo-test-" + UUID.randomUUID());
        try {
            EffectSettings settings = new EffectSettings(node);
            assertFalse(settings.get().music());
            var next = new EffectSettings.Values(true, false, true, 14, 31, 175, true, false);
            settings.set(next);
            assertEquals(next, new EffectSettings(node).get());
        } finally {
            node.removeNode();
        }
    }

    @Test
    void liveCardLocksRepeatedInputAndCancelsMovementWhenHidden() throws Exception {
        Fixture fixture = new Fixture(new EffectSettings());
        try {
            awaitUi(fixture.roll::isEnabled);
            SwingUtilities.invokeAndWait(() -> {
                fixture.roll.doClick(0);
                fixture.roll.doClick(0);
                fixture.select();
                assertEquals(6, fixture.game.getLastRoll());
                assertEquals(PieceLocation.CASTLE, fixture.piece.getLocation());
                assertFalse(fixture.roll.isEnabled());
            });
            awaitUi(() -> find(fixture.screen, JLabel.class, label -> "Regular Dice: 6".equals(label.getText())) != null);
            SwingUtilities.invokeAndWait(() -> {
                fixture.select();
                assertEquals(PieceLocation.TRACK, fixture.piece.getLocation());
                assertFalse(fixture.roll.isEnabled());
                fixture.roll.doClick(0);
                fixture.select();
                assertEquals(6, fixture.game.getLastRoll());
                assertEquals(0, fixture.piece.getProgress());
                fixture.cards.show(fixture.root, "home");
                assertFalse(fixture.screen.isShowing());
            });
            CountDownLatch drained = new CountDownLatch(1);
            SwingUtilities.invokeAndWait(() -> {
                Timer timer = new Timer(360, event -> drained.countDown());
                timer.setRepeats(false);
                timer.start();
            });
            assertTrue(drained.await(3, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(fixture.roll.isEnabled());
                assertEquals(0, fixture.piece.getProgress());
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void reducedMotionSettlesAndMovesImmediatelyThroughTheSameControls() throws Exception {
        EffectSettings settings = new EffectSettings();
        settings.set(new EffectSettings.Values(true, false, false, 0, 0, 100, true, false));
        Fixture fixture = new Fixture(settings);
        try {
            SwingUtilities.invokeAndWait(() -> {
                fixture.roll.doClick(0);
                assertNotNull(find(fixture.screen, JLabel.class, label -> "Regular Dice: 6".equals(label.getText())));
                fixture.select();
                assertEquals(PieceLocation.TRACK, fixture.piece.getLocation());
                assertTrue(fixture.roll.isEnabled());
                fixture.roll.doClick(0);
                assertEquals(4, fixture.game.getLastRoll());
            });
        } finally {
            fixture.close();
        }
    }

    @Test
    void visibleCastleExitReenablesTheExtraRollAfterAnimation() throws Exception {
        Fixture fixture = new Fixture(new EffectSettings());
        try {
            awaitUi(fixture.roll::isEnabled);
            SwingUtilities.invokeAndWait(() -> fixture.roll.doClick(0));
            awaitUi(() -> find(fixture.screen, JLabel.class, label -> "Regular Dice: 6".equals(label.getText())) != null);
            SwingUtilities.invokeAndWait(() -> {
                fixture.select();
                assertFalse(fixture.roll.isEnabled());
                assertEquals(0, fixture.piece.getProgress());
            });
            awaitUi(fixture.roll::isEnabled);
            SwingUtilities.invokeAndWait(() -> {
                assertEquals(1, fixture.game.getTurnNumber());
                assertTrue(fixture.game.isExtraRollReady());
                fixture.roll.doClick(0);
                assertEquals(4, fixture.game.getLastRoll());
            });
        } finally {
            fixture.close();
        }
    }

    private static void awaitUi(BooleanSupplier condition) throws Exception {
        CountDownLatch reached = new CountDownLatch(1);
        Timer timer = new Timer(15, event -> {
            if (condition.getAsBoolean()) reached.countDown();
        });
        SwingUtilities.invokeAndWait(timer::start);
        try {
            assertTrue(reached.await(4, TimeUnit.SECONDS));
        } finally {
            SwingUtilities.invokeAndWait(timer::stop);
        }
    }

    private static <T extends Component> T find(Container parent, Class<T> type, Predicate<T> condition) {
        return descendants(parent).filter(type::isInstance).map(type::cast).filter(condition).findFirst().orElse(null);
    }

    private static Stream<Component> descendants(Container parent) {
        return Arrays.stream(parent.getComponents()).flatMap(component -> component instanceof Container child
                ? Stream.concat(Stream.of(child), descendants(child)) : Stream.of(component));
    }

    private static final class Fixture {
        final Game game = Game.start(new GameConfig(List.of(new GameConfig.Slot("Noa", PlayerColor.RED),
                new GameConfig.Slot("Sam", PlayerColor.BLUE))), Dice.scripted(6, 4));
        final Piece piece = game.getCurrentPlayer().getPieces().get(0);
        final CardLayout cards = new CardLayout();
        final JPanel root = new JPanel(cards);
        GameScreen screen;
        BoardPanel board;
        JButton roll;

        Fixture(EffectSettings settings) throws Exception {
            SwingUtilities.invokeAndWait(() -> {
                screen = new GameScreen(game.getPlayers(), game.getBoardGeometry(), settings, null);
                new GameplayController(game, screen);
                root.add(new JPanel(), "home");
                root.add(screen, "board");
                root.addNotify();
                cards.show(root, "board");
                screen.startMatchPresentation();
                board = find(screen, BoardPanel.class, ignored -> true);
                roll = find(screen, JButton.class, button -> button.getText() != null && button.getText().endsWith("Roll Dice"));
                board.setSize(624, 624);
                assertTrue(screen.isShowing());
            });
        }

        void select() {
            GridPoint cell = BoardGeometry.cellFor(piece);
            int x = 12 + cell.column() * 40 + 20;
            int y = 12 + cell.row() * 40 + 20;
            board.dispatchEvent(new MouseEvent(board, MouseEvent.MOUSE_CLICKED, 0, 0, x, y, x, y, 1, false,
                    MouseEvent.BUTTON1));
        }

        void close() throws Exception {
            SwingUtilities.invokeAndWait(root::removeNotify);
        }
    }

    private static boolean hasSignal(short[] wave) {
        for (short sample : wave) if (sample != 0) return true;
        return false;
    }
}
