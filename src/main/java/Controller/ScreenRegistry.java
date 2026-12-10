package Controller;

import Model.GameHistoryCsvStore;

import java.nio.file.Path;

/**
 * Registers the screens that belong to the current build.
 * Feature branches add their own registration calls here.
 */
public final class ScreenRegistry {

    private ScreenRegistry() {
    }

    public static void registerAll(AppController app) {
        GameHistoryCsvStore history = localHistory();
        HomeScreens.register(app, history);
        SetupScreens.register(app);
        BoardScreens.register(app, history);
    }

    static GameHistoryCsvStore localHistory() {
        return new GameHistoryCsvStore(
                Path.of(System.getProperty("user.home"), ".ludo-royal", "game-history.csv"));
    }
}
