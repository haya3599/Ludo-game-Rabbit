package Model;

final class RegularMovementStrategy implements MovementStrategy {

    @Override
    public int movementSteps(int regularValue, int multiplierValue) {
        return regularValue;
    }
}
