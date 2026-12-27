package Controller;

import Model.GameHistoryCsvStore;
import Model.GameHistoryEntry;
import View.GameHistoryScreen;
import View.HomeScreen;
import View.HowToPlayScreen;
import View.RoyalLeaveDialog;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.Window;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Connects the home screen to navigation.
 */
public final class HomeScreens {

    private HomeScreens() {
    }

    public static void register(AppController app, GameHistoryCsvStore history) {
        register(app::register, app::show, () -> SetupScreens.register(app), history, app.tutorial()::start);
    }

    static void register(BiConsumer<ScreenId, JComponent> register, Consumer<ScreenId> show,
                         Runnable registerSetup) {
        register(register, show, registerSetup, ScreenRegistry.localHistory());
    }

    static void register(BiConsumer<ScreenId, JComponent> register, Consumer<ScreenId> show,
                         Runnable registerSetup, GameHistoryCsvStore history) {
        register(register, show, registerSetup, history, null);
    }

    static void register(BiConsumer<ScreenId, JComponent> register, Consumer<ScreenId> show,
                         Runnable registerSetup, GameHistoryCsvStore history, Runnable startTutorial) {
        HomeScreen home = new HomeScreen();
        home.setOnNewGame(() -> {
            registerSetup.run();
            show.accept(ScreenId.SETUP);
        });
        home.setOnHowToPlay(() -> show.accept(ScreenId.HOW_TO_PLAY));
        home.setOnGameHistory(() -> openHistory(register, show, history));
        home.setOnQuestionManagement(() -> show.accept(ScreenId.ADMIN));
        home.setOnExit(() -> {
            Window window = SwingUtilities.getWindowAncestor(home);
            if (window != null && RoyalLeaveDialog.confirmExit(home)) {
                window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
            }
        });
        register.accept(ScreenId.HOME, home);
        register.accept(ScreenId.HOW_TO_PLAY, new HowToPlayScreen(() -> show.accept(ScreenId.HOME), startTutorial));
    }

    private static void openHistory(BiConsumer<ScreenId, JComponent> register, Consumer<ScreenId> show,
                                    GameHistoryCsvStore history) {
        var pendingSaves = history.pendingSavesAtOpen();
        GameHistoryScreen screen = new GameHistoryScreen(() -> show.accept(ScreenId.HOME));
        register.accept(ScreenId.HISTORY, screen);
        show.accept(ScreenId.HISTORY);
        new SwingWorker<List<GameHistoryEntry>, Void>() {
            @Override
            protected List<GameHistoryEntry> doInBackground() throws IOException {
                pendingSaves.join();
                return history.load().stream()
                        .sorted(Comparator.comparing(GameHistoryEntry::timestamp)
                                .thenComparingLong(GameHistoryEntry::gameId).reversed())
                        .toList();
            }

            @Override
            protected void done() {
                try {
                    screen.showHistory(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    screen.showReadError();
                } catch (ExecutionException exception) {
                    screen.showReadError();
                }
            }
        }.execute();
    }
}
