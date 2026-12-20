package Model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MovementStrategyTest {

    @Test
    void regularMovementUsesTheRegularDieValue() {
        MovementStrategy strategy = new RegularMovementStrategy();

        assertEquals(1, strategy.movementSteps(1, 0));
        assertEquals(6, strategy.movementSteps(6, 0));
    }

    @Test
    void multiplierMovementUsesTheBoostAndUltraBoostFormula() {
        MovementStrategy strategy = new MultiplierMovementStrategy();

        assertEquals(0, strategy.movementSteps(5, 1));
        assertEquals(8, strategy.movementSteps(4, 3));
        assertEquals(30, strategy.movementSteps(6, 6));
    }

    @Test
    void diceRollMatchesTheOriginalFormulaForEveryValidFaceCombination() {
        for (int regularValue = 1; regularValue <= 6; regularValue++) {
            for (int multiplierValue = 0; multiplierValue <= 6; multiplierValue++) {
                DiceRoll roll = new DiceRoll(regularValue, multiplierValue);
                int expected = multiplierValue == 0
                        ? regularValue : regularValue * (multiplierValue - 1);

                assertEquals(expected, roll.movementSteps(), roll::toString);
            }
        }
    }
}
