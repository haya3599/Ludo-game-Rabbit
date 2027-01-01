package Model;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Turns a valid configuration into players, each with four castle pieces.
 */
public final class MatchSetup {

    private MatchSetup() {
    }

    public static List<Player> createPlayers(GameConfig config) {
        return createPlayers(config, new Random());
    }

    static List<Player> createPlayers(GameConfig config, Random boardRandom) {
        ValidationResult result = GameConfigValidator.validate(config);
        if (!result.isValid()) {
            throw new IllegalArgumentException(result.getMessage());
        }
        BoardGeometry geometry = BoardGeometry.forDifficulty(config.getDifficultyLevel(), boardRandom);
        List<Player> players = new ArrayList<>();
        for (GameConfig.Slot slot : config.getSlots()) {
            players.add(new Player(slot.getName().trim(), slot.getColor(), geometry, slot.getAvatar(),
                    config.hasAiOpponents() && !players.isEmpty()));
        }
        return List.copyOf(players);
    }
}
