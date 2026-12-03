package Model;

/** The raw die faces from one roll. A multiplier value of zero means no multiplier die was rolled. */
public record DiceRoll(int regularValue, int multiplierValue) {

    private static final MovementStrategy REGULAR_MOVEMENT = new RegularMovementStrategy();
    private static final MovementStrategy MULTIPLIER_MOVEMENT = new MultiplierMovementStrategy();

    public DiceRoll {
        if (regularValue < 1 || regularValue > 6 || multiplierValue < 0 || multiplierValue > 6) {
            throw new IllegalArgumentException("Die value outside its supported range.");
        }
    }

    public boolean hasMultiplier() {
        return multiplierValue != 0;
    }

    /** Distance for a piece starting on the shared track. */
    public int movementSteps() {
        MovementStrategy strategy = hasMultiplier() ? MULTIPLIER_MOVEMENT : REGULAR_MOVEMENT;
        return strategy.movementSteps(regularValue, multiplierValue);
    }
}
