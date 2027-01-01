package View;

import Model.Avatar;
import Model.GameConfig;
import Model.GameConfigValidator;
import Model.Dice;
import Model.Difficulty;
import Model.Game;
import Model.Piece;
import Model.PlayerColor;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class GameSetupScreenTest {

    @Test
    void computerSeatsReuseSwapsAndPreserveFriendNames() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameSetupScreen setup = new GameSetupScreen();
            var fields = components(setup).filter(JTextField.class::isInstance).map(JTextField.class::cast).toList();
            fields.get(1).setText("Sam");
            button(setup, "Play with AI"::equals).doClick(0);
            fields.get(0).setText(" luna AI ");
            button(setup.rabbitMenu(0), "PRINCESS"::equals).doClick(0);
            components(setup).filter(JToggleButton.class::isInstance).map(JToggleButton.class::cast)
                    .filter(b -> "Blue".equals(b.getToolTipText())).findFirst().orElseThrow().doClick(0);
            for (int count = 2; count <= 4; count++) {
                button(setup, Integer.toString(count)::equals).doClick(0);
                var config = setup.readConfig();
                assertTrue(config.hasAiOpponents());
                assertTrue(GameConfigValidator.validate(config).isValid());
                var players = Game.start(config).getPlayers();
                assertEquals(count, players.size());
                assertEquals(Avatar.PRINCESS, players.get(0).getAvatar());
                assertEquals(PlayerColor.BLUE, players.get(0).getColor());
                assertFalse(players.get(0).isComputer());
                assertTrue(players.stream().skip(1).allMatch(p -> p.isComputer()));
                assertFalse(fields.get(1).isEditable());
            }
            button(setup, "Play with Friends"::equals).doClick(0);
            assertEquals("Sam", fields.get(1).getText());
            assertEquals(4, components(setup).filter(JButton.class::isInstance).map(JButton.class::cast)
                    .filter(b -> "Change avatar  ▾".equals(b.getText())).count());
            assertTrue(fields.get(1).isEditable());
            assertFalse(setup.readConfig().hasAiOpponents());
        });
    }

    @Test
    void rabbitsSwapIndependentlyAndStayUniqueWhenPlayersJoin() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameSetupScreen setup = new GameSetupScreen();
            assertEquals(8, setup.rabbitMenu(0).getComponentCount());
            button(setup.rabbitMenu(0), "GAMER"::equals).doClick(0);
            button(setup.rabbitMenu(1), "GAMER"::equals).doClick(0);
            var slots = setup.readConfig().getSlots();
            assertEquals(Avatar.PRINCESS, slots.get(0).getAvatar());
            assertEquals(Avatar.GAMER, slots.get(1).getAvatar());
            assertEquals(PlayerColor.RED, slots.get(0).getColor());
            button(setup.rabbitMenu(0), "NINJA"::equals).doClick(0);
            button(setup, "4"::equals).doClick(0);
            Game game = Game.start(setup.readConfig(), Dice.scripted(6));
            assertEquals(4, game.getPlayers().stream().map(p -> p.getAvatar()).distinct().count());
            assertEquals(Avatar.NINJA, game.getPlayers().get(0).getAvatar());
            assertEquals(Avatar.GAMER, game.getPlayers().get(1).getAvatar());
        });
    }

    @Test
    void duplicateRabbitsAreRejectedEvenOutsideTheSetupScreen() {
        var config = new GameConfig(List.of(
                new GameConfig.Slot("Red", PlayerColor.RED, Avatar.COOL),
                new GameConfig.Slot("Blue", PlayerColor.BLUE, Avatar.COOL)));
        assertFalse(GameConfigValidator.validate(config).isValid());
    }

    @Test
    void clickingADifficultyStartsTheCorrespondingBoardAndPreservesPlayerDetails() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameSetupScreen setup = new GameSetupScreen();
            List<JTextField> names = components(setup).filter(JTextField.class::isInstance)
                    .map(JTextField.class::cast).toList();
            names.get(0).setText("Noa");
            button(setup, "3"::equals).doClick(0);
            components(setup).filter(JToggleButton.class::isInstance).map(JToggleButton.class::cast)
                    .filter(button -> "Blue".equals(button.getToolTipText())).findFirst().orElseThrow().doClick(0);

            AtomicReference<Game> started = new AtomicReference<>();
            setup.setOnStart(() -> started.set(Game.start(setup.readConfig(), Dice.scripted(6))));

            assertEquals(Difficulty.EASY, setup.readConfig().getDifficultyLevel());
            JButton easy = button(setup, "Easy"::equals);
            JButton medium = button(setup, "Medium"::equals);
            JButton start = button(setup, text -> text.startsWith("Start Game"));

            assertTrue(easy.isSelected());
            medium.doClick(0);
            assertTrue(medium.isSelected());
            assertFalse(easy.isSelected());
            start.doClick(0);

            Game game = started.get();
            assertEquals(Difficulty.MEDIUM, game.getBoardGeometry().getDifficulty());
            assertEquals(3, game.getPlayers().size());
            assertEquals("Noa", game.getPlayers().get(0).getName());
            assertEquals(PlayerColor.BLUE, game.getPlayers().get(0).getColor());
            assertEquals(PlayerColor.RED, game.getPlayers().get(1).getColor());
            GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
            try {
                assertTrue(components(screen).filter(JLabel.class::isInstance)
                        .map(JLabel.class::cast).anyMatch(label -> "MEDIUM GAME".equals(label.getText())));
                BoardPanel board = components(screen).filter(BoardPanel.class::isInstance)
                        .map(BoardPanel.class::cast).findFirst().orElseThrow();
                board.setSize(600, 600);
                Graphics2D graphics = new BufferedImage(600, 600, BufferedImage.TYPE_INT_ARGB).createGraphics();
                try {
                    board.paint(graphics);
                } finally {
                    graphics.dispose();
                }
                var piece = game.getCurrentPlayer().getPieces().get(0);
                var selected = new AtomicReference<Piece>();
                screen.setOnPieceSelected(selected::set);
                // First castle slot of the blue player, column 2 and row 11 on the Medium board.
                int cell = (600 - 24) / 17;
                int origin = (600 - cell * 17) / 2;
                board.dispatchEvent(new MouseEvent(board, MouseEvent.MOUSE_CLICKED, 0L, 0,
                        origin + 2 * cell + cell / 2, origin + 11 * cell + cell / 2, 1, false));
                assertSame(piece, selected.get());
            } finally {
                screen.setVisible(false);
            }

            easy.doClick(0);
            start.doClick(0);
            assertEquals(Difficulty.EASY, started.get().getBoardGeometry().getDifficulty());
        });
    }

    @Test
    void selectingHardStartsTheHardBoard() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GameSetupScreen setup = new GameSetupScreen();
            AtomicReference<Game> started = new AtomicReference<>();
            setup.setOnStart(() -> started.set(Game.start(setup.readConfig(), Dice.scripted(6))));

            JButton medium = button(setup, "Medium"::equals);
            JButton hard = button(setup, "Hard"::equals);
            medium.doClick(0);
            assertTrue(hard.isEnabled());
            hard.doClick(0);

            assertTrue(hard.isSelected());
            assertFalse(medium.isSelected());
            assertEquals(Difficulty.HARD, setup.readConfig().getDifficultyLevel());
            assertNull(started.get());
            button(setup, text -> text.startsWith("Start Game")).doClick(0);
            assertNotNull(started.get());
            assertEquals(Difficulty.HARD, started.get().getBoardGeometry().getDifficulty());
            assertEquals(19, started.get().getBoardGeometry().getGridSize());
            assertEquals(188, started.get().getBoardGeometry().getTrack().size());
        });
    }

    private static JButton button(Container root, Predicate<String> textMatches) {
        return components(root).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> textMatches.test(button.getText())).findFirst().orElseThrow();
    }

    private static Stream<Component> components(Container root) {
        return Stream.of(root.getComponents()).flatMap(child -> child instanceof Container container
                ? Stream.concat(Stream.of(child), components(container)) : Stream.of(child));
    }
}
