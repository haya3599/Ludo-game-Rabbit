package Model;

import Controller.GameplayController;
import View.BoardPanel;
import View.GameScreen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameCompletionScreenTest {
    @TempDir Path directory;

    @Test
    void finalMoveShowsScrollableRankingsAndKeepsHomeButtonAvailable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            String longName = "W".repeat(80);
            Game game = Game.start(new GameConfig(List.of(
                    new GameConfig.Slot(longName, PlayerColor.BLUE),
                    new GameConfig.Slot("Noa", PlayerColor.RED))), Dice.scripted(1));
            Player winner = game.getCurrentPlayer();
            List<Piece> pieces = winner.getPieces();
            for (Piece piece : pieces.subList(0, Player.PIECE_COUNT - 1)) {
                piece.placeAtProgress(Piece.MAX_PROGRESS);
            }
            Piece last = pieces.get(Player.PIECE_COUNT - 1);
            last.placeAtProgress(Piece.MAX_PROGRESS - 1);

            GameScreen screen = new GameScreen(game.getPlayers());
            try {
                AtomicBoolean homeSelected = new AtomicBoolean();
                screen.setOnLeave(() -> homeSelected.set(true));
                new GameplayController(game, screen);

                JButton roll = descendants(screen).filter(JButton.class::isInstance)
                        .map(JButton.class::cast).filter(button -> button.getText().endsWith("Roll Dice"))
                        .findFirst().orElseThrow();
                BoardPanel board = descendants(screen).filter(BoardPanel.class::isInstance)
                        .map(BoardPanel.class::cast).findFirst().orElseThrow();
                roll.doClick(0);
                clickPiece(board, last);

                assertTrue(game.isOver());
                assertFalse(roll.isEnabled());
                screen.setSize(1000, 700);
                layout(screen);
                JScrollPane rankings = descendants(screen).filter(JScrollPane.class::isInstance)
                        .map(JScrollPane.class::cast).findFirst().orElseThrow();
                Container rows = (Container) rankings.getViewport().getView();
                assertEquals(List.of("1.  " + longName + "  (Blue) — Finished",
                                "2.  Noa  (Red) — Remaining player"),
                        descendants(rows).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                                .map(JLabel::getText).toList());

                assertTrue(rankings.getHorizontalScrollBar().isVisible());
                Rectangle firstRow = rows.getComponent(0).getBounds();
                assertTrue(rankings.getViewport().getViewRect().contains(firstRow.x, firstRow.y));
                rankings.getHorizontalScrollBar().setValue(rankings.getHorizontalScrollBar().getMaximum());
                assertTrue(rankings.getViewport().getViewRect()
                        .contains(firstRow.x + firstRow.width - 1, firstRow.y));

                JButton home = descendants(screen).filter(JButton.class::isInstance)
                        .map(JButton.class::cast).filter(button -> button.getText().equals("Back to Home"))
                        .findFirst().orElseThrow();
                Rectangle homeBounds = SwingUtilities.convertRectangle(home.getParent(), home.getBounds(), screen);
                assertTrue(new Rectangle(screen.getSize()).contains(homeBounds));
                home.doClick(0);
                assertTrue(homeSelected.get());
            } finally {
                screen.setVisible(false);
            }
        });
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void completedGameIsSavedAfterImmediateReturnHome(Difficulty difficulty) throws Exception {
        Path historyFile = directory.resolve("history.csv");
        GameHistoryCsvStore history = new GameHistoryCsvStore(historyFile);
        long[] frozenSeconds = new long[1];
        SwingUtilities.invokeAndWait(() -> {
            FinalMove match = finalMove(difficulty, history);
            match.screen().setOnLeave(() -> match.screen().setVisible(false));
            try {
                match.play();
                assertTrue(match.game().isOver());
                frozenSeconds[0] = match.screen().getElapsedSeconds();
                button(match.screen(), "Back to Home").doClick(0);
                assertFalse(match.screen().isVisible());
            } finally {
                match.screen().setVisible(false);
            }
        });

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            while (!Files.exists(historyFile)) Thread.sleep(10);
        });
        List<GameHistoryEntry> results = history.load();
        assertEquals(1, results.size());
        assertEquals(1L, results.get(0).gameId());
        assertEquals(difficulty, results.get(0).difficulty());
        assertEquals(List.of("Mor", "Noa"), results.get(0).rankings());
        assertEquals(frozenSeconds[0], results.get(0).durationSeconds());
    }

    @Test
    void leavingBeforeFinalMoveDoesNotCreateHistory() throws Exception {
        Path historyFile = directory.resolve("history.csv");
        SwingUtilities.invokeAndWait(() -> {
            FinalMove match = finalMove(Difficulty.EASY, new GameHistoryCsvStore(historyFile));
            match.screen().setOnLeave(() -> match.screen().setVisible(false));
            button(match.screen(), "Back to Home").doClick(0);
            assertFalse(match.game().isOver());
            assertFalse(match.screen().isVisible());
        });
        assertFalse(Files.exists(historyFile));
    }

    @Test
    void failedSaveStillShowsResultsAndHomeButton() throws Exception {
        Path historyFile = directory.resolve("history.csv");
        String invalidCsv = "invalid header\n";
        Files.writeString(historyFile, invalidCsv);
        FinalMove[] matches = new FinalMove[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                FinalMove match = finalMove(Difficulty.HARD, new GameHistoryCsvStore(historyFile));
                matches[0] = match;
                match.screen().setOnLeave(() -> match.screen().setVisible(false));
                match.play();
                assertTrue(visibleLabel(match.screen(), "GAME COMPLETE"));
                assertTrue(button(match.screen(), "Back to Home").isEnabled());
            });
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
                AtomicBoolean warning = new AtomicBoolean();
                while (!warning.get()) {
                    SwingUtilities.invokeAndWait(() -> warning.set(visibleLabel(
                            matches[0].screen(), "This game could not be saved to history.")));
                    if (!warning.get()) Thread.sleep(10);
                }
            });
            assertEquals(invalidCsv, Files.readString(historyFile));
            SwingUtilities.invokeAndWait(() -> button(matches[0].screen(), "Back to Home").doClick(0));
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (matches[0] != null) matches[0].screen().setVisible(false);
            });
        }
    }

    private static FinalMove finalMove(Difficulty difficulty, GameHistoryCsvStore history) {
        Game game = Game.start(new GameConfig(List.of(
                new GameConfig.Slot("Mor", PlayerColor.BLUE),
                new GameConfig.Slot("Noa", PlayerColor.RED)), difficulty), Dice.scripted(1));
        List<Piece> pieces = game.getCurrentPlayer().getPieces();
        for (Piece piece : pieces.subList(0, Player.PIECE_COUNT - 1)) {
            piece.placeAtProgress(piece.maxProgress());
        }
        Piece last = pieces.get(Player.PIECE_COUNT - 1);
        last.placeAtProgress(last.maxProgress() - 1);
        GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
        new GameplayController(game, screen, history);
        return new FinalMove(game, screen, last);
    }

    private record FinalMove(Game game, GameScreen screen, Piece piece) {
        void play() {
            descendants(screen).filter(JButton.class::isInstance).map(JButton.class::cast)
                    .filter(button -> button.getText().endsWith("Roll Dice")).findFirst().orElseThrow().doClick(0);
            BoardPanel board = descendants(screen).filter(BoardPanel.class::isInstance)
                    .map(BoardPanel.class::cast).findFirst().orElseThrow();
            clickPiece(board, piece);
        }
    }

    private static JButton button(GameScreen screen, String text) {
        return descendants(screen).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    private static boolean visibleLabel(GameScreen screen, String text) {
        return descendants(screen).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .anyMatch(label -> label.isVisible() && text.equals(label.getText()));
    }

    private static void clickPiece(BoardPanel board, Piece piece) {
        int cellSize = 40;
        int boardPadding = 12;
        int size = piece.getOwner().getBoardGeometry().getGridSize() * cellSize + boardPadding * 2;
        board.setSize(size, size);
        GridPoint square = BoardGeometry.cellFor(piece);
        int x = boardPadding + square.column() * cellSize + cellSize / 2;
        int y = boardPadding + square.row() * cellSize + cellSize / 2;
        board.dispatchEvent(new MouseEvent(board, MouseEvent.MOUSE_CLICKED, 0, 0,
                x, y, 1, false, MouseEvent.BUTTON1));
    }

    private static Stream<Component> descendants(Container parent) {
        return Arrays.stream(parent.getComponents()).flatMap(component ->
                component instanceof Container child
                        ? Stream.concat(Stream.of(component), descendants(child))
                        : Stream.of(component));
    }

    private static void layout(Container parent) {
        parent.doLayout();
        for (Component component : parent.getComponents()) {
            if (component instanceof Container child) {
                layout(child);
            }
        }
    }
}
