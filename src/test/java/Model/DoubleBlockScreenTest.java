package Model;

import Controller.GameplayController;
import View.BoardPanel;
import View.GameScreen;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static Model.DoubleBlockTest.*;
import static org.junit.jupiter.api.Assertions.*;

class DoubleBlockScreenTest {
    private static final int CELL_SIZE = 60;
    private static final int PADDING = 12;

    @Test
    void controllerHighlightsFullMovesAndBothStackedPawnsCanBeSelected() throws Exception {
        verifySelection(false);
    }

    @Test
    void controllerHighlightsFallbacksAndAppliesTheirActualDestination() throws Exception {
        verifySelection(true);
    }

    private static void verifySelection(boolean fallback) throws Exception {
        Field highlights = BoardPanel.class.getDeclaredField("highlights");
        highlights.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> {
            Game game = easy(6, 6);
            Piece left = piece(game, 0, 0);
            Piece right = piece(game, 0, 1);
            Piece other = piece(game, 0, 2);
            int start = fallback ? 2 : 9;
            left.placeAtProgress(start);
            right.placeAtProgress(start);
            other.placeAtProgress(fallback ? 3 : 2);
            piece(game, 0, 3).placeAtProgress(left.maxProgress());
            stack(game, 1, 2, 17);

            GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
            try {
                new GameplayController(game, screen);
                JButton roll = descendants(screen).filter(JButton.class::isInstance)
                        .map(JButton.class::cast).filter(button -> button.getText().endsWith("Roll Dice"))
                        .findFirst().orElseThrow();
                BoardPanel board = descendants(screen).filter(BoardPanel.class::isInstance)
                        .map(BoardPanel.class::cast).findFirst().orElseThrow();
                int side = BoardGeometry.GRID_SIZE * CELL_SIZE + PADDING * 2;
                board.setSize(side, side);

                roll.doClick(0);
                assertEquals(List.of(left, right), highlights.get(board));
                GridPoint square = BoardGeometry.cellFor(left);
                int x = center(square.column());
                int y = center(square.row());
                BufferedImage before = paint(board);
                click(board, x + CELL_SIZE / 6, y + CELL_SIZE / 12);
                assertEquals(fallback ? 3 : 15, right.getProgress());
                assertEquals(start, left.getProgress());
                assertEquals(List.of(), highlights.get(board));
                BufferedImage after = paint(board);
                assertNotEquals(before.getRGB(x + CELL_SIZE / 6, y - 15),
                        after.getRGB(x + CELL_SIZE / 6, y - 15));

                roll.doClick(0);
                assertTrue(((List<?>) highlights.get(board)).contains(left));
                click(board, x, y);
                assertEquals(fallback ? 3 : 15, left.getProgress());
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            } finally {
                screen.setVisible(false);
            }
        });
    }

    private static int center(int coordinate) {
        return PADDING + coordinate * CELL_SIZE + CELL_SIZE / 2;
    }

    private static void click(BoardPanel board, int x, int y) {
        board.dispatchEvent(new MouseEvent(board, MouseEvent.MOUSE_CLICKED, 0, 0,
                x, y, 1, false, MouseEvent.BUTTON1));
    }

    private static BufferedImage paint(BoardPanel board) {
        BufferedImage image = new BufferedImage(board.getWidth(), board.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        board.paint(graphics);
        graphics.dispose();
        return image;
    }

    private static Stream<Component> descendants(Container parent) {
        return Arrays.stream(parent.getComponents()).flatMap(component ->
                component instanceof Container child
                        ? Stream.concat(Stream.of(component), descendants(child))
                        : Stream.of(component));
    }
}
