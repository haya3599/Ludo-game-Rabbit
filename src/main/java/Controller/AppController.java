package Controller;

import Model.GameConfig;
import View.AudioManager;
import View.EffectSettings;
import View.MainFrame;
import View.PlaceholderScreen;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Consumer;

/**
 * Application coordinator. Feature screens register themselves and the
 * controller decides which screen is visible.
 */
public final class AppController {

    private final MainFrame frame;
    private final EffectSettings effectSettings = EffectSettings.persistent();
    private final AudioManager audio = new AudioManager(effectSettings);
    private Consumer<GameConfig> gameStartHandler;

    private AppController() {
        this.frame = new MainFrame(audio);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { audio.close(); }
        });
    }

    public static void launch() {
        AppController app = new AppController();
        ScreenRegistry.registerAll(app);
        app.showInitialScreen();
        app.frame.setVisible(true);
    }

    public void register(ScreenId id, JComponent screen) {
        frame.addOrReplace(id.name(), screen);
    }

    public void show(ScreenId id) {
        if (!frame.hasScreen(id.name())) {
            JOptionPane.showMessageDialog(
                    frame,
                    "This screen is not part of the current build.",
                    "Ludo Educational Game",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        frame.showScreen(id.name());
    }

    public MainFrame getFrame() {
        return frame;
    }

    EffectSettings effectSettings() {
        return effectSettings;
    }

    AudioManager audio() {
        return audio;
    }

    public void setGameStartHandler(Consumer<GameConfig> gameStartHandler) {
        this.gameStartHandler = gameStartHandler;
    }

    public void onGameConfigured(GameConfig config) {
        if (gameStartHandler != null) {
            gameStartHandler.accept(config);
            return;
        }
        JOptionPane.showMessageDialog(
                frame,
                "The game board arrives in a later feature.",
                "Ludo Educational Game",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void showInitialScreen() {
        if (frame.hasScreen(ScreenId.HOME.name())) {
            frame.showScreen(ScreenId.HOME.name());
        } else if (frame.hasScreen(ScreenId.SETUP.name())) {
            frame.showScreen(ScreenId.SETUP.name());
        } else {
            frame.addOrReplace("PLACEHOLDER", new PlaceholderScreen());
            frame.showScreen("PLACEHOLDER");
        }
    }
}
