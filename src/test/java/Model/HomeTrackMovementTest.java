package Model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class HomeTrackMovementTest {
    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void eitherTrackCanBeSelectedUsingItsOwnDistance(Difficulty difficulty) {
        for (boolean chooseHome : List.of(false, true)) {
            Game game = start(difficulty, 2, 3);
            List<Piece> pieces = game.getCurrentPlayer().getPieces();
            Piece shared = pieces.get(0);
            Piece home = pieces.get(1);
            shared.placeAtProgress(2);
            int homeStart = home.maxProgress() - 4;
            home.placeAtProgress(homeStart);

            assertTrue(game.roll().isMovePending());
            assertEquals(List.of(shared, home), game.getLegalPieces());
            assertEquals(ActionResult.OK, game.move(chooseHome ? home : shared));
            assertEquals(chooseHome ? 2 : 6, shared.getProgress());
            assertEquals(homeStart + (chooseHome ? 2 : 0), home.getProgress());
            assertFalse(home.isFinished());
            assertFalse(game.isMovePending());
            assertEquals(2, game.getTurnNumber());
            assertSame(game.getPlayers().get(1), game.getCurrentPlayer());
        }
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void homeCanFinishExactlyButCannotOvershoot(Difficulty difficulty) {
        Game game = start(difficulty, 2, 3);
        List<Piece> pieces = game.getCurrentPlayer().getPieces();
        Piece exact = pieces.get(0);
        Piece overshoot = pieces.get(1);
        exact.placeAtProgress(exact.maxProgress() - 2);
        overshoot.placeAtProgress(overshoot.maxProgress() - 1);

        assertTrue(game.roll().isMovePending());
        assertEquals(List.of(exact), game.getLegalPieces());
        assertEquals(ActionResult.ILLEGAL_MOVE, game.move(overshoot));
        assertEquals(overshoot.maxProgress() - 1, overshoot.getProgress());
        assertTrue(game.isMovePending());
        assertEquals(ActionResult.OK, game.move(exact));
        assertTrue(exact.isFinished());
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void zeroSharedDistanceStillAllowsHomeToMove(Difficulty difficulty) {
        Game game = start(difficulty, 2, 1);
        List<Piece> pieces = game.getCurrentPlayer().getPieces();
        Piece shared = pieces.get(0);
        Piece home = pieces.get(1);
        shared.placeAtProgress(2);
        home.placeAtProgress(home.maxProgress() - 2);

        RollOutcome outcome = game.roll();
        assertTrue(outcome.isMovePending());
        assertEquals(0, outcome.getDiceRoll().movementSteps());
        assertEquals(List.of(home), game.getLegalPieces());
        assertEquals(ActionResult.ILLEGAL_MOVE, game.move(shared));
        assertEquals(ActionResult.OK, game.move(home));
        assertTrue(home.isFinished());
        assertEquals(2, shared.getProgress());
        assertEquals(2, game.getTurnNumber());
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void crossingIntoHomeKeepsTheOriginalSharedDistance(Difficulty difficulty) {
        Game game = start(difficulty, 2, 3);
        Piece piece = game.getCurrentPlayer().getPieces().get(0);
        int entry = game.getBoardGeometry().getHomeEntryProgress(piece.getOwner().getColor());
        piece.placeAtProgress(entry - 1);

        assertTrue(game.roll().isMovePending());
        assertEquals(List.of(piece), game.getLegalPieces());
        assertEquals(ActionResult.OK, game.move(piece));
        assertEquals(PieceLocation.HOME, piece.getLocation());
        assertEquals(3, piece.getHomeIndex());
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void fullHomeMoveTakesPriorityOverSharedFallback(Difficulty difficulty) {
        for (boolean homeCanFinish : List.of(false, true)) {
            Game game = start(difficulty, 2, 3);
            BoardGeometry board = game.getBoardGeometry();
            GridPoint blueStart = board.routeCell(PlayerColor.BLUE, 0);
            int block = IntStream.range(0, board.getHomeEntryProgress(PlayerColor.RED))
                    .filter(progress -> board.routeCell(PlayerColor.RED, progress).equals(blueStart))
                    .findFirst().orElseThrow();
            for (Piece blue : game.getPlayers().get(1).getPieces().subList(0, 2)) {
                blue.placeAtProgress(0);
            }
            List<Piece> pieces = game.getCurrentPlayer().getPieces();
            Piece shared = pieces.get(0);
            Piece home = pieces.get(1);
            shared.placeAtProgress(block - 2);
            home.placeAtProgress(home.maxProgress() - (homeCanFinish ? 2 : 1));

            assertTrue(game.roll().isMovePending());
            assertEquals(List.of(homeCanFinish ? home : shared), game.getLegalPieces());
            if (homeCanFinish) {
                assertEquals(ActionResult.ILLEGAL_MOVE, game.move(shared));
                assertEquals(block - 2, shared.getProgress());
                assertEquals(ActionResult.OK, game.move(home));
                assertTrue(home.isFinished());
            } else {
                assertEquals(ActionResult.OK, game.move(shared));
                assertEquals(block - 1, shared.getProgress());
            }
        }
    }

    private static Game start(Difficulty difficulty, int regular, int multiplier) {
        GameConfig config = new GameConfig(List.of(new GameConfig.Slot("Noa", PlayerColor.RED),
                new GameConfig.Slot("Sam", PlayerColor.BLUE)), difficulty);
        return Game.start(config, Dice.scripted(regular), Dice.scripted(multiplier), new Random(1));
    }
}
