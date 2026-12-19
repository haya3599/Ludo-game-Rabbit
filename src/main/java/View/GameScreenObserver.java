package View;

import Model.Game;
import Model.Game.PendingExtraRoll;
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
        refresh(true);
    }

    public void refresh(boolean allowRoll) {
        if (pendingGame == null) {
            return;
        }

        Game game = pendingGame;
        int currentTurn = game.getTurnNumber();

        screen.setTurnNumber(currentTurn);
        screen.setCurrentPlayer(game.getCurrentPlayer());

        boolean bonusReady = game.getPendingExtraRoll() == PendingExtraRoll.SURPRISE;
        boolean newTurn = currentTurn != displayedTurnNumber;
        String multiplier = newTurn ? game.getBoardGeometry().getDifficulty().getMultiplierDieName()
                : game.getLastMultiplierDieName();
        screen.setDiceRoll(bonusReady || newTurn ? null : game.getLastDiceRoll(),
                bonusReady ? "UltraBoost" : multiplier);

        displayedTurnNumber = currentTurn;

        screen.setRollEnabled(allowRoll && !game.isOver() && !game.isMovePending());
        screen.setHighlights(game.getLegalPieces());
        screen.setLegalPaths(game.getLegalPaths());
        screen.refreshBoard();

        pendingGame = null;
    }
}
