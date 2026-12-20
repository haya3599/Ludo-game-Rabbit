package Model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static Model.Game.PendingExtraRoll.*;
import static org.junit.jupiter.api.Assertions.*;

/** Iteration 3, UT-AD-01 through UT-AD-10. Author: Alaa Dabor. */
class GameAlaaTest {
    private static final List<GameConfig.Slot> PLAYERS = List.of(
            new GameConfig.Slot("Red", PlayerColor.RED),
            new GameConfig.Slot("Blue", PlayerColor.BLUE));

    private static Game start(int... rolls) {
        return Game.start(new GameConfig(PLAYERS), Dice.scripted(rolls));
    }

    private static Game landOnBonus(int regular) {
        GameConfig config = new GameConfig(PLAYERS, Difficulty.MEDIUM);
        Random bonusDraw = new Random(0) {
            @Override
            public int nextInt(int bound) {
                return 9; // Surprise effect granting an UltraBoost roll.
            }
        };
        Game game = new Game(MatchSetup.createPlayers(config, new Random(1)),
                Dice.scripted(regular), Dice.scripted(2), Dice.scripted(6), bonusDraw);
        Player player = game.getCurrentPlayer();
        PlayerColor color = player.getColor();
        BoardGeometry board = game.getBoardGeometry();
        int target = IntStream.range(8, board.getHomeEntryProgress(color))
                .filter(p -> board.getSpecialSquare(board.getTrackIndex(color, p))
                        == BoardGeometry.SpecialSquare.SURPRISE)
                .findFirst().orElseThrow();
        Piece piece = player.getPieces().get(0);
        piece.placeAtProgress(target - regular);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(piece));
        assertEquals(target, piece.getProgress());
        assertSame(player, game.getCurrentPlayer());
        return game;
    }

    @Test // UT-AD-01
    void detectsSurpriseBonusAfterNonSix() {
        Game game = landOnBonus(1);
        assertEquals(1, game.getLastRoll());
        assertEquals(SURPRISE, game.getPendingExtraRoll());
        assertTrue(game.isExtraRollReady());
    }

    @Test // UT-AD-02
    void detectsRegularSixAfterSecondCastleExit() {
        Game game = start(6, 6);
        Player player = game.getCurrentPlayer();
        for (int i = 0; i < 2; i++) {
            assertTrue(game.roll().isMovePending());
            assertEquals(ActionResult.OK, game.move(player.getPieces().get(i)));
        }
        assertEquals(SIX, game.getPendingExtraRoll());
        assertTrue(game.isExtraRollReady());
    }

    @Test // UT-AD-03
    void newGameHasNoExtraRoll() {
        Game game = start(1);
        assertEquals(NONE, game.getPendingExtraRoll());
        assertFalse(game.isExtraRollReady());
    }

    @Test // UT-AD-04
    void surpriseTakesPriorityOnRegularSix() {
        Game game = landOnBonus(6);
        assertEquals(6, game.getLastRoll());
        assertEquals(SURPRISE, game.getPendingExtraRoll());
        assertTrue(game.isExtraRollReady());
    }

    @Test // UT-AD-05
    void winningSixPreventsExtraRoll() {
        Game game = start(6, 1);
        List<Piece> pieces = game.getCurrentPlayer().getPieces();
        for (Piece piece : pieces) piece.placeAtProgress(Piece.MAX_PROGRESS);
        Piece last = pieces.get(0);
        last.placeAtProgress(Piece.MAX_PROGRESS - 6);
        assertTrue(game.roll().isMovePending());
        assertEquals(ActionResult.OK, game.move(last));
        assertTrue(game.isOver());
        assertEquals(NONE, game.getPendingExtraRoll());
        assertFalse(game.isExtraRollReady());
        assertFalse(game.roll().isAccepted());
    }

    @Test // UT-AD-06
    void pendingMovementBlocksExtraRollOnSix() {
        Game game = start(6, 1);
        assertTrue(game.roll().isMovePending());
        assertEquals(NONE, game.getPendingExtraRoll());
        assertFalse(game.isExtraRollReady());
        assertFalse(game.roll().isAccepted());
        assertTrue(game.isMovePending());
    }

    @Test // UT-AD-07
    void newObserverReceivesTheSameGameOnNotification() {
        Game game = start(1);
        List<Game> updates = new ArrayList<>();
        game.addObserver(updates::add);
        assertTrue(updates.isEmpty());
        game.notifyObservers();
        assertEquals(1, updates.size());
        assertSame(game, updates.get(0));
    }

    @Test // UT-AD-08
    void duplicateRegistrationDeliversOnlyOnce() {
        Game game = start(1);
        List<Game> updates = new ArrayList<>();
        GameObserver observer = updates::add;
        game.addObserver(observer);
        game.addObserver(observer);
        game.notifyObservers();
        assertEquals(List.of(game), updates);
    }

    @Test // UT-AD-09
    void nullRegistrationPreservesExistingObservers() {
        Game game = start(1);
        List<String> updates = new ArrayList<>();
        game.addObserver(updated -> updates.add("first"));
        game.addObserver(updated -> updates.add("second"));
        game.notifyObservers();
        assertEquals(List.of("first", "second"), updates);
        updates.clear();
        assertDoesNotThrow(() -> game.addObserver(null));
        game.notifyObservers();
        assertEquals(List.of("first", "second"), updates);
    }

    @Test // UT-AD-10
    void removalStopsOnlyTheRemovedObserversUpdates() {
        Game game = start(1);
        List<String> updates = new ArrayList<>();
        GameObserver removed = updated -> updates.add("removed");
        game.addObserver(removed);
        game.addObserver(updated -> updates.add("retained"));
        game.notifyObservers();
        assertEquals(List.of("removed", "retained"), updates);
        updates.clear();
        game.removeObserver(removed);
        game.notifyObservers();
        assertEquals(List.of("retained"), updates);
    }
}
