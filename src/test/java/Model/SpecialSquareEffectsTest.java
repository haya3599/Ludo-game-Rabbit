package Model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static Model.BoardGeometry.SpecialSquare.SURPRISE;
import static org.junit.jupiter.api.Assertions.*;

class SpecialSquareEffectsTest {
    private static final GameConfig CONFIG = new GameConfig(List.of(
            new GameConfig.Slot("Red", PlayerColor.RED), new GameConfig.Slot("Blue", PlayerColor.BLUE)),
            Difficulty.MEDIUM);

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void questionBankContainsTenDistinctFourOptionQuestionsPerDifficulty(Difficulty difficulty) {
        assertEquals(10, IntStream.range(0, 10)
                .mapToObj(index -> QuestionBank.pick(difficulty, fixedDraw(index)))
                .peek(question -> {
                    assertEquals(difficulty, question.getDifficulty());
                    assertEquals(4, question.getChoices().size());
                    assertEquals(1, IntStream.range(0, 4).filter(question::isCorrect).count());
                })
                .map(Question::getPrompt).distinct().count());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void answeringMovesThePieceInBothDirectionsAndResumesTheTurnFlow(Difficulty questionLevel) {
        var square = BoardGeometry.SpecialSquare.valueOf(questionLevel.name() + "_QUESTION");
        for (boolean correct : List.of(true, false)) {
            Game game = game(0, 1);
            Piece piece = currentPiece(game);
            // On this layout the other Hard question can lead to a second question.
            int landing = questionLevel == Difficulty.HARD ? 72 : landingProgress(game, piece, square);
            landAt(game, landing, 1);
            Question question = game.getPendingQuestion();
            assertNotNull(question);
            assertEquals(questionLevel, question.getDifficulty());
            assertFalse(game.roll().isAccepted());
            assertEquals(ActionResult.INVALID_ANSWER, game.answerQuestion(4));
            assertEquals(ActionResult.ANSWER_QUESTION, game.move(piece));
            int answer = IntStream.range(0, question.getChoices().size())
                    .filter(index -> question.isCorrect(index) == correct).findFirst().orElseThrow();

            assertEquals(ActionResult.OK, game.answerQuestion(answer));
            assertEquals(landing + (correct ? 1 : -1) * (questionLevel.ordinal() + 1), piece.getProgress());
            assertNull(game.getPendingQuestion());
            assertFalse(game.isMovePending());
            assertEquals(2, game.getTurnNumber());
            assertEquals(ActionResult.INVALID_ANSWER, game.answerQuestion(answer));
        }
    }

    @Test
    void forwardAndBackwardLandingsTriggerQuestionsEvenOnARevisitedSquare() {
        Game game = game(26, Dice.scripted(1), Dice.scripted(2), Dice.scripted(1), fixedDraw(0));
        Piece piece = currentPiece(game);
        landAt(game, 26, 1);

        answer(game, true);
        assertEquals(27, piece.getProgress());
        assertEquals(Difficulty.EASY, game.getPendingQuestion().getDifficulty());
        assertEquals(1, game.getTurnNumber());
        assertFalse(game.roll().isAccepted());

        answer(game, false);
        assertEquals(26, piece.getProgress());
        assertNotNull(game.getPendingQuestion());

        answer(game, false);
        assertEquals(25, piece.getProgress());
        assertNull(game.getPendingQuestion());
        assertEquals(2, game.getTurnNumber());
    }

    @Test
    void crossingAnotherQuestionWithoutLandingDoesNotTriggerIt() {
        Game game = game(0, 1);
        Piece piece = currentPiece(game);
        landAt(game, 64, 1);

        assertEquals(Difficulty.MEDIUM, game.getPendingQuestion().getDifficulty());
        answer(game, true);

        assertEquals(66, piece.getProgress());
        assertNull(game.getPendingQuestion());
        assertEquals(2, game.getTurnNumber());
    }

    @Test
    void movingBackFromAQuestionCanLandOnAndTriggerASurprise() {
        Game game = game(24, Dice.scripted(1), Dice.scripted(2), Dice.scripted(1), draws(0, 2));
        Piece piece = currentPiece(game);
        landAt(game, 36, 1);

        assertEquals(Difficulty.EASY, game.getPendingQuestion().getDifficulty());
        answer(game, false);

        assertEquals(PieceLocation.CASTLE, piece.getLocation());
        assertEquals(2, game.getTurnNumber());
    }

    @Test
    void aSurpriseCanMoveThePieceBackOntoAnotherSurprise() {
        Game game = game(13, Dice.scripted(1), Dice.scripted(2), Dice.scripted(1), draws(3, 2));
        Piece piece = currentPiece(game);
        landAt(game, 74, 1);

        assertEquals(PieceLocation.CASTLE, piece.getLocation());
        assertEquals(2, game.getTurnNumber());
    }

    @Test
    void aQuestionSquareAllowsCaptureButRequiresAnAnswerBeforeApplyingThePenalty() {
        Game game = game(0, 1);
        Piece attacker = currentPiece(game);
        Piece opponent = game.getPlayers().get(1).getPieces().get(0);
        var square = BoardGeometry.SpecialSquare.EASY_QUESTION;
        int landing = landingProgress(game, attacker, square);
        int targetIndex = game.getBoardGeometry().getTrackIndex(PlayerColor.RED, landing);
        int opponentProgress = IntStream.range(0, game.getBoardGeometry().getHomeEntryProgress(PlayerColor.BLUE))
                .filter(progress -> game.getBoardGeometry().getTrackIndex(PlayerColor.BLUE, progress) == targetIndex)
                .findFirst().orElseThrow();
        opponent.placeAtProgress(opponentProgress);

        land(game, square);

        assertEquals(PieceLocation.CASTLE, opponent.getLocation());
        var pending = game.getPendingQuestion();
        assertEquals(ActionResult.INVALID_ANSWER, game.answerQuestion(-1));
        assertSame(pending, game.getPendingQuestion());
        assertTrue(game.getActionEvents().isEmpty());
        assertEquals(landing, attacker.getProgress());
        assertEquals(ActionResult.OK, game.answerQuestion((pending.getCorrectChoice() + 1) % 4));
        assertEquals(landing - 1, attacker.getProgress());
    }

    @Test
    void surpriseDrawUsesTheSpecifiedProbabilities() {
        Map<SurpriseEffect, Long> counts = IntStream.range(0, 10).mapToObj(SurpriseEffect::fromDraw)
                .collect(Collectors.groupingBy(effect -> effect, Collectors.counting()));
        assertEquals(Map.of(SurpriseEffect.FINAL_HOME, 1L, SurpriseEffect.MOVE_OPPONENT_BACK, 1L,
                SurpriseEffect.RETURN_TO_CASTLE, 1L, SurpriseEffect.MOVE_BACK_THREE, 3L,
                SurpriseEffect.SKIP_NEXT_TURN, 3L, SurpriseEffect.EXTRA_ULTRABOOST, 1L), counts);
    }

    @Test
    void surpriseFinalHomeCanEndTheGameAndRecordTheWinner() {
        Game game = game(0, 1);
        Player player = game.getCurrentPlayer();
        Piece piece = currentPiece(game);
        player.getPieces().stream().skip(1).forEach(other -> other.placeAtProgress(other.maxProgress()));

        land(game, SURPRISE);

        assertTrue(piece.isFinished());
        assertTrue(game.isOver());
        assertEquals(List.of(player, game.getPlayers().get(1)), game.getRankings());
    }

    @Test
    void surpriseOpponentRetreatWaitsForSelectionAndRoundsUp() {
        Game game = game(1, 1, 5);
        Piece attacker = currentPiece(game);
        Piece target = game.getPlayers().get(1).getPieces().get(0);
        target.placeAtProgress(23);
        land(game, SURPRISE);

        assertEquals(List.of(target), game.getLegalPieces());
        assertEquals(ActionResult.CHOOSE_OPPONENT_PIECE, game.move(attacker));
        assertFalse(game.roll().isAccepted());
        assertEquals(ActionResult.OK, game.move(target));
        assertEquals(20, target.getProgress());
        assertEquals(2, game.getTurnNumber());
        assertFalse(game.isMovePending());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void anOpponentAnswersTheQuestionItsPieceRetreatedOnto(boolean correct) {
        Game game = game(1, Dice.scripted(1, 5), Dice.scripted(2), Dice.scripted(1), draws(1, 0));
        Player opponent = game.getPlayers().get(1);
        Piece target = opponent.getPieces().get(0);
        target.placeAtProgress(46);
        land(game, SURPRISE);

        assertEquals(ActionResult.OK, game.move(target));
        assertEquals(43, target.getProgress());
        assertSame(opponent, game.getQuestionPlayer());
        assertEquals(1, game.getTurnNumber());
        assertSame(opponent, game.getActionEvents().stream().filter(GameplayEvent.Cue.class::isInstance)
                .map(GameplayEvent.Cue.class::cast).filter(cue -> cue.type() == GameplayEvent.Type.QUESTION)
                .findFirst().orElseThrow().affectedPlayer());

        answer(game, correct);
        assertEquals(correct ? 44 : 42, target.getProgress());
        GameplayEvent.Cue feedback = (GameplayEvent.Cue) game.getActionEvents().get(0);
        assertEquals(correct ? GameplayEvent.Type.CORRECT : GameplayEvent.Type.INCORRECT, feedback.type());
        assertSame(opponent, feedback.affectedPlayer());
        assertSame(opponent, game.getCurrentPlayer());
        assertEquals(2, game.getTurnNumber());
    }

    @Test
    void anOpponentsBonusInterruptsAndThenResumesTheOriginalSixStreak() {
        Game game = game(1, Dice.scripted(6, 6, 5, 1, 6), Dice.scripted(1, 2, 2), Dice.scripted(1), draws(1, 9));
        Player original = game.getCurrentPlayer();
        Player opponent = game.getPlayers().get(1);
        Piece target = opponent.getPieces().get(0);
        target.placeAtProgress(30);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(currentPiece(game)));
        land(game, SURPRISE, 6);

        assertEquals(ActionResult.OK, game.move(target));
        assertSame(opponent, game.getCurrentPlayer());
        assertEquals(27, target.getProgress());
        assertEquals(2, game.getTurnNumber());

        assertFalse(game.roll().isMovePending());
        assertEquals("UltraBoost", game.getLastMultiplierDieName());
        assertSame(original, game.getCurrentPlayer());
        assertEquals(3, game.getTurnNumber());

        RollOutcome canceled = game.roll();
        assertFalse(canceled.isMovePending());
        assertTrue(canceled.getMessage().contains("Third consecutive six"));
        assertSame(opponent, game.getCurrentPlayer());
        assertEquals(4, game.getTurnNumber());
    }

    @Test
    void anOpponentCanWinFromAFinalHomeSurpriseDuringAnotherPlayersTurn() {
        Game game = game(1, Dice.scripted(1, 5), Dice.scripted(2), Dice.scripted(1), draws(1, 0));
        Player first = game.getCurrentPlayer();
        Player opponent = game.getPlayers().get(1);
        Piece target = opponent.getPieces().get(0);
        target.placeAtProgress(30);
        opponent.getPieces().stream().skip(1).forEach(other -> other.placeAtProgress(other.maxProgress()));
        land(game, SURPRISE);

        assertEquals(ActionResult.OK, game.move(target));
        assertTrue(game.isOver());
        assertEquals(List.of(opponent, first), game.getRankings());
    }

    @Test
    void anOpponentRetreatStopsBeforeADoubleBlock() {
        Game game = game(1, 1, 5);
        Piece target = game.getPlayers().get(1).getPieces().get(0);
        target.placeAtProgress(23);
        BoardGeometry board = game.getBoardGeometry();
        int blockedIndex = board.getTrackIndex(PlayerColor.BLUE, 21);
        int redProgress = IntStream.range(0, board.getHomeEntryProgress(PlayerColor.RED))
                .filter(progress -> board.getTrackIndex(PlayerColor.RED, progress) == blockedIndex)
                .findFirst().orElseThrow();
        for (Piece blocker : game.getCurrentPlayer().getPieces().subList(1, 3)) {
            blocker.placeAtProgress(redProgress);
        }

        land(game, SURPRISE);
        assertEquals(ActionResult.OK, game.move(target));
        assertEquals(22, target.getProgress());
    }

    @Test
    void hardBoardAlsoTriggersItsQuestionAndSurpriseSquares() {
        GameConfig hard = new GameConfig(CONFIG.getSlots(), Difficulty.HARD);
        Game questionGame = new Game(MatchSetup.createPlayers(hard, new Random(1)),
                Dice.scripted(1), Dice.scripted(2), Dice.scripted(6), fixedDraw(0));
        land(questionGame, BoardGeometry.SpecialSquare.HARD_QUESTION);
        assertNotNull(questionGame.getPendingQuestion());
        assertEquals(Difficulty.HARD, questionGame.getPendingQuestion().getDifficulty());

        Game surpriseGame = new Game(MatchSetup.createPlayers(hard, new Random(1)),
                Dice.scripted(1), Dice.scripted(2), Dice.scripted(6), fixedDraw(2));
        Piece moved = currentPiece(surpriseGame);
        land(surpriseGame, SURPRISE);
        assertEquals(PieceLocation.CASTLE, moved.getLocation());
    }

    @Test
    void retreatSurpriseCanEndWhenThereAreNoTargets() {
        Game game = game(1, 1);
        land(game, SURPRISE);
        assertEquals(2, game.getTurnNumber());
        assertFalse(game.isMovePending());
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3})
    void surpriseReturnsThePieceToCastleOrMovesItThreeStepsBack(int draw) {
        Game game = game(draw, 1);
        Piece piece = currentPiece(game);
        int landing = land(game, SURPRISE);
        assertEquals(draw == 2 ? -1 : landing - 3, piece.getProgress());
        assertEquals(2, game.getTurnNumber());
    }

    @Test
    void surpriseSkipsExactlyTheNextScheduledTurn() {
        Game game = game(6, 1, 1, 1);
        Player first = game.getCurrentPlayer();
        Player second = game.getPlayers().get(1);
        land(game, SURPRISE);
        assertSame(second, game.getCurrentPlayer());

        assertFalse(game.roll().isMovePending());
        assertSame(second, game.getCurrentPlayer());
        assertFalse(game.roll().isMovePending());
        assertSame(first, game.getCurrentPlayer());
    }

    @Test
    void bonusUsesUltraBoostAndIsNotCanceledByTwoEarlierSixes() {
        Dice regular = Dice.scripted(6, 6, 6, 4);
        Game game = game(9, regular, Dice.scripted(1, 2, 1), Dice.scripted(6));
        Player first = game.getCurrentPlayer();
        Piece piece = currentPiece(game);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(piece));
        land(game, SURPRISE, 6);

        assertSame(first, game.getCurrentPlayer());
        assertEquals(6, game.roll().getDiceRoll().multiplierValue());
        assertEquals("UltraBoost", game.getLastMultiplierDieName());
        assertTrue(game.isMovePending());
        assertEquals(ActionResult.OK, game.move(first.getPieces().get(1)));
        assertEquals(1, game.roll().getDiceRoll().multiplierValue());
        assertEquals("Boost", game.getLastMultiplierDieName());
    }

    private static Game game(int draw, int... regularValues) {
        int[] multiplierValues = new int[regularValues.length];
        Arrays.fill(multiplierValues, 2);
        return game(draw, Dice.scripted(regularValues), Dice.scripted(multiplierValues), Dice.scripted(6));
    }

    private static Game game(int draw, GameDie regular, GameDie boost, GameDie ultraBoost) {
        return game(1, regular, boost, ultraBoost, fixedDraw(draw));
    }

    private static Game game(long seed, GameDie regular, GameDie boost, GameDie ultraBoost, Random eventRandom) {
        return new Game(MatchSetup.createPlayers(CONFIG, new Random(seed)), regular, boost, ultraBoost, eventRandom);
    }

    private static Random draws(int... draws) {
        var remaining = Arrays.stream(draws).iterator();
        return new Random(0) {
            @Override
            public int nextInt(int bound) {
                assertTrue(remaining.hasNext(), "Unexpected extra landing effect");
                int draw = remaining.nextInt();
                assertTrue(draw < bound);
                return draw;
            }
        };
    }

    private static Random fixedDraw(int draw) {
        return new Random(0) {
            @Override
            public int nextInt(int bound) {
                assertTrue(draw < bound);
                return draw;
            }
        };
    }

    private static int land(Game game, BoardGeometry.SpecialSquare square) {
        return land(game, square, 1);
    }

    private static int land(Game game, BoardGeometry.SpecialSquare square, int steps) {
        int progress = landingProgress(game, currentPiece(game), square);
        landAt(game, progress, steps);
        return progress;
    }

    private static void landAt(Game game, int progress, int steps) {
        Piece piece = currentPiece(game);
        piece.placeAtProgress(progress - steps);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(piece));
    }

    private static void answer(Game game, boolean correct) {
        Question question = game.getPendingQuestion();
        assertNotNull(question);
        int answer = IntStream.range(0, 4).filter(index -> question.isCorrect(index) == correct)
                .findFirst().orElseThrow();
        assertEquals(ActionResult.OK, game.answerQuestion(answer));
    }

    private static int landingProgress(Game game, Piece piece, BoardGeometry.SpecialSquare square) {
        BoardGeometry board = game.getBoardGeometry();
        PlayerColor color = piece.getOwner().getColor();
        return IntStream.range(8, board.getHomeEntryProgress(color) - 4)
                .filter(progress -> board.getSpecialSquare(board.getTrackIndex(color, progress)) == square)
                .findFirst().orElseThrow();
    }

    private static Piece currentPiece(Game game) {
        return game.getCurrentPlayer().getPieces().get(0);
    }
}
