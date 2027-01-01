package View;

import static View.GuideIllustration.Art.*;

/** The short visual version of each lesson. GuideTopic holds its expanded rules. */
record GuideCard(GuideIllustration.Art art, String title, String caption) {
    static GuideCard[] forTopic(GuideTopic topic) {
        return switch (topic) {
            case LEVEL -> new GuideCard[]{
                new GuideCard(EASY, "Easy", "Regular (1–6)"),
                new GuideCard(MEDIUM, "Medium", "Regular + Boost (1–3)"),
                new GuideCard(HARD, "Hard", "Regular + UltraBoost (1–6)"),
                new GuideCard(MOVE, "Home Track", "In the home lane, use Regular only."),
                new GuideCard(EXIT, "Castle Exit", "Regular 6 releases a piece onto #."),
                new GuideCard(ZERO, "Multiplier of 1", "No shared steps. Home moves and exits still work.")
            };
            case OBJECTIVE -> new GuideCard[]{
                new GuideCard(FOUR, "Your castle", "Start with four pieces."),
                new GuideCard(EXIT, "Roll a six", "Release one piece onto your #."),
                new GuideCard(PATH, "Circle the board", "Move clockwise along the track."),
                new GuideCard(START, "Follow your colour", "Use matching arrows to turn inward."),
                new GuideCard(MOVE, "Reach final home", "Land exactly on the last square."),
                new GuideCard(WIN, "Win the race", "Get all four home first.")
            };
            case SETUP -> new GuideCard[]{
                new GuideCard(SETUP, "New Game", "Choose 2–4 players, including you."),
                new GuideCard(RIVALS, "Play with Friends", "Give each player a unique name."),
                new GuideCard(AI, "Play with AI", "Rivals get names, colours and avatars automatically."),
                new GuideCard(PICK, "Pick a colour", "Choose a taken colour to swap."),
                new GuideCard(HOME, "Choose a rabbit", "Select an avatar or swap with a player."),
                new GuideCard(LEVEL, "Start Game", "Choose Easy, Medium or Hard first.")
            };
            case DICE -> new GuideCard[]{
                new GuideCard(ROLL, "Regular Dice", "Roll a number from 1 to 6."),
                new GuideCard(PASS, "Roll 1–5", "No legal move? Pass the turn."),
                new GuideCard(EXIT, "Roll a 6", "Release one piece. Stop at your #."),
                new GuideCard(PICK, "Or move instead", "Choose a legal piece already in play."),
                new GuideCard(EXTRA, "Roll again", "A 6 gives another roll, even if blocked."),
                new GuideCard(DICE, "Three in a row", "Cancel the third 6 and pass the turn.")
            };
            case MOVE -> new GuideCard[]{
                new GuideCard(PICK, "Choose a piece", "Pick any highlighted legal piece."),
                new GuideCard(PATH, "Move clockwise", "Count from the next square."),
                new GuideCard(START, "Follow your arrows", "Medium and Hard include inner tracks."),
                new GuideCard(MOVE, "Exact finish", "Two spaces left? Move exactly two."),
                new GuideCard(FINISH, "Too many steps?", "Choose another legal piece."),
                new GuideCard(PASS, "No legal move", "Pass on a Regular 1–5.")
            };
            case BLOCK -> new GuideCard[]{
                new GuideCard(CAPTURE, "Capture a single", "Land on one unprotected rival to send it back."),
                new GuideCard(CASTLE, "Back to the castle", "Roll a Regular 6 to return to play."),
                new GuideCard(SAFE, "Protected squares", "Stars, starts and surprises prevent capture."),
                new GuideCard(PAIR, "Double Block", "Two or more of one colour share a square."),
                new GuideCard(BLOCK, "Stop before the pair", "Only if no full move exists. Move at least one step."),
                new GuideCard(SPLIT, "Break the block", "Move one of the pair away.")
            };
            case QUESTION -> new GuideCard[]{
                new GuideCard(GREEN_Q, "Easy", "Green • one step"),
                new GuideCard(YELLOW_Q, "Medium", "Yellow • two steps"),
                new GuideCard(RED_Q, "Hard", "Red • three steps"),
                new GuideCard(RIGHT, "Correct answer", "Move forward by the colour’s value."),
                new GuideCard(WRONG, "Incorrect answer", "Move backward by the same amount."),
                new GuideCard(CHAIN, "Another landing", "Trigger the next special square too.")
            };
            case SURPRISE -> new GuideCard[]{
                new GuideCard(HOME, "Straight home", "Send this piece to final home."),
                new GuideCard(CASTLE, "Castle return", "Put this piece back in its castle."),
                new GuideCard(BACK, "Retreat", "Move back three steps."),
                new GuideCard(SKIP, "Miss a turn", "Skip your next turn."),
                new GuideCard(SURPRISE, "Move a rival back", "Half a Regular roll, rounded up. 5 becomes 3."),
                new GuideCard(BONUS, "Bonus roll", "Regular + UltraBoost, even after two sixes.")
            };
            case AI -> new GuideCard[]{
                new GuideCard(AI, "Play with AI", "Choose 1–3 offline opponents."),
                new GuideCard(SETUP, "Set your profile", "Pick your name, colour and rabbit."),
                new GuideCard(RIVALS, "Automatic setup", "Each rival gets a unique name, colour and avatar."),
                new GuideCard(WAIT, "Wait for your turn", "AI rivals roll and move automatically."),
                new GuideCard(BLOCK, "Same rules", "AI weighs safety, captures and progress."),
                new GuideCard(THINK, "Special squares", "AI handles surprises and can answer incorrectly.")
            };
            case WIN -> new GuideCard[]{
                new GuideCard(MOVE, "Exact landing", "Reach the last square of your lane."),
                new GuideCard(FOUR, "All four", "Finish when all four pieces are home."),
                new GuideCard(FIRST, "First place", "The first finisher wins."),
                new GuideCard(RIVALS, "Keep playing", "Other players race for the next places."),
                new GuideCard(WIN, "Rankings", "Finish order decides each place."),
                new GuideCard(LAST, "Last place", "The last unfinished player ranks last.")
            };
        };
    }
}
