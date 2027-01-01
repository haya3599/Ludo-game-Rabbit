import Controller.AppController;
import Controller.EffectsPreview;
import View.RoyalScrollBarUI;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Entry point for the Ludo Educational Game.
 */
public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            UIManager.put("ScrollBarUI", RoyalScrollBarUI.class.getName());
            if (args.length == 1 && "--preview-effects".equals(args[0])) {
                EffectsPreview.launch();
            } else {
                AppController.launch(args.length == 1 && "--setup-admin".equals(args[0]));
            }
        });
    }

    private static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException exception) {
            // The default look and feel remains usable.
        }
    }
}
