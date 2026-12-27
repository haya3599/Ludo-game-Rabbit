package View;

import Model.TutorialSession;
import Model.TutorialSession.Lesson;

/** Short cues for the current input. No game state changes originate here. */
record TutorialGuide(String title, String detail, String prompt) {
    static TutorialGuide forSession(TutorialSession session) {
        Lesson lesson = session.lesson();
        return switch (session.phase()) {
            case ROLL -> introduction(session);
            case ROLLING -> new TutorialGuide("Rolling…", introduction(session).detail(), "Watch the dice");
            case SELECT -> selection(lesson);
            case MOVING -> new TutorialGuide("On the move", selection(lesson).detail(), "Follow the piece");
            case RESOLVING -> result(session);
            case FEEDBACK -> result(session);
            default -> throw new IllegalStateException("No guide needed for " + session.phase());
        };
    }

    private static TutorialGuide introduction(TutorialSession session) {
        return switch (session.lesson()) {
            case RELEASE -> roll("Leave the castle",
                    "Play as Red. Race all four pieces to the end of your home lane. Easy uses one Regular die.");
            case CAPTURE -> roll("Take another turn",
                    "Your 6 earned an extra roll. Try to catch the blue piece ahead. A third consecutive 6 would cancel that roll.");
            case PASS -> roll("Over to Blue",
                    "Turns pass between players. Try Finn’s turn now. All four blue pieces are back in the castle.");
            case STAR -> roll("Find a safe square",
                    "Back to Red! Aim for the star. Stars and # starts protect pieces from capture.");
            case BUILD -> roll("Build a Double Block",
                    "A few turns later, two blue pieces are out. Play as Blue and bring them together.");
            case BLOCK -> roll("A blocked route",
                    "Now roll for Red. You can’t land on or pass the blue pair. Moving one of them away would break the block.");
            case QUESTION -> roll("Try Medium",
                    "New board! Follow your arrows to the inner track. Boost (1–3) changes your distance. Aim for the green question mark.");
            case SURPRISE -> roll("Try a surprise",
                    (session.answeredCorrectly() ? "Correct! One step forward. " : "It’s a 6. One step back. ")
                    + "The 6 you rolled earned another try. Land on ! for a random reward or penalty.");
            case BONUS -> roll("A bonus roll!",
                    "This surprise gives you Regular and UltraBoost dice. Surprise squares also protect you from capture.");
            case LANE -> roll("The home stretch",
                    "Fast-forward to Hard. Three red pieces are home. UltraBoost (1–6) replaces Boost. Follow the red arrow in.");
            case WIN -> roll("An exact finish",
                    "Your 6 earned another roll. Inside the home lane, only the Regular die counts. You need exactly 2.");
        };
    }

    private static TutorialGuide selection(Lesson lesson) {
        return switch (lesson) {
            case RELEASE -> move("You rolled a 6!",
                    "A Regular 6 lets you release a piece. It stops on your red # start, safe from capture.");
            case CAPTURE -> move("Capture Blue",
                    "Move 4 spaces. Landing on a lone opponent on an unprotected square sends it back to its castle.");
            case STAR -> move("Head for the star",
                    "Move 4 spaces to safety. Opponents can share this square without capturing you.");
            case BUILD -> move("Pair up",
                    "Move the highlighted blue piece 4 spaces. Two pieces of the same player on one square form a Double Block.");
            case BLOCK -> move("Stop just short",
                    "You rolled 5. When no piece can make a full move, you can stop just before a block. Here that’s 2 steps.");
            case QUESTION -> move("Land on the ?",
                    "Multiply Regular by Boost minus one. Here, 6 × (2 − 1) gives 6 steps. Question squares offer no protection.");
            case SURPRISE -> move("Land on the !",
                    "A surprise might send you home, back to your castle or back 3 steps. You could also lose a turn, push an opponent back or get a bonus roll.");
            case BONUS -> move("Use UltraBoost",
                    "Same formula, bigger range. Move 2 × (4 − 1) = 6 spaces. A multiplier of 1 gives zero shared steps.");
            case LANE -> move("Follow your arrow",
                    "You start on the shared track, so all 6 steps count, even as you enter your red home lane.");
            case WIN -> move("Bring it home!",
                    "The Regular 2 is a perfect fit. Move your fourth piece to final home to win.");
            case PASS -> throw new IllegalStateException("Blue has no legal move");
        };
    }

    private static TutorialGuide result(TutorialSession session) {
        return switch (session.lesson()) {
            case RELEASE -> success("You’re on the board!", "Your first piece is safe on the red # start.");
            case CAPTURE -> success("Nice capture!", "Blue is back in the castle. The turn passes to Finn.");
            case PASS -> success("No legal move", "Blue rolled a 3 and needs a 6 to leave. Red goes next.");
            case STAR -> success("Safe on a star!", "You’re protected here. Now let’s try a Double Block.");
            case BUILD -> success("Double Block formed!", "The blue pair now blocks Red’s path.");
            case BLOCK -> success("Good stop!", "Red moved 2 spaces and stopped just before Blue.");
            case QUESTION -> session.answeredCorrectly()
                    ? success("Correct!", "A Regular 6 releases a piece. Move forward 1 step.")
                    : new TutorialGuide("It’s a Regular 6", "This green question costs you 1 step back. Keep going!", "Practice makes perfect");
            case SURPRISE -> success("A lucky surprise!", "You earned a bonus roll with UltraBoost.");
            case BONUS -> success("Six steps forward!", "Next, try UltraBoost on the Hard board.");
            case LANE -> success("Almost there!", "Two more steps will bring the last piece home.");
            case WIN -> success("All four home!", "Red finishes first. The game ends with one player left, so Blue ranks last.");
        };
    }

    private static TutorialGuide roll(String title, String text) {
        return new TutorialGuide(title, text, "Click Roll Dice");
    }

    private static TutorialGuide move(String title, String text) {
        return new TutorialGuide(title, text, "Select the glowing piece");
    }

    private static TutorialGuide success(String title, String text) {
        return new TutorialGuide(title, text, "Well played");
    }
}
