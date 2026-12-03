
package Controller;

import Model.ActionResult;
import Model.DiceRoll;
import Model.Game;
import Model.Piece;
import Model.Player;
import Model.Question;
import Model.RollOutcome;
import View.GameScreen;

import javax.swing.Timer;
import java.util.List;

/**
 * Connects the Roll Dice button and piece clicks to the game rules.
 */
public final class GameplayController {

    private final Game game;
    private final GameScreen screen;

    private int displayedTurnNumber = -1;
    private Timer transitionTimer;
    private boolean transitioning = false;

    public GameplayController(Game game, GameScreen screen) {
        this.game = game;
        this.screen = screen;

        screen.setOnRoll(this::roll);
        screen.setOnPieceSelected(this::selectPiece);

        show("Roll the dice.");
    }

    private void roll() {
        if (transitioning || game.isOver()) {
            return;
        }

        Player previousPlayer = game.getCurrentPlayer();
        int previousTurn = game.getTurnNumber();

        RollOutcome outcome = game.roll();

        if (!outcome.isAccepted()) {
            screen.setMessage(outcome.getMessage());
            return;
        }


        if (game.getTurnNumber() != previousTurn) {
            delayTransition(
                previousPlayer,
                previousTurn,
                outcome.getDiceRoll(),
                outcome.getMessage()
            );
        } else {
            show(outcome.getMessage());
        }
    }

    private void selectPiece(Piece piece) {
        if (transitioning || game.isOver()) {
            return;
        }

        Player previousPlayer = game.getCurrentPlayer();
        int previousTurn = game.getTurnNumber();

        ActionResult result = game.move(piece);

        if (result != ActionResult.OK) {
            screen.setMessage(result.getMessage());
            return;
        }

        for (Question question = game.getPendingQuestion(); question != null; question = game.getPendingQuestion()) {
            Player respondent = game.getQuestionPlayer();
            String feedback = game.getMoveMessage();
            show(feedback.isEmpty() ? respondent.getName() + ", choose an answer." : feedback);
            game.answerQuestion(screen.askQuestion(question, respondent.getName()));
        }

        String moveMessage = game.getMoveMessage();
        if (game.isMovePending()) {
            show(moveMessage);
            return;
        }

        if (game.isOver()) {
            if (transitionTimer != null) transitionTimer.stop();
            screen.showResults(game.getRankings());
            return;
        }

        String playerName = game.getCurrentPlayer().getName();

        if (game.getTurnNumber() != previousTurn) {
            delayTransition(
                previousPlayer,
                previousTurn,
                game.getLastDiceRoll(),
                moveMessage.isEmpty() ? "Turn passes to " + playerName + "." : moveMessage
            );
        } else if (!moveMessage.isEmpty()) {
            show(moveMessage);
        } else if (previousPlayer == game.getCurrentPlayer()) {
            show(playerName + " rolled a 6 and can roll again.");
        } else {
            show("Continue playing.");
        }
    }

    private void delayTransition(
            Player previousPlayer,
            int previousTurn,
            DiceRoll roll,
            String message) {

        transitioning = true;

        if (transitionTimer != null) {
            transitionTimer.stop();
        }

        // Keep the previous player and dice visible together.
        screen.setTurnNumber(previousTurn);
        screen.setCurrentPlayer(previousPlayer);
        screen.setDiceRoll(roll, game.getLastMultiplierDieName());
        screen.setMessage(message);

        screen.setRollEnabled(false);
        screen.setHighlights(List.of());
        screen.refreshBoard();

        transitionTimer = new Timer(1000, event -> {
            transitionTimer = null;

            displayedTurnNumber = -1;
            show("Roll the dice.");

            transitioning = false;
        });

        transitionTimer.setRepeats(false);
        transitionTimer.start();
    }

    private void show(String message) {
        int currentTurn = game.getTurnNumber();

        boolean turnChanged =
                currentTurn != displayedTurnNumber;

        screen.setTurnNumber(currentTurn);
        screen.setCurrentPlayer(game.getCurrentPlayer());

        screen.setDiceRoll(turnChanged ? null : game.getLastDiceRoll(), game.getLastMultiplierDieName());

        displayedTurnNumber = currentTurn;

        screen.setRollEnabled(!game.isMovePending());
        screen.setHighlights(game.getLegalPieces());
        screen.refreshBoard();
        screen.setMessage(message);
    }
}
