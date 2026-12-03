package Model;

/**
 * Result of asking the current player to move a piece.
 */
public enum ActionResult {
    OK("Move completed."),
    GAME_OVER("The game has ended."),
    NOT_YOUR_PIECE("You can only move your own pieces."),
    ILLEGAL_MOVE("That piece cannot make this move."),
    ANSWER_QUESTION("Answer the question before continuing."),
    INVALID_ANSWER("No question is waiting for that answer."),
    CHOOSE_OPPONENT_PIECE("Choose one of the highlighted opponent pieces."),
    NO_PENDING_MOVE("Roll the dice before choosing a piece.");

    private final String message;

    ActionResult(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
