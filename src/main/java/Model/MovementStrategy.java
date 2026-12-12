package Model;

/** Calculates shared-track movement from a dice roll. */
interface MovementStrategy {

    int movementSteps(int regularValue, int multiplierValue);
}
