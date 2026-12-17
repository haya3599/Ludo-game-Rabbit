package Model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class QuestionMovementTest {
    private static final List<String> OPTIONS = List.of("A", "B", "C", "D");
    private static final Question MEDIUM = new Question(Difficulty.MEDIUM, "Sample?", OPTIONS, 1);
    private static final GameConfig CONFIG = new GameConfig(List.of(
            new GameConfig.Slot("Red", PlayerColor.RED),
            new GameConfig.Slot("Blue", PlayerColor.BLUE)), Difficulty.MEDIUM);

    @Test
    @DisplayName("WB-HG-01 – Easy branch of Question.steps")
    void easyQuestionMovesOneStep() {
        Question question = new Question(Difficulty.EASY, "Sample?", OPTIONS, 0);
        assertEquals(1, question.steps());
    }

    @Test
    @DisplayName("WB-HG-02 – Hard branch of Question.steps")
    void hardQuestionMovesThreeSteps() {
        Question question = new Question(Difficulty.HARD, "Sample?", OPTIONS, 0);
        assertEquals(3, question.steps());
    }

    @Test
    @DisplayName("BB-HG-01 – Correct answer B on a Medium square")
    void correctAnswerAdvancesRedTwoSteps() {
        Game game = mediumQuestionWithClearDestinations();
        assertEquals(ActionResult.OK, game.answerQuestion(1));
        assertEquals(66, redPiece(game).getProgress());
        assertNull(game.getPendingQuestion());
    }

    @Test
    @DisplayName("BB-HG-02 – Incorrect answer D on a Medium square")
    void incorrectAnswerMovesRedBackTwoSteps() {
        Game game = mediumQuestionWithClearDestinations();
        assertEquals(ActionResult.OK, game.answerQuestion(3));
        assertEquals(62, redPiece(game).getProgress());
        assertNull(game.getPendingQuestion());
    }

    @Test
    @DisplayName("UT-101 – Revisiting a question square draws a fresh question")
    void revisitingSquareUsesTheNewAnswerKeyBeforeEndingTurn() {
        // Seed 26 places adjacent Easy questions at 26 and 27.
        Game game = landOnQuestion(26, 26,
                new Question(Difficulty.EASY, "First?", OPTIONS, 0),
                new Question(Difficulty.EASY, "Second?", OPTIONS, 1),
                new Question(Difficulty.EASY, "Third?", OPTIONS, 2));
        Piece red = redPiece(game);

        assertEquals(ActionResult.OK, game.answerQuestion(0));
        assertEquals(27, red.getProgress());
        assertEquals("Second?", game.getPendingQuestion().getPrompt());
        assertEquals(1, game.getTurnNumber());

        assertEquals(ActionResult.OK, game.answerQuestion(0));
        assertEquals(26, red.getProgress());
        assertEquals("Third?", game.getPendingQuestion().getPrompt());
        assertEquals(1, game.getTurnNumber());

        assertEquals(ActionResult.OK, game.answerQuestion(0));
        assertEquals(25, red.getProgress());
        assertNull(game.getPendingQuestion());
        assertEquals(2, game.getTurnNumber());
        assertEquals(PlayerColor.BLUE, game.getCurrentPlayer().getColor());
    }

    @Test
    @DisplayName("UT-102 – Crossing a question square does not draw another question")
    void crossingQuestionSquareConsumesOnlyTheLandingQuestion() {
        Game game = landOnQuestion(1, 64, MEDIUM);
        BoardGeometry board = game.getBoardGeometry();
        assertEquals(BoardGeometry.SpecialSquare.MEDIUM_QUESTION,
                board.getSpecialSquare(board.getTrackIndex(PlayerColor.RED, 65)));

        assertEquals(ActionResult.OK, game.answerQuestion(1));
        assertEquals(66, redPiece(game).getProgress());
        assertNull(game.getPendingQuestion());
        assertEquals(2, game.getTurnNumber());
    }

    private static Game mediumQuestionWithClearDestinations() {
        // Seed 55 leaves both 62 and 66 clear of landing effects.
        Game game = landOnQuestion(55, 64, MEDIUM);
        Question question = game.getPendingQuestion();
        assertEquals(Difficulty.MEDIUM, question.getDifficulty());
        assertEquals(OPTIONS, question.getChoices());
        return game;
    }

    private static Game landOnQuestion(long seed, int progress, Question... questions) {
        var bank = new ArrayDeque<>(List.of(questions));
        Game game = new Game(MatchSetup.createPlayers(CONFIG, new Random(seed)),
                Dice.scripted(1), Dice.scripted(2), Dice.scripted(1), new Random(0),
                (difficulty, random) -> {
                    assertFalse(bank.isEmpty(), "Unexpected question draw");
                    Question next = bank.removeFirst();
                    assertEquals(next.getDifficulty(), difficulty);
                    return next;
                });
        Piece red = redPiece(game);
        red.placeAtProgress(progress - 1);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(red));
        assertEquals(progress, red.getProgress());
        assertNotNull(game.getPendingQuestion());
        return game;
    }

    private static Piece redPiece(Game game) {
        return game.getPlayers().get(0).getPieces().get(0);
    }
}
