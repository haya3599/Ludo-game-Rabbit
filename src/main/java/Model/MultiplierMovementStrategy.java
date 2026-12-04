package Model;

final class MultiplierMovementStrategy implements MovementStrategy {

    @Override
    public int movementSteps(int regularValue, int multiplierValue) {
        return regularValue * (multiplierValue - 1);
    }
}
