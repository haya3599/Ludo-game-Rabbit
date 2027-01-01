package Model;

import Controller.GameplayController;
import View.GameScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ComputerTurnTest {
    private GameScreen screen;
    private final AtomicReference<Game> rematch = new AtomicReference<>();

    private static Stream<JButton> buttons(Container parent) {
        return Arrays.stream(parent.getComponents()).flatMap(child ->
                child instanceof JButton b ? Stream.of(b)
                        : child instanceof Container c ? buttons(c) : Stream.empty());
    }

    private JButton button(String text) {
        return buttons(screen).filter(b -> b.getText() != null && b.getText().endsWith(text))
                .findFirst().orElseThrow();
    }

    private int questionLanding(BoardGeometry board, PlayerColor color) {
        for (int i = 2; i < board.getHomeEntryProgress(color) - 3; i++) {
            var square = board.getSpecialSquare(board.getTrackIndex(color, i));
            if (square != null && square.name().endsWith("QUESTION")
                    && board.getSpecialSquare(board.getTrackIndex(color, i - 1)) == null
                    && board.getSpecialSquare(board.getTrackIndex(color, i + 1)) == null) return i;
        }
        throw new AssertionError("Expected an isolated question square");
    }

    private void play(Game game, GameConfig config) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            screen = new GameScreen(game.getPlayers(), game.getBoardGeometry());
            screen.setOnRematch(() -> rematch.set(Game.start(config)));
            new GameplayController(game, screen);
            button("Roll Dice").doClick(0);
            assertTrue(game.getCurrentPlayer().isComputer());
            assertFalse(button("Roll Dice").isEnabled());
        });
    }

    @AfterEach
    void close() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            if (screen != null) screen.setVisible(false);
        });
    }

    @Test
    void passesWithoutMovesThenReleasesAndUsesExtraRoll() throws Exception {
        var config = ComputerStrategyTest.config(Difficulty.EASY, 3);
        Game game = Game.start(config, Dice.scripted(1, 2, 6, 3));
        var done = new CountDownLatch(1);
        game.addObserver(g -> {
            if (!g.getCurrentPlayer().isComputer()) done.countDown();
        });
        play(game, config);
        assertTrue(done.await(12, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> assertEquals(3, game.getPlayers().get(2).getPieces().get(0).getProgress()));
    }

    @Test
    void leavingCancelsPendingTurn() throws Exception {
        var config = ComputerStrategyTest.config(Difficulty.EASY, 2);
        Game game = Game.start(config, Dice.scripted(1, 6));
        play(game, config);
        var action = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            game.addObserver(g -> action.countDown());
            screen.setVisible(false);
        });
        assertFalse(action.await(2, TimeUnit.SECONDS));
    }

    @Test
    void computerWinsAndRematchKeepsIdentityWithFreshPieces() throws Exception {
        var config = ComputerStrategyTest.config(Difficulty.EASY, 2);
        Game game = Game.start(config, Dice.scripted(1, 1));
        Player ai = game.getPlayers().get(1);
        for (Piece piece : ai.getPieces()) piece.placeAtProgress(piece.maxProgress());
        ai.getPieces().get(0).placeAtProgress(Piece.MAX_PROGRESS - 1);
        var done = new CountDownLatch(1);
        game.addObserver(g -> {
            if (g.isOver()) done.countDown();
        });
        play(game, config);
        assertTrue(done.await(8, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            assertSame(ai, game.getRankings().get(0));
            button("Rematch").doClick(0);
            Player fresh = rematch.get().getPlayers().get(1);
            assertTrue(fresh.isComputer());
            assertEquals(ai.getAvatar(), fresh.getAvatar());
            assertEquals(PieceLocation.CASTLE, fresh.getPieces().get(0).getLocation());
        });
    }

    @Test
    void surpriseRetreatChainsIntoAnotherComputersQuestion() throws Exception {
        var config = ComputerStrategyTest.config(Difficulty.MEDIUM, 3);
        var players = MatchSetup.createPlayers(config, new Random(1));
        var board = players.get(0).getBoardGeometry();
        Random retreat = new Random(1) {
            @Override public int nextInt(int bound) { return 1; }
        };
        Game game = new Game(players, Dice.scripted(1, 1, 5), () -> 2, () -> 2, retreat,
                (level, random) -> ComputerStrategyTest.question(Difficulty.EASY));
        Piece mover = players.get(1).getPieces().get(0);
        Piece target = players.get(2).getPieces().get(0);
        for (int i = 2; i < board.getHomeEntryProgress(PlayerColor.BLUE); i++) {
            if (board.getSpecialSquare(board.getTrackIndex(PlayerColor.BLUE, i))
                    == BoardGeometry.SpecialSquare.SURPRISE) {
                mover.placeAtProgress(i - 1);
                break;
            }
        }
        target.placeAtProgress(questionLanding(board, PlayerColor.GREEN) + 3);
        var asked = new CountDownLatch(1);
        var done = new CountDownLatch(1);
        game.addObserver(g -> {
            if (g.getQuestionPlayer() == target.getOwner()) asked.countDown();
            if (g.getCurrentPlayer() == target.getOwner()) done.countDown();
        });
        play(game, config);
        assertTrue(asked.await(9, TimeUnit.SECONDS));
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }

    @Test
    void computerAnswersWithoutOpeningHumanPrompt() throws Exception {
        var config = ComputerStrategyTest.config(Difficulty.MEDIUM, 2);
        var players = MatchSetup.createPlayers(config, new Random(1));
        Game game = new Game(players, Dice.scripted(1, 1), () -> 2, () -> 2, new Random(1),
                (level, random) -> ComputerStrategyTest.question(Difficulty.EASY));
        var board = game.getBoardGeometry();
        Piece piece = players.get(1).getPieces().get(0);
        piece.placeAtProgress(questionLanding(board, PlayerColor.BLUE) - 1);
        assertTrue(piece.getProgress() > 0);
        var asked = new CountDownLatch(1);
        var done = new CountDownLatch(1);
        game.addObserver(g -> {
            if (g.getPendingQuestion() != null) asked.countDown();
            if (!g.getCurrentPlayer().isComputer()) done.countDown();
        });
        play(game, config);
        assertTrue(asked.await(8, TimeUnit.SECONDS));
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }
}
