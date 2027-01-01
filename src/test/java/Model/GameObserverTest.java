
package Model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GameObserverTest {

    private Game createGame(int... rolls) {
        GameConfig config = new GameConfig(List.of(
                new GameConfig.Slot("Noa", PlayerColor.RED),
                new GameConfig.Slot("Sam", PlayerColor.BLUE)
        ));

        return Game.start(config, Dice.scripted(rolls));
    }

    @Test
    void testObserverNotified() {
        Game game = createGame(6);
        List<Integer> notifications = new ArrayList<>();

        game.addObserver(updatedGame ->
                notifications.add(updatedGame.getLastRoll()));

        assertTrue(game.roll().isAccepted());
        assertEquals(List.of(6), notifications);

        Piece piece = game.getCurrentPlayer().getPieces().get(0);

        assertEquals(ActionResult.OK, game.move(piece));
        assertEquals(2, notifications.size());
    }

    @Test
    void testMultipleObservers() {
        Game game = createGame(4);

        List<Integer> first = new ArrayList<>();
        List<Integer> second = new ArrayList<>();

        game.addObserver(updatedGame ->
                first.add(updatedGame.getTurnNumber()));

        game.addObserver(updatedGame ->
                second.add(updatedGame.getTurnNumber()));

        game.roll();

        assertEquals(List.of(2), first);
        assertEquals(List.of(2), second);
    }

    @Test
    void testRemoveObserver() {
        Game game = createGame(4, 3);
        List<Integer> notifications = new ArrayList<>();

        GameObserver observer = updatedGame ->
                notifications.add(updatedGame.getLastRoll());

        game.addObserver(observer);
        game.roll();

        game.removeObserver(observer);
        game.roll();

        assertEquals(List.of(4), notifications);
    }

    @Test
    void testNoNotificationOnInvalidAction() {
        Game game = createGame(6, 1);
        List<Integer> notifications = new ArrayList<>();

        game.addObserver(updatedGame ->
                notifications.add(updatedGame.getLastRoll()));

        game.roll();
        assertEquals(1, notifications.size());

        assertFalse(game.roll().isAccepted());
        assertEquals(1, notifications.size());

        Piece opponentPiece = game.getPlayers()
                .get(1).getPieces().get(0);

        assertEquals(ActionResult.NOT_YOUR_PIECE,
                game.move(opponentPiece));

        assertEquals(1, notifications.size());
    }
}
