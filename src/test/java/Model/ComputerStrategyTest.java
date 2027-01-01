package Model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ComputerStrategyTest {
    private final ComputerStrategy ai = new ComputerStrategy(new Random(42), .65);

    static GameConfig config(Difficulty difficulty, int count) {
        return new GameConfig(Arrays.stream(PlayerColor.values()).limit(count)
                .map(c -> new GameConfig.Slot(c.name(), c)).toList(), difficulty, true);
    }

    @ParameterizedTest
    @CsvSource({"EASY,2", "EASY,3", "EASY,4", "MEDIUM,2", "MEDIUM,3", "MEDIUM,4",
            "HARD,2", "HARD,3", "HARD,4"})
    void seededMatchCompletesWithLegalActions(Difficulty difficulty, int count) {
        var config = config(difficulty, count);
        var players = MatchSetup.createPlayers(config, new Random(17));
        Random dice = new Random(721);
        Game game = new Game(players, Dice.random(dice), difficulty == Difficulty.EASY ? null : Dice.random(dice),
                Dice.random(dice), new Random(8), (level, random) -> question(level));
        assertFalse(players.get(0).isComputer());
        assertTrue(players.stream().skip(1).allMatch(Player::isComputer));
        // Use the strategy as a scripted human too, to play through to the last ranking.
        for (int i = 0; i < 20000 && !game.isOver(); i++) {
            if (game.getPendingQuestion() != null) {
                assertEquals(ActionResult.OK, game.answerQuestion(ai.answer(game.getPendingQuestion())));
            } else if (game.isMovePending()) {
                Piece choice = ai.choosePiece(game);
                assertTrue(game.getLegalPieces().contains(choice));
                assertEquals(ActionResult.OK, game.move(choice));
            } else {
                assertTrue(game.roll().isAccepted());
            }
        }
        assertTrue(game.isOver());
        assertEquals(count, game.getRankings().stream().distinct().count());
    }

    static Question question(Difficulty level) {
        return new Question(level, "Which?", List.of("A", "B", "C", "D"), 2);
    }

    @Test
    void accuracyIsConfigurableAndErrorsUseAllDistractors() {
        var question = question(Difficulty.HARD);
        int[] counts = new int[4];
        for (int i = 0; i < 10000; i++) counts[ai.answer(question)]++;
        assertTrue(counts[2] > 6200 && counts[2] < 6800);
        for (int count : counts) assertTrue(count > 1000);
        assertEquals(2, new ComputerStrategy(new Random(), 1).answer(question));
        assertNotEquals(2, new ComputerStrategy(new Random(), 0).answer(question));
        assertThrows(IllegalArgumentException.class, () -> new ComputerStrategy(new Random(), -1));
    }

    @Test
    void prefersFinishingToRelease() {
        Game game = Game.start(config(Difficulty.EASY, 2), Dice.scripted(6));
        Piece piece = game.getCurrentPlayer().getPieces().get(3);
        piece.placeAtProgress(piece.maxProgress() - 6);
        game.roll();
        assertSame(piece, ai.choosePiece(game));
    }

    @Test
    void capturesButRespectsDoubleBlocks() {
        Game game = Game.start(config(Difficulty.EASY, 2), Dice.scripted(6));
        Piece piece = game.getCurrentPlayer().getPieces().get(3);
        var opponents = game.getPlayers().get(1).getPieces();
        int landing = 7;
        while (game.getBoardGeometry().isProtectedSquare(landing)) landing++;
        piece.placeAtProgress(landing - 6);
        opponents.get(0).placeAtProgress(landing + 13);
        game.roll();
        assertSame(piece, ai.choosePiece(game));
        opponents.get(1).placeAtProgress(landing + 13);
        assertFalse(game.getLegalPieces().contains(piece));
        assertEquals(PieceLocation.CASTLE, ai.choosePiece(game).getLocation());
    }
}
