package Model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class DoubleBlockTest {
    @Test
    void formingAndSplittingAPairChangesOpponentPassage() {
        Game game = easy(1, 3, 1, 2);
        Piece red = piece(game, 0, 0);
        Piece partner = piece(game, 0, 1);
        Piece blue = piece(game, 1, 0);
        red.placeAtProgress(2);
        partner.placeAtProgress(3);
        blue.placeAtProgress(14);

        game.roll();
        assertEquals(ActionResult.OK, game.move(red));
        assertEquals(BoardGeometry.cellFor(partner), BoardGeometry.cellFor(red));
        game.roll();
        assertEquals(List.of(blue), game.getLegalPieces());
        assertEquals(ActionResult.OK, game.move(blue));
        assertEquals(15, blue.getProgress());

        game.roll();
        assertEquals(List.of(red, partner), game.getLegalPieces());
        assertEquals(ActionResult.OK, game.move(partner));
        assertEquals(3, red.getProgress());
        assertEquals(4, partner.getProgress());
        game.roll();
        assertEquals(ActionResult.OK, game.move(blue));
        assertEquals(17, blue.getProgress());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void fullMoveSuppressesPartialRegardlessOfPieceOrder(int fullIndex) {
        Game game = easy(3);
        Piece full = piece(game, 0, fullIndex);
        Piece partial = piece(game, 0, 1 - fullIndex);
        full.placeAtProgress(9);
        partial.placeAtProgress(2);
        stack(game, 1, 2, 17);

        game.roll();
        assertEquals(List.of(full), game.getLegalPieces());
        assertEquals(ActionResult.ILLEGAL_MOVE, game.move(partial));
        assertEquals(2, partial.getProgress());
        assertEquals(17, piece(game, 1, 0).getProgress());
        assertEquals(1, game.getTurnNumber());
        assertTrue(game.isMovePending());
        assertEquals(ActionResult.OK, game.move(full));
        assertEquals(12, full.getProgress());
    }

    @Test
    void multiplePositivePartialsAreSelectableAndFirstBlockWins() {
        Game game = easy(6);
        for (Piece red : game.getCurrentPlayer().getPieces()) red.placeAtProgress(0);
        Piece first = piece(game, 0, 0);
        Piece second = piece(game, 0, 1);
        first.placeAtProgress(1);
        second.placeAtProgress(2);
        stack(game, 1, 2, 16);
        piece(game, 1, 2).placeAtProgress(19);
        piece(game, 1, 3).placeAtProgress(19);

        game.roll();
        assertEquals(List.of(first, piece(game, 0, 2), piece(game, 0, 3)), game.getLegalPieces());
        assertEquals(ActionResult.OK, game.move(first));
        assertEquals(2, first.getProgress());
        assertEquals(1, game.getTurnNumber());
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void adjacentStackPreventsLandingAndPassing(int count) {
        Game game = easy(1);
        Piece red = piece(game, 0, 0);
        red.placeAtProgress(2);
        stack(game, 1, count, 16);
        game.roll();
        assertFalse(game.isMovePending());
        assertEquals(2, game.getTurnNumber());
        assertEquals(2, red.getProgress());
        assertTrue(game.getLegalPieces().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void fallbackCapturesOnlyAtItsActualUnprotectedDestination(boolean protectedSquare) {
        Game game = easy(3);
        int stop = protectedSquare ? PlayerColor.GREEN.getStartIndex() : IntStream.range(4, 11)
                .filter(index -> !game.getBoardGeometry().isProtectedSquare(index))
                .findFirst().orElseThrow();
        Piece red = piece(game, 0, 0);
        red.placeAtProgress(stop - 1);
        stack(game, 1, 2, stop + 14);
        Piece single = piece(game, 1, 2);
        single.placeAtProgress(stop + 13);

        game.roll();
        assertEquals(ActionResult.OK, game.move(red));
        assertEquals(stop, red.getProgress());
        assertEquals(protectedSquare ? PieceLocation.TRACK : PieceLocation.CASTLE, single.getLocation());
        assertEquals(stop + 14, piece(game, 1, 0).getProgress());
    }

    @Test
    void protectedSquareBlocksEntryButAllowsAnExistingOccupantToLeave() {
        Game game = easy(3);
        Piece resident = piece(game, 0, 0);
        Piece approaching = piece(game, 0, 1);
        int start = PlayerColor.GREEN.getStartIndex();
        resident.placeAtProgress(start);
        approaching.placeAtProgress(start - 2);
        stack(game, 1, 2, start + 13);
        game.roll();
        assertEquals(List.of(resident), game.getLegalPieces());
        assertEquals(ActionResult.OK, game.move(resident));
        assertEquals(start + 3, resident.getProgress());
    }

    @Test
    void castleExitCountsAsFullAndCanFormAFriendlyBlock() {
        Game game = easy(6);
        Piece moving = piece(game, 0, 0);
        Piece exiting = piece(game, 0, 1);
        moving.placeAtProgress(2);
        piece(game, 0, 2).placeAtProgress(0);
        stack(game, 1, 2, 17);

        game.roll();
        assertEquals(List.of(exiting, piece(game, 0, 3)), game.getLegalPieces());
        assertEquals(ActionResult.OK, game.move(exiting));
        assertEquals(0, exiting.getProgress());
        assertEquals(1, game.getTurnNumber());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void opponentBlockOnStartPreventsCastleExitButOnlyTheThirdSixPassesTheTurn(Difficulty difficulty) {
        GameDie multiplier = difficulty == Difficulty.EASY ? null : Dice.scripted(2, 2, 2);
        Game game = game(difficulty, Dice.scripted(6, 6, 6), multiplier);
        blockRedStart(game);

        for (int roll = 0; roll < 2; roll++) {
            assertFalse(game.roll().isMovePending());
            assertEquals(1, game.getTurnNumber());
            assertEquals(game.getPlayers().get(0), game.getCurrentPlayer());
        }
        assertEquals(PieceLocation.CASTLE, piece(game, 0, 0).getLocation());
        assertFalse(game.roll().isMovePending());
        assertEquals(2, game.getTurnNumber());
        assertEquals(game.getPlayers().get(1), game.getCurrentPlayer());
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void blockedCastleExitOnZeroStepSixPreservesReroll(Difficulty difficulty) {
        Game game = game(difficulty, () -> 6, () -> 1);
        blockRedStart(game);
        game.roll();
        assertEquals(1, game.getTurnNumber());
        assertFalse(game.isMovePending());
        assertTrue(game.getLegalPieces().isEmpty());
        assertEquals(PieceLocation.CASTLE, piece(game, 0, 0).getLocation());
    }

    @Test
    void thirdRegularSixStillCancelsAfterTwoPartialMoves() {
        Game game = easy(6, 6, 6);
        Piece first = piece(game, 0, 0);
        Piece second = piece(game, 0, 1);
        for (Piece red : game.getCurrentPlayer().getPieces()) red.placeAtProgress(0);
        stack(game, 1, 2, 17);
        for (Piece selected : List.of(first, second)) {
            game.roll();
            assertEquals(ActionResult.OK, game.move(selected));
            assertEquals(3, selected.getProgress());
            assertEquals(1, game.getTurnNumber());
        }
        game.roll();
        assertFalse(game.isMovePending());
        assertEquals(2, game.getTurnNumber());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void sharedStartBlocksAcrossDifferentProgressValuesAndDice(Difficulty difficulty) {
        Game game = game(difficulty, () -> 3, switch (difficulty) {
            case EASY -> null;
            case MEDIUM -> () -> 3;
            case HARD -> () -> 6;
        });
        Piece red = piece(game, 0, 0);
        Piece blue = piece(game, 1, 0);
        blue.placeAtProgress(0);
        GridPoint blocked = BoardGeometry.cellFor(blue);
        int progress = 0;
        while (!game.getBoardGeometry().routeCell(PlayerColor.RED, progress).equals(blocked)) {
            progress++;
        }
        stack(game, 1, 2, 0);
        red.placeAtProgress(progress - 2);
        game.roll();
        assertEquals(List.of(red), game.getLegalPieces());
        assertEquals(ActionResult.OK, game.move(red));
        assertEquals(progress - 1, red.getProgress());
    }

    @ParameterizedTest
    @EnumSource(value = Difficulty.class, names = {"MEDIUM", "HARD"})
    void calculatedFullDistanceOutranksAPartialEvenWhenRawDistanceWouldFit(Difficulty difficulty) {
        int multiplier = difficulty == Difficulty.MEDIUM ? 3 : 6;
        Game game = game(difficulty, () -> 2, () -> multiplier);
        BoardGeometry board = game.getBoardGeometry();
        GridPoint blueStart = board.routeCell(PlayerColor.BLUE, 0);
        int blocked = 0;
        while (!board.routeCell(PlayerColor.RED, blocked).equals(blueStart)) {
            blocked++;
        }
        stack(game, 1, 2, 0);
        Piece partial = piece(game, 0, 0);
        Piece full = piece(game, 0, 1);
        partial.placeAtProgress(blocked - 3);
        full.placeAtProgress(0);

        game.roll();
        assertEquals(List.of(full), game.getLegalPieces());
        assertEquals(ActionResult.ILLEGAL_MOVE, game.move(partial));
        assertEquals(ActionResult.OK, game.move(full));
        assertEquals(2 * (multiplier - 1), full.getProgress());
    }

    @ParameterizedTest
    @EnumSource(Difficulty.class)
    void signedTraversalChecksBothSidesOfRouteTransitions(Difficulty difficulty) {
        Game game = game(difficulty, () -> 1, difficulty == Difficulty.EASY ? null : () -> 2);
        Piece red = piece(game, 0, 0);
        BoardGeometry board = game.getBoardGeometry();
        for (int arrow = 1; arrow < board.getHomeEntryProgress(PlayerColor.RED); arrow++) {
            if (board.getArrow(board.getTrackIndex(PlayerColor.RED, arrow)) == null
                    || board.getArrow(board.getTrackIndex(PlayerColor.RED, arrow)).color() != PlayerColor.RED) {
                continue;
            }
            GridPoint entry = board.routeCell(PlayerColor.RED, arrow + 1);
            GridPoint exit = board.routeCell(PlayerColor.RED, arrow);
            red.placeAtProgress(arrow - 1);
            assertEquals(new MovementRules.Move(arrow, false),
                    MovementRules.evaluate(red, 3, 3, Set.of(entry)));
            red.placeAtProgress(arrow + 2);
            assertEquals(new MovementRules.Move(arrow + 1, false),
                    MovementRules.evaluate(red, 3, -3, Set.of(exit)));
            assertEquals(new MovementRules.Move(arrow, true),
                    MovementRules.evaluate(red, 2, -2, Set.of()));
            assertEquals(arrow + 2, red.getProgress());
        }
    }

    @Test
    void everySpecialMarkerCanBlockAnEnteredSquare() {
        BoardGeometry board = BoardGeometry.forDifficulty(Difficulty.HARD, new Random(5));
        Piece red = new Player("Red", PlayerColor.RED, board).getPieces().get(0);
        for (BoardGeometry.SpecialSquare type : BoardGeometry.SpecialSquare.values()) {
            int blocked = 2;
            while (blocked < board.getHomeEntryProgress(PlayerColor.RED)
                    && board.getSpecialSquare(board.getTrackIndex(PlayerColor.RED, blocked)) != type) {
                blocked++;
            }
            assertTrue(blocked < board.getHomeEntryProgress(PlayerColor.RED), type.name());
            red.placeAtProgress(blocked - 2);
            assertEquals(new MovementRules.Move(blocked - 1, false),
                    MovementRules.evaluate(red, 2, 2, Set.of(board.routeCell(PlayerColor.RED, blocked))));
        }
    }

    @Test
    void backwardLandingAndPassingStopBeforeFirstBlock() {
        Piece red = piece(easy(1), 0, 0);
        red.placeAtProgress(10);
        BoardGeometry board = red.getOwner().getBoardGeometry();
        Set<GridPoint> blocks = Set.of(board.routeCell(PlayerColor.RED, 6),
                board.routeCell(PlayerColor.RED, 8));
        assertEquals(new MovementRules.Move(9, false), MovementRules.evaluate(red, 2, -2, blocks));
        assertEquals(new MovementRules.Move(9, false), MovementRules.evaluate(red, 5, -5, blocks));
        assertNull(MovementRules.evaluate(red, 2, -2, Set.of(board.routeCell(PlayerColor.RED, 9))));
        red.placeAtProgress(red.maxProgress() - 2);
        GridPoint priorToFinish = board.routeCell(PlayerColor.RED, red.maxProgress() - 1);
        assertNull(MovementRules.evaluate(red, 3, 3, Set.of(priorToFinish)));
    }

    static Game easy(int... rolls) {
        return game(Difficulty.EASY, Dice.scripted(rolls), null);
    }

    private static void blockRedStart(Game game) {
        BoardGeometry board = game.getBoardGeometry();
        GridPoint redStart = board.routeCell(PlayerColor.RED, 0);
        int blueProgress = IntStream.range(0, board.getHomeEntryProgress(PlayerColor.BLUE))
                .filter(progress -> board.routeCell(PlayerColor.BLUE, progress).equals(redStart))
                .findFirst().orElseThrow();
        stack(game, 1, 2, blueProgress);
    }

    private static Game game(Difficulty difficulty, GameDie regular, GameDie multiplier) {
        return Game.start(new GameConfig(List.of(new GameConfig.Slot("Red", PlayerColor.RED),
                new GameConfig.Slot("Blue", PlayerColor.BLUE)), difficulty), regular, multiplier, new Random(1));
    }

    static Piece piece(Game game, int player, int index) {
        return game.getPlayers().get(player).getPieces().get(index);
    }

    static void stack(Game game, int player, int count, int progress) {
        for (int index = 0; index < count; index++) piece(game, player, index).placeAtProgress(progress);
    }
}
