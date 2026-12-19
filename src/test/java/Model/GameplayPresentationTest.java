package Model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static Model.BoardGeometry.SpecialSquare.SURPRISE;
import static Model.GameplayEvent.Travel.*;
import static Model.GameplayEvent.Type.*;
import static org.junit.jupiter.api.Assertions.*;

class GameplayPresentationTest {
    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void previewAndExecutedRouteCrossTheSameArrowsForAllDifficulties(Difficulty difficulty) {
        Game reference = start(difficulty, 2, 5);
        BoardGeometry board = reference.getBoardGeometry();
        PlayerColor color = reference.getCurrentPlayer().getColor();
        List<Integer> arrows = IntStream.range(1, board.getHomeEntryProgress(color))
                .filter(progress -> {
                    var arrow = board.getArrow(board.getTrackIndex(color, progress));
                    return arrow != null && arrow.color() == color;
                }).boxed().toList();
        assertEquals(difficulty.ordinal() + 1, arrows.size());
        for (int arrowProgress : arrows) {
            Game game = start(difficulty, 2, 5);
            Piece mover = game.getCurrentPlayer().getPieces().get(0);
            mover.placeAtProgress(arrowProgress - 1);
            assertTrue(game.roll().isMovePending());
            assertEquals(difficulty.ordinal() + 2, game.getPlayers().size());
            List<GridPoint> expected = List.of(board.routeCell(color, arrowProgress - 1),
                    board.routeCell(color, arrowProgress), board.routeCell(color, arrowProgress + 1));
            assertEquals(expected, game.getLegalPaths().get(mover));
            assertEquals(arrowProgress - 1, mover.getProgress());
            assertEquals(ActionResult.OK, game.move(mover));
            assertEquals(List.of(new GameplayEvent.Motion(mover, ROUTE, expected)), motions(game));
            assertTrue(game.getLegalPaths().isEmpty());
            if (arrowProgress + 1 == board.getHomeEntryProgress(color)) {
                assertTrue(cues(game).contains(HOME_ENTRY));
            }
        }
    }

    @Test
    void castleExitAndThirdSixReportTheActualActions() {
        Game game = start(Difficulty.EASY, 6, 0);
        Piece mover = game.getCurrentPlayer().getPieces().get(0);
        GridPoint slot = BoardGeometry.cellFor(mover);
        assertTrue(game.roll().isMovePending());
        assertEquals(2, game.getLegalPaths().get(mover).size());
        assertEquals(ActionResult.OK, game.move(mover));
        assertEquals(List.of(slot, BoardGeometry.cellFor(mover)), motions(game).get(0).path());
        assertEquals(List.of(CASTLE_EXIT, LANDING, PROTECTED), cues(game));
        assertTrue(game.isExtraRollReady());
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(mover));
        RollOutcome canceled = game.roll();
        assertTrue(canceled.isCanceled());
        assertFalse(game.isExtraRollReady());
        assertTrue(game.getLegalPaths().isEmpty());
        assertTrue(game.getActionEvents().isEmpty());
    }

    @Test
    void previewsStopBeforeAnOpponentBlockAndCaptureRecordsTheRealCastleSlot() {
        Game blocked = start(Difficulty.EASY, 6, 0);
        Piece mover = blocked.getCurrentPlayer().getPieces().get(0);
        mover.placeAtProgress(2);
        blocked.getCurrentPlayer().getPieces().stream().skip(1)
                .forEach(piece -> piece.placeAtProgress(piece.maxProgress()));
        BoardGeometry board = blocked.getBoardGeometry();
        Place defender = ordinaryTarget(blocked, 5);
        for (Piece piece : blocked.getPlayers().get(1).getPieces().subList(0, 2)) {
            piece.placeAtProgress(defender.opponent());
        }
        mover.placeAtProgress(defender.attacker() - 3);
        assertTrue(blocked.roll().isMovePending());
        List<GridPoint> preview = blocked.getLegalPaths().get(mover);
        assertEquals(3, preview.size());
        assertEquals(board.routeCell(mover.getOwner().getColor(), defender.attacker() - 1), preview.get(2));
        assertEquals(ActionResult.OK, blocked.move(mover));
        assertEquals(preview, motions(blocked).get(0).path());

        Game capture = start(Difficulty.EASY, 1, 0);
        Piece attacker = capture.getCurrentPlayer().getPieces().get(0);
        Piece victim = capture.getPlayers().get(1).getPieces().get(2);
        Place target = ordinaryTarget(capture, 5);
        GridPoint castle = BoardGeometry.cellFor(victim);
        attacker.placeAtProgress(target.attacker() - 1);
        victim.placeAtProgress(target.opponent());
        GridPoint impact = BoardGeometry.cellFor(victim);
        assertTrue(capture.roll().isMovePending());
        assertEquals(ActionResult.OK, capture.move(attacker));
        assertEquals(new GameplayEvent.Motion(victim, CAPTURE, List.of(impact, castle)), motions(capture).get(1));
        assertEquals(castle, BoardGeometry.cellFor(victim));
    }

    @Test
    void createsAndBreaksTheBlockOnlyWhenTheStackActuallyChanges() {
        Game game = start(Difficulty.EASY, 6, 0);
        Piece mover = game.getCurrentPlayer().getPieces().get(0);
        Place target = ordinaryTarget(game, 9);
        mover.placeAtProgress(target.attacker() - 6);
        game.getCurrentPlayer().getPieces().get(1).placeAtProgress(target.attacker());
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(mover));
        assertTrue(cues(game).contains(BLOCK_CREATED));
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(mover));
        assertTrue(cues(game).contains(BLOCK_REMOVED));
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void questionAnswersRecordTheActualSignedStepsOnce(Difficulty questionDifficulty) {
        for (boolean correct : List.of(true, false)) {
            Game game = start(Difficulty.MEDIUM, 1, 0);
            Piece mover = game.getCurrentPlayer().getPieces().get(0);
            BoardGeometry board = game.getBoardGeometry();
            PlayerColor color = mover.getOwner().getColor();
            var square = BoardGeometry.SpecialSquare.valueOf(questionDifficulty.name() + "_QUESTION");
            int target = questionDifficulty == Difficulty.HARD ? 72 : findSquare(game, square);
            mover.placeAtProgress(target - 1);
            assertTrue(game.roll().isMovePending());
            assertEquals(ActionResult.OK, game.move(mover));
            assertTrue(cues(game).contains(QUESTION));
            assertSame(mover.getOwner(), game.getActionEvents().stream()
                    .filter(GameplayEvent.Cue.class::isInstance).map(GameplayEvent.Cue.class::cast)
                    .filter(event -> event.type() == QUESTION).findFirst().orElseThrow().affectedPlayer());
            Question question = game.getPendingQuestion();
            assertEquals(questionDifficulty, question.getDifficulty());
            int choice = IntStream.range(0, 4).filter(index -> question.isCorrect(index) == correct).findFirst().orElseThrow();
            assertEquals(ActionResult.OK, game.answerQuestion(choice));
            int direction = correct ? 1 : -1;
            List<GridPoint> expected = IntStream.rangeClosed(0, question.steps())
                    .mapToObj(step -> board.routeCell(color, target + step * direction)).toList();
            assertEquals(new GameplayEvent.Motion(mover, ROUTE, expected), motions(game).get(0));
            assertEquals(correct ? CORRECT : INCORRECT, cues(game).get(0));
            assertEquals(new RoyalOutcome(correct ? RoyalOutcome.Kind.CORRECT : RoyalOutcome.Kind.INCORRECT,
                    direction * question.steps()), ((GameplayEvent.Cue) game.getActionEvents().get(0)).royalOutcome());
            assertSame(mover.getOwner(), royalCues(game).get(0).affectedPlayer());
            assertEquals(ActionResult.INVALID_ANSWER, game.answerQuestion(choice));
            assertTrue(game.getActionEvents().isEmpty());
        }
    }

    @ParameterizedTest
    @CsvSource({"0,FINAL_HOME,0", "1,NO_OPPONENT,0", "2,RETURN_TO_CASTLE,0",
            "3,RETREAT,-3", "6,SKIP_TURN,0", "9,EXTRA_ROLL,0"})
    void surprisePublishesOneResolvedAnnouncement(int draw, RoyalOutcome.Kind kind, int steps) {
        Game game = start(Difficulty.HARD, 1, draw);
        Piece mover = game.getCurrentPlayer().getPieces().get(0);
        mover.placeAtProgress(findSquare(game, SURPRISE) - 1);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(mover));
        assertEquals(List.of(new RoyalOutcome(kind, steps)), royalOutcomes(game));
        assertSame(mover.getOwner(), royalCues(game).get(0).affectedPlayer());
    }

    @ParameterizedTest
    @CsvSource({"1,0", "2,1"})
    void questionReportsBlockedOrShortenedMovement(int blockDistance, int resolvedSteps) {
        Game game = start(Difficulty.MEDIUM, 1, 0);
        Piece mover = game.getCurrentPlayer().getPieces().get(0);
        Player defender = game.getPlayers().get(1);
        BoardGeometry board = game.getBoardGeometry();
        int question = findSquare(game, BoardGeometry.SpecialSquare.MEDIUM_QUESTION);
        GridPoint block = board.routeCell(mover.getOwner().getColor(), question + blockDistance);
        int defenderProgress = IntStream.range(0, board.getHomeEntryProgress(defender.getColor()))
                .filter(progress -> board.routeCell(defender.getColor(), progress).equals(block))
                .findFirst().orElseThrow();
        defender.getPieces().subList(0, 2).forEach(piece -> piece.placeAtProgress(defenderProgress));
        mover.placeAtProgress(question - 1);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(mover));
        int correctChoice = IntStream.range(0, 4).filter(game.getPendingQuestion()::isCorrect)
                .findFirst().orElseThrow();
        assertEquals(ActionResult.OK, game.answerQuestion(correctChoice));
        assertEquals(List.of(new RoyalOutcome(RoyalOutcome.Kind.CORRECT, resolvedSteps)), royalOutcomes(game));
        assertEquals(question + resolvedSteps, mover.getProgress());
    }

    @Test
    void opponentSelectionAnnouncesAnotherOutcomeOnlyAfterTheTargetIsChosen() {
        Game game = start(Difficulty.HARD, 1, 1);
        Piece mover = game.getCurrentPlayer().getPieces().get(0);
        Piece opponent = game.getPlayers().get(1).getPieces().get(0);
        opponent.placeAtProgress(1);
        mover.placeAtProgress(findSquare(game, SURPRISE) - 1);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(mover));
        assertEquals(List.of(new RoyalOutcome(RoyalOutcome.Kind.CHOOSE_OPPONENT, 0)), royalOutcomes(game));
        assertSame(mover.getOwner(), royalCues(game).get(0).affectedPlayer());
        assertEquals(ActionResult.OK, game.move(opponent));
        assertEquals(List.of(new RoyalOutcome(RoyalOutcome.Kind.OPPONENT_RETREAT, -1)), royalOutcomes(game));
        assertSame(opponent.getOwner(), royalCues(game).get(0).affectedPlayer());
        assertEquals(0, opponent.getProgress());
    }

    private static List<RoyalOutcome> royalOutcomes(Game game) {
        return royalCues(game).stream().map(GameplayEvent.Cue::royalOutcome).toList();
    }

    private static List<GameplayEvent.Cue> royalCues(Game game) {
        return game.getActionEvents().stream().filter(GameplayEvent.Cue.class::isInstance)
                .map(GameplayEvent.Cue.class::cast).filter(event -> event.royalOutcome() != null).toList();
    }

    @Test
    void surpriseHomeIsATeleportAndProducesVictoryAfterArrival() {
        Game game = start(Difficulty.HARD, 1, 0);
        Player winner = game.getCurrentPlayer();
        Piece mover = winner.getPieces().get(0);
        winner.getPieces().stream().skip(1).forEach(piece -> piece.placeAtProgress(piece.maxProgress()));
        int target = findSquare(game, SURPRISE);
        mover.placeAtProgress(target - 1);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(mover));
        List<GameplayEvent.Motion> motion = motions(game);
        assertEquals(2, motion.size());
        assertEquals(ROUTE, motion.get(0).travel());
        assertEquals(new GameplayEvent.Motion(mover, TELEPORT,
                List.of(game.getBoardGeometry().routeCell(winner.getColor(), target), BoardGeometry.cellFor(mover))), motion.get(1));
        assertEquals(List.of(LANDING, PROTECTED, SURPRISE_POSITIVE, LANDING, FINAL_HOME, VICTORY), cues(game));
        assertEquals(List.of(winner), game.getRankings());
        assertFalse(game.isOver());
    }

    private static List<GameplayEvent.Motion> motions(Game game) {
        return game.getActionEvents().stream().filter(GameplayEvent.Motion.class::isInstance)
                .map(GameplayEvent.Motion.class::cast).toList();
    }

    private static List<GameplayEvent.Type> cues(Game game) {
        return game.getActionEvents().stream().filter(GameplayEvent.Cue.class::isInstance)
                .map(GameplayEvent.Cue.class::cast).map(GameplayEvent.Cue::type).toList();
    }

    private static int findSquare(Game game, BoardGeometry.SpecialSquare square) {
        BoardGeometry board = game.getBoardGeometry();
        PlayerColor color = game.getCurrentPlayer().getColor();
        return IntStream.range(8, board.getHomeEntryProgress(color) - 4)
                .filter(progress -> board.getSpecialSquare(board.getTrackIndex(color, progress)) == square)
                .findFirst().orElseThrow();
    }

    private record Place(int attacker, int opponent) { }

    private static Place ordinaryTarget(Game game, int earliest) {
        BoardGeometry board = game.getBoardGeometry();
        PlayerColor first = game.getCurrentPlayer().getColor();
        PlayerColor second = game.getPlayers().get(1).getColor();
        for (int i = earliest; i < board.getHomeEntryProgress(first) - 7; i++) {
            int index = board.getTrackIndex(first, i);
            if (board.isProtectedSquare(index)) continue;
            for (int j = 0; j < board.getHomeEntryProgress(second); j++) {
                if (board.getTrackIndex(second, j) == index) return new Place(i, j);
            }
        }
        throw new AssertionError("No shared ordinary square");
    }

    private static Game start(Difficulty difficulty, int regular, int surprise) {
        List<GameConfig.Slot> slots = Arrays.stream(new PlayerColor[]{PlayerColor.RED, PlayerColor.BLUE,
                        PlayerColor.GREEN, PlayerColor.YELLOW}).limit(difficulty.ordinal() + 2L)
                .map(color -> new GameConfig.Slot(color.getDisplayName(), color)).toList();
        GameConfig config = new GameConfig(slots, difficulty);
        Random events = new Random(0) {
            @Override public int nextInt(int bound) { return surprise; }
        };
        return new Game(MatchSetup.createPlayers(config, new Random(1)), () -> regular,
                difficulty == Difficulty.EASY ? null : () -> 2, () -> 6, events);
    }
}
