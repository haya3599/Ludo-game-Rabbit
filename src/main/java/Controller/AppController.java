package Controller;

import Model.GameConfig;
import Model.LudoDatabase;
import Model.TutorialPreferences;
import View.AdminForms;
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
    private final boolean setupEnabled;
    private final EffectSettings effectSettings = EffectSettings.persistent();
    private final AudioManager audio = new AudioManager(effectSettings);
    private Consumer<GameConfig> gameStartHandler;
    private AdminScreens management;
    private final TutorialController tutorial;

    private AppController(boolean setupEnabled) {
        this.setupEnabled = setupEnabled;
        this.frame = new MainFrame(audio);
        tutorial = new TutorialController(effectSettings, audio, screen -> {
            register(ScreenId.TUTORIAL, screen);
            show(ScreenId.TUTORIAL);
        }, destination -> {
            if (destination == ScreenId.SETUP) SetupScreens.register(this);
            show(destination);
            frame.removeScreen(ScreenId.TUTORIAL.name());
        });
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) {
                if (management != null) {
                    management.clearSession();
                }
                tutorial.close();
                audio.close();
            }
        });
    }

    public static void launch(boolean setupEnabled) {
        AppController app = new AppController(setupEnabled);
        ScreenRegistry.registerAll(app);
        app.showInitialScreen();
        app.frame.setVisible(true);
        if (setupEnabled) {
            app.show(ScreenId.ADMIN);
        } else {
            AdminForms.attempt(app.frame, LudoDatabase::local);
            app.tutorial.welcome(TutorialPreferences.local());
        }
    }

    TutorialController tutorial() { return tutorial; }

    public void register(ScreenId id, JComponent screen) {
        frame.addOrReplace(id.name(), screen);
    }

    public void show(ScreenId id) {
        if (id == ScreenId.ADMIN) {
            AdminForms.attempt(frame, () -> {
                if (management == null) {
                    management = new AdminScreens(this, setupEnabled);
                }
                management.open();
            });
            return;
        }
        if (!frame.hasScreen(id.name())) {
            JOptionPane.showMessageDialog(
                    frame,
                    "This screen is not part of the current build.",
                    "Ludo Educational Game",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        frame.showScreen(id.name());
        if (management != null) {
            management.clearSession();
            frame.removeScreen(ScreenId.ADMIN.name());
        }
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
