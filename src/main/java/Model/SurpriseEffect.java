package Model;

enum SurpriseEffect {
    FINAL_HOME, MOVE_OPPONENT_BACK, RETURN_TO_CASTLE, MOVE_BACK_THREE, SKIP_NEXT_TURN, EXTRA_ULTRABOOST;

    /** Each draw is equally likely from 0 through 9. */
    static SurpriseEffect fromDraw(int draw) {
        return switch (draw) {
            case 0 -> FINAL_HOME;
            case 1 -> MOVE_OPPONENT_BACK;
            case 2 -> RETURN_TO_CASTLE;
            case 3, 4, 5 -> MOVE_BACK_THREE;
            case 6, 7, 8 -> SKIP_NEXT_TURN;
            case 9 -> EXTRA_ULTRABOOST;
            default -> throw new IllegalArgumentException("Surprise draw out of range.");
        };
    }
}
