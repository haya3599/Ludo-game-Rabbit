package Model;

/** Resolved details for the royal announcement associated with a gameplay cue. */
public record RoyalOutcome(Kind kind, int steps) {
    public enum Kind {
        CORRECT, INCORRECT, FINAL_HOME, CHOOSE_OPPONENT, NO_OPPONENT,
        RETURN_TO_CASTLE, RETREAT, OPPONENT_RETREAT, SKIP_TURN, EXTRA_ROLL
    }
}
