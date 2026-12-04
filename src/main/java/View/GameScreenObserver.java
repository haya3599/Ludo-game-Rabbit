package View;

import Model.Game;
import Model.GameObserver;

public final class GameScreenObserver implements GameObserver {

    private final GameScreen screen;
    private Game pendingGame;
    private int displayedTurnNumber = -1;

    public GameScreenObserver(GameScreen screen) {
        this.screen = screen;
    }

    @Override
    public void update(Game game) {
        pendingGame = game;
    }

    public void refresh() {
        if (pendingGame == null) {
            return;
        }

        Game game = pendingGame;
        int currentTurn = game.getTurnNumber();

        screen.setTurnNumber(currentTurn);
        screen.setCurrentPlayer(game.getCurrentPlayer());

        screen.setDiceRoll(
                currentTurn != displayedTurnNumber
                        ? null
                        : game.getLastDiceRoll(),
                game.getLastMultiplierDieName()
        );

        displayedTurnNumber = currentTurn;

        screen.setRollEnabled(!game.isOver() && !game.isMovePending());
        screen.setHighlights(game.getLegalPieces());
        screen.setLegalPaths(game.getLegalPaths());
        screen.refreshBoard();

        pendingGame = null;
    }
}