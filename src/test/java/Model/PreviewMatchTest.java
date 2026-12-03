package Model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PreviewMatchTest {
    @Test
    void gameOverSampleComesFromACompletedFourPlayerMatch() {
        Game game = PreviewMatch.RESULTS.create();
        assertTrue(game.isOver());
        assertEquals(List.of("Maya Cohen", "Daniel Levi", "Noa Ben-David", "Omar Haddad"),
                game.getRankings().stream().map(Player::getName).toList());
        assertEquals(List.of(true, true, true, false), game.getRankings().stream().map(Player::isFinished).toList());
        assertNotSame(game.getRankings().get(0), PreviewMatch.RESULTS.create().getRankings().get(0));
    }

    @Test
    void diceAndGlowUseRealRollsAndLegalPaths() {
        Game dice = PreviewMatch.DICE.create();
        assertNull(dice.getLastDiceRoll());
        assertEquals(new DiceRoll(6, 2), dice.roll().getDiceRoll());

        Game glow = PreviewMatch.GLOW.create();
        assertEquals(glow.getCurrentPlayer().getPieces().subList(0, 3), glow.getLegalPieces());
        assertTrue(glow.getLegalPaths().values().stream().allMatch(path -> path.size() == 5));
    }

    @ParameterizedTest
    @CsvSource({"BLOCK_FORMED,BLOCK_CREATED", "BLOCK_BROKEN,BLOCK_REMOVED", "SURPRISE_BONUS,SURPRISE_POSITIVE",
            "SURPRISE_RETREAT,SURPRISE_NEGATIVE", "HOME,FINAL_HOME", "PLAYER_FINISHED,VICTORY"})
    void previewActionsEmitTheExistingGameplayEvents(PreviewMatch sample, GameplayEvent.Type expected) {
        Game game = sample.create();
        assertEquals(ActionResult.OK, game.move(game.getCurrentPlayer().getPieces().get(0)));
        assertTrue(game.getActionEvents().stream().anyMatch(event -> event instanceof GameplayEvent.Cue cue
                && cue.type() == expected));
        assertFalse(game.isOver());
    }

    @Test
    void movementAndCaptureUseTheModelPaths() {
        Game movement = PreviewMatch.MOVEMENT.create();
        Piece pawn = movement.getCurrentPlayer().getPieces().get(0);
        List<GridPoint> path = movement.getLegalPaths().get(pawn);
        assertEquals(7, path.size());
        assertEquals(ActionResult.OK, movement.move(pawn));
        assertTrue(movement.getActionEvents().contains(new GameplayEvent.Motion(pawn, GameplayEvent.Travel.ROUTE, path)));

        Game capture = PreviewMatch.CAPTURE.create();
        Piece victim = capture.getPlayers().get(1).getPieces().get(0);
        assertEquals(ActionResult.OK, capture.move(capture.getCurrentPlayer().getPieces().get(0)));
        assertEquals(PieceLocation.CASTLE, victim.getLocation());
        assertTrue(capture.getActionEvents().stream().anyMatch(event -> event instanceof GameplayEvent.Motion motion
                && motion.travel() == GameplayEvent.Travel.CAPTURE && motion.piece() == victim));
    }

    @ParameterizedTest
    @EnumSource(value = PreviewMatch.class, names = {"CORRECT", "INCORRECT"})
    void answerSampleUsesTheOriginalQuestionAndItsRewardOrPenalty(PreviewMatch sample) {
        Game game = sample.create();
        Piece pawn = game.getCurrentPlayer().getPieces().get(0);
        assertEquals(ActionResult.OK, game.move(pawn));
        int landed = pawn.getProgress();
        Question question = game.getPendingQuestion();
        assertNotNull(question);
        assertEquals(Difficulty.EASY, question.getDifficulty());
        assertEquals(ActionResult.OK, game.answerQuestion(sample.answer(question)));
        assertEquals(landed + (sample == PreviewMatch.CORRECT ? 1 : -1), pawn.getProgress());
        assertNull(game.getPendingQuestion());
    }
}
