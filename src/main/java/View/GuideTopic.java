package View;

/** One illustrated lesson per topic. Each line pairs a short heading with its rule. */
enum GuideTopic {
    OBJECTIVE("Game Objective", "Bring all four pieces home.",
            "Castle → # start → track → final home",
            "Leave the castle|Each of your four pieces starts in your castle. Roll a Regular 6 to release one onto your colour’s # square.",
            "Follow your colour|Travel clockwise around the board. Follow your colour’s arrows until you reach your home lane.",
            "Finish the journey|The last coloured square in your lane is final home. Get all four pieces there before anyone else to win."),

    SETUP("Starting a Game", "Pick colours and avatars.",
            "Each player gets a unique rabbit and colour.",
            "New Game|From Home, select New Game. Choose 2–4 players in total, including yourself.",
            "Play with Friends|Enter a unique name for each player. Pick a different colour and rabbit avatar for each. Choosing a taken colour or avatar swaps it.",
            "Play with AI|Set your own name, colour and avatar. The game assigns each computer opponent a unique name, available colour and rabbit automatically.",
            "Choose the board|Choose Easy, Medium, or Hard, then select Start Game."),

    DICE("Dice Rules", "Learn when to roll again.",
            "No extra roll if you finish or every unfinished piece would overshoot.",
            "Basic Dice Rules|The Regular Dice rolls 1–6. If all your pieces are in the castle and you roll 1–5, the turn passes.",
            "Choose on a 6|Release one piece and stop on your # start square, or move a piece already on the board if legal.",
            "Roll again|A Regular 6 grants an extra roll, even if a block or zero shared-track steps leaves you without a move.",
            "When the turn passes|You finish all four pieces, all your unfinished pieces would overshoot final home, or you roll a third consecutive 6. The third 6 is canceled."),

    MOVE("Moving Pieces", "Follow arrows and land exactly.",
            "# marks your start. Your last coloured square is final home.",
            "Pick a highlighted piece|Roll and choose any highlighted legal piece. Move clockwise. If you have no legal move on a Regular 1–5, the turn passes.",
            "Read the board|A # on a coloured track square marks that colour’s start. Follow only arrows matching your piece. On Medium and Hard they lead to inner tracks before the home lane.",
            "Enter final home|Your move must match the steps still needed to finish. If it would go past the last coloured square, choose another legal piece."),

    BLOCK("Captures and Blocks", "Capture singles. Stop at pairs.",
            "Opponents cannot land on a Double Block or pass it in either direction.",
            "Captures and Protection|Landing on an unprotected track square with exactly one opponent piece sends it back to its castle.",
            "Safe squares|Stars protect pieces from capture on all boards, as do # start squares. Surprise squares also protect pieces on Medium and Hard.",
            "Double Blocks|A Double Block forms when at least two pieces of one player share any square. Opponents cannot land there or pass through in either direction. Moving one piece out of a pair breaks the block.",
            "Partial moves|If none of your pieces can make a full move, an eligible piece may stop immediately before the block. It must move at least one step."),

    QUESTION("Question Squares", "Answer to move forward or back.",
            "Land on ? to draw a random question. This square offers no protection.",
            "Special Squares|Question squares (?) draw a random question on landing. Find them on Medium and Hard. Passing over one does nothing. These squares offer no capture protection.",
            "Read the colour|Green is Easy (1 step), yellow is Medium (2 steps) and red is Hard (3 steps).",
            "Choose an answer|A correct answer moves your piece forward. A wrong answer moves it backward. For example, miss a yellow question and move back two steps.",
            "Chain reactions|Follow normal route limits and Double Blocks. Landing on another ? or ! triggers that square too. The moved piece’s owner resolves its effect."),

    SURPRISE("Surprise Squares", "Discover six possible effects.",
            "Land on ! for one random effect. You’re safe from capture here.",
            "Land on !|Surprise squares trigger a random effect on Medium and Hard. They protect you from capture.",
            "Change position|Go directly to final home, return to your castle, or move back three steps.",
            "Change turns|Skip your next turn, or get a Regular and UltraBoost roll regardless of your current streak of sixes.",
            "Send a rival back|Choose a highlighted opponent piece if available. It retreats by half a Regular roll, rounded up.",
            "Chained effects|Steps forward or backward respect route limits and Double Blocks. Land on another question or surprise and it triggers too. If an opponent’s piece lands there, its owner resolves the effect."),

    LEVEL("Difficulty Levels", "Calculate your steps.",
            "4 × (3 − 1) = 8   •   Regular × (multiplier − 1) on shared tracks, even into home.",
            "Choose your dice|Easy uses Regular Dice (1–6). Medium adds Boost Dice (1–3). Hard pairs Regular Dice with UltraBoost Dice (1–6).",
            "Medium and Hard|Shared-track movement = Regular Dice × (Multiplier Die − 1)",
            "Where did you start?|A piece starting on the shared track uses that distance for the whole move, even when entering home. A piece already on its home track moves by the Regular Dice alone.",
            "Multiplier of 1|The shared track gets zero steps, but home-track pieces can still move. Only the Regular Dice determines castle exit. A Regular 6 can still release a piece."),

    AI("Playing with AI", "Face 1–3 offline opponents.",
            "Choose 4 players to face these three AI rivals.",
            "Set up a match|Select New Game, then Play with AI. Choose 2–4 total players for 1–3 computer opponents. Pick your name, colour and avatar. Each rival gets all three automatically.",
            "Watch their turns|Wait while the AI rolls, chooses a legal move, answers questions and handles surprises. It follows the same rules and difficulty as you.",
            "Play offline|No internet connection is needed. The AI weighs captures, safety and progress toward home. It can make mistakes and sometimes answers incorrectly."),

    WIN("Winning", "Finish first and see the rankings.",
            "Bring all four pieces home to secure your place.",
            "Winning and Final Rankings|A player finishes when all four of their pieces reach final home. The first player to finish wins.",
            "Keep playing|Other players finish in order. For example, in a three-player game, the second finisher takes second place.",
            "Last place|The game ends when only one player is still unfinished. At that point, that player ranks last.");

    final String title;
    final String summary;
    final String example;
    final String html;

    GuideTopic(String title, String summary, String example, String... rules) {
        this.title = title;
        this.summary = summary;
        this.example = example;
        StringBuilder body = new StringBuilder("<html><body style='font-family: SansSerif; font-size: 16pt; color: #fff5df'>");
        for (String rule : rules) {
            int split = rule.indexOf('|');
            body.append("<div style='margin-top: 14px; font-size: 17pt; color: #ffda91'><b>")
                    .append(rule, 0, split).append("</b></div><div>")
                    .append(rule.substring(split + 1)).append("</div>");
        }
        html = body.append("</body></html>").toString();
    }
}
