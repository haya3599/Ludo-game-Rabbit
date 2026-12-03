package Controller;

import Model.Game;
import Model.Piece;
import Model.PreviewMatch;
import View.AudioManager;
import View.EffectSettings;
import View.GameScreen;
import View.GameScreen.CelebrationMode;
import View.MainFrame;

import javax.swing.*;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** The opt-in development window, with a fresh sample match for each replay. */
public final class EffectsPreview {
    private enum Scenario {
        GAME_OVER("Game Over celebration", CelebrationMode.FULL),
        WINNER("Winner crown and banner", CelebrationMode.WINNER),
        CONFETTI("Falling confetti only", CelebrationMode.CONFETTI),
        FIREWORKS("Golden sparkles and fireworks only", CelebrationMode.FIREWORKS),
        AUDIO("Victory sound only", CelebrationMode.AUDIO_ONLY),
        DICE("Dice roll and sound", PreviewMatch.DICE),
        GLOW("Movable-piece glow and path preview", PreviewMatch.GLOW),
        MOVEMENT("Piece movement and sound", PreviewMatch.MOVEMENT),
        CAPTURE("Capture", PreviewMatch.CAPTURE),
        BLOCK_FORMED("Double block formed", PreviewMatch.BLOCK_FORMED),
        BLOCK_BROKEN("Double block removed", PreviewMatch.BLOCK_BROKEN),
        CORRECT("Correct answer", PreviewMatch.CORRECT),
        INCORRECT("Incorrect answer", PreviewMatch.INCORRECT),
        SURPRISE_BONUS("Surprise square bonus roll", PreviewMatch.SURPRISE_BONUS),
        SURPRISE_RETREAT("Surprise square return to castle", PreviewMatch.SURPRISE_RETREAT),
        HOME("Final home arrival", PreviewMatch.HOME),
        PLAYER_FINISHED("Player finishes all four pieces", PreviewMatch.PLAYER_FINISHED);

        final String title;
        final PreviewMatch match;
        final CelebrationMode celebration;

        Scenario(String title, CelebrationMode celebration) {
            this(title, PreviewMatch.RESULTS, celebration);
        }

        Scenario(String title, PreviewMatch match) {
            this(title, match, null);
        }

        Scenario(String title, PreviewMatch match, CelebrationMode celebration) {
            this.title = title;
            this.match = match;
            this.celebration = celebration;
        }
    }

    private final EffectSettings settings = EffectSettings.inMemory();
    private final AudioManager audio = new AudioManager(settings);
    private final MainFrame frame = new MainFrame(audio);
    private Scenario current = Scenario.GAME_OVER;
    private GameScreen activeScreen;

    private EffectsPreview() {
        frame.setJMenuBar(createMenu());
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { audio.close(); }
        });
    }

    public static void launch() {
        EffectsPreview preview = new EffectsPreview();
        preview.show(Scenario.GAME_OVER);
        preview.frame.setVisible(true);
    }

    private JMenuBar createMenu() {
        JMenuBar bar = new JMenuBar();
        JMenu preview = new JMenu("Preview");
        preview.setMnemonic(KeyEvent.VK_P);
        JMenuItem replay = new JMenuItem("Replay current effect");
        replay.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0));
        replay.addActionListener(event -> show(current));
        preview.add(replay);
        preview.addSeparator();

        JMenu results = new JMenu("Results and victory");
        JMenu board = new JMenu("Board and dice");
        ButtonGroup choices = new ButtonGroup();
        for (Scenario scenario : Scenario.values()) {
            JRadioButtonMenuItem choice = new JRadioButtonMenuItem(scenario.title, scenario == current);
            choice.addActionListener(event -> show(scenario));
            choices.add(choice);
            (scenario.celebration == null ? board : results).add(choice);
        }
        preview.add(results);
        preview.add(board);
        bar.add(preview);
        return bar;
    }

    private void show(Scenario scenario) {
        Game game = scenario.match.create();
        GameScreen screen = new GameScreen(game.getPlayers(), game.getBoardGeometry(), settings, audio);
        screen.setOnLeave(frame::dispose);
        current = scenario;
        activeScreen = screen;
        frame.setTitle("Ludo Effects Preview - " + scenario.title);
        frame.addOrReplace("preview", screen);
        frame.showScreen("preview");
        SwingUtilities.invokeLater(() -> {
            if (activeScreen != screen || !screen.isShowing()) return;
            screen.startMatchPresentation(false);
            if (scenario.celebration != null) {
                screen.showResults(game.getRankings(), 12 * 60 + 48, scenario.celebration);
            } else {
                playBoardEffect(scenario, game, screen);
            }
        });
    }

    private void playBoardEffect(Scenario scenario, Game game, GameScreen screen) {
        GameplayController controller = switch (scenario.match) {
            case CORRECT, INCORRECT -> new GameplayController(game, screen,
                    (question, playerName) -> scenario.match.answer(question));
            default -> new GameplayController(game, screen);
        };
        if (scenario == Scenario.DICE) {
            controller.roll();
            return;
        }

        screen.setDiceRoll(game.getLastDiceRoll(), game.getLastMultiplierDieName());
        if (scenario == Scenario.GLOW) {
            screen.setMessage("Hover over a highlighted piece to preview its route.");
            return;
        }
        Piece mover = game.getCurrentPlayer().getPieces().get(0);
        screen.setMessage(scenario.title);
        screen.waitForPresentation(400, () -> controller.selectPiece(mover));
    }
}
