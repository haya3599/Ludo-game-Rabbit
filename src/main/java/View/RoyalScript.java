package View;

import Model.RoyalOutcome;

import java.util.Locale;

/** The subtitle and the matching recording share one resolved outcome. */
record RoyalScript(String subtitle, String recording) {
    static RoyalScript forOutcome(RoyalOutcome outcome) {
        int count = Math.abs(outcome.steps());
        String steps = count + (count == 1 ? " step." : " steps.");
        String blocked = "Your piece stays put. There's no legal movement.";
        String subtitle = switch (outcome.kind()) {
            case CORRECT -> "Wonderful! You got it right! "
                    + (count == 0 ? blocked : count == 2 ? "Your royal piece moves forward two steps!"
                    : "Your royal piece moves forward " + steps);
            case INCORRECT -> "Oops! That's not quite right. "
                    + (count == 0 ? blocked : "Your piece moves back " + steps) + " Keep trying!";
            case FINAL_HOME -> "What a lucky surprise! Your piece goes straight to final home.";
            case CHOOSE_OPPONENT -> "Ooh, a royal surprise! Pick a highlighted opponent piece, and we'll roll to see how far it can move back.";
            case NO_OPPONENT -> "Ooh, a royal surprise! There is no eligible opponent piece to move back.";
            case RETURN_TO_CASTLE -> "Oh, what a twist! Your piece returns to its castle.";
            case RETREAT -> "Oh, what a twist! " + (count == 0 ? blocked : "Your piece moves back " + steps);
            case OPPONENT_RETREAT -> "The royal roll is in! " + (count == 0
                    ? "The opponent's piece cannot move back. There's no legal movement."
                    : "The opponent's piece moves back " + steps);
            case SKIP_TURN -> "Oh, what a twist! You skip your next turn.";
            case EXTRA_ROLL -> "A royal bonus! You get an extra roll with the Regular and UltraBoost dice.";
        };
        return new RoyalScript(subtitle, "/audio/royal/" + outcome.kind().name().toLowerCase(Locale.ROOT)
                + "-" + count + ".wav");
    }
}
