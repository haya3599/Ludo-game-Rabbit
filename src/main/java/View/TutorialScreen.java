package View;

import Model.Game;
import Model.GameplayEvent;
import Model.GridPoint;
import Model.Piece;
import Model.Question;
import Model.TutorialSession;
import Model.TutorialSession.Phase;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Guided layout around a live GameScreen. The card has its own space beside the board. */
public final class TutorialScreen extends JPanel {
    static final Color INK = new Color(23, 9, 39);
    static final Color GOLD = new Color(255, 211, 125);
    static final Color CREAM = new Color(255, 246, 222);
    private static final Color MINT = new Color(142, 244, 193);

    private final GameScreen screen;
    private final TutorialOverlay overlay;
    private final JPanel guide = transparent(new BorderLayout());
    private final JPanel controls = transparent(null);
    private final JLabel step = label("", 14, GOLD);
    private final JProgressBar progress = new JProgressBar(0, TutorialSession.Lesson.values().length * 2);
    private final JLabel title = label("", 25, CREAM);
    private final JLabel prompt = label("", 15, GOLD);
    private final JTextArea detail = new JTextArea();
    private final JPanel card = new JPanel(new BorderLayout(0, 9)) {
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(new Color(12, 4, 29, 130));
            g.fillRoundRect(1, 6, w - 2, h - 7, 26, 26);
            g.setPaint(new GradientPaint(0, 0, new Color(89, 43, 112), w, h, new Color(41, 19, 68)));
            g.fillRoundRect(1, 1, w - 3, h - 7, 26, 26);
            g.setColor(new Color(233, 183, 102, 175));
            g.drawRoundRect(1, 1, w - 3, h - 7, 26, 26);
            g.dispose();
        }
    };
    private final boolean reduced;
    private final Timer pulse = new Timer(32, e -> tick());
    private final Timer reminder = new Timer(1500, e -> restorePrompt());
    private String instruction;
    private Phase phase;
    private long transition;
    private Piece focused;
    private Consumer<Piece> select;
    private IntConsumer submit;

    public TutorialScreen(Game game, EffectSettings settings, AudioManager audio,
                          Runnable restart, Runnable skip, Runnable exit) {
        super(new BorderLayout());
        setBackground(INK);
        reduced = settings.get().reducedMotion();
        screen = new GameScreen(game.getPlayers(), game.getBoardGeometry(), settings, audio);
        screen.installGuide(guide, controls);
        overlay = new TutorialOverlay(screen, reduced, this::nudge);
        add(header(restart, skip, exit), BorderLayout.NORTH);
        add(new JLayer<>(screen, overlay), BorderLayout.CENTER);
        reminder.setRepeats(false);

        title.setFont(new Font("Georgia", Font.BOLD, 24));
        detail.setEditable(false);
        detail.setFocusable(false);
        detail.setOpaque(false);
        detail.setLineWrap(true);
        detail.setWrapStyleWord(true);
        detail.setForeground(CREAM);
        detail.setFont(new Font("SansSerif", Font.PLAIN, 16));
        card.setBorder(new EmptyBorder(16, 19, 21, 19));
        card.setOpaque(false);
        card.add(title, BorderLayout.NORTH);
        card.add(detail, BorderLayout.CENTER);
        card.add(prompt, BorderLayout.SOUTH);

        BoardPanel board = screen.board();
        board.getAccessibleContext().setAccessibleName("Select the highlighted piece");
        board.getInputMap().put(KeyStroke.getKeyStroke("released SPACE"), "choose");
        board.getInputMap().put(KeyStroke.getKeyStroke("released ENTER"), "choose");
        board.getActionMap().put("choose", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                if (phase == Phase.SELECT) select.accept(focused);
            }
        });
    }

    public GameScreen match() { return screen; }

    public void onInput(Runnable roll, Consumer<Piece> select, IntConsumer answer) {
        screen.setOnRoll(roll);
        this.select = select;
        screen.setOnPieceSelected(select);
        submit = answer;
    }

    private JPanel header(Runnable restart, Runnable skip, Runnable exit) {
        JPanel header = transparent(new BorderLayout(20, 0));
        header.setBorder(new EmptyBorder(12, 25, 0, 22));
        JLabel name = label("Royal Practice", 23, CREAM);
        name.setFont(new Font("Georgia", Font.BOLD, 23));
        header.add(name, BorderLayout.WEST);
        JPanel meter = transparent(new BorderLayout(0, 6));
        meter.setBorder(new EmptyBorder(3, 0, 6, 0));
        progress.setForeground(new Color(251, 193, 77));
        progress.setBackground(new Color(85, 48, 105));
        progress.setBorderPainted(false);
        progress.setPreferredSize(new Dimension(160, 6));
        progress.getAccessibleContext().setAccessibleName("Tutorial progress");
        meter.add(step, BorderLayout.CENTER);
        meter.add(progress, BorderLayout.SOUTH);
        header.add(meter, BorderLayout.CENTER);
        JPanel actions = transparent(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        actions.add(navigation("Restart Tutorial", 144, restart));
        actions.add(navigation("Skip Tutorial", 130, skip));
        actions.add(navigation("Exit to Main Menu", 160, exit));
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private static JButton navigation(String text, int width, Runnable action) {
        JButton button = new HomeScreen.RoyalButton(text);
        button.setPreferredSize(new Dimension(width, 40));
        button.addActionListener(e -> action.run());
        return button;
    }

    public void display(TutorialSession session) {
        reminder.stop();
        phase = session.phase();
        Game game = session.game();
        int index = session.lesson().ordinal();
        step.setText(game.getBoardGeometry().getDifficulty().getDisplayName() + "    /    Step "
                + (index + 1) + " of " + TutorialSession.Lesson.values().length);
        progress.setValue(2 * index + (phase == Phase.FEEDBACK ? 2 : 1));
        boolean roll = phase == Phase.ROLL;
        boolean quiz = phase == Phase.ANSWER;
        Piece target = session.target();
        List<GridPoint> path = target == null ? List.of() : game.getLegalPaths().get(target);
        if (roll) {
            screen.setCurrentPlayer(game.getCurrentPlayer());
            screen.setTurnNumber(game.getTurnNumber());
            screen.setDiceRoll(null, game.getPendingExtraRoll() == Game.PendingExtraRoll.SURPRISE
                    ? "UltraBoost" : game.getBoardGeometry().getDifficulty().getMultiplierDieName());
        }
        screen.setRollEnabled(roll);
        screen.setHighlights(target == null ? List.of() : List.of(target));
        screen.setLegalPaths(target == null ? Map.of() : Map.of(target, path));
        screen.board().setFocusable(target != null);
        focused = target;
        screen.board().setCursor(Cursor.getPredefinedCursor(target == null ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
        controls.setVisible(!quiz);
        if (quiz) {
            guide.removeAll();
            showQuestion(game.getPendingQuestion());
        } else {
            if (card.getParent() == null) {
                guide.removeAll();
                guide.add(card, BorderLayout.CENTER);
            }
            TutorialGuide cue = TutorialGuide.forSession(session);
            title.setText(cue.title());
            detail.setText(cue.detail());
            instruction = cue.prompt();
            restorePrompt();
            if (roll) screen.rollControl().requestFocusInWindow();
            if (target != null) screen.board().requestFocusInWindow();
        }
        overlay.focus(phase, target, path);
        transition = System.nanoTime();
        if (!reduced) pulse.start();
        revalidate();
        repaint();
    }

    private void showQuestion(Question question) {
        JPanel challenge = transparent(new BorderLayout(0, 14));
        JLabel heading = label("Royal Challenge", 23, GOLD);
        heading.setFont(title.getFont());
        JPanel intro = transparent(new BorderLayout(0, 8));
        intro.add(heading, BorderLayout.NORTH);
        JLabel text = label("<html>" + question.getPrompt() + "<br><br>"
                + "<font color='#f4ce83'>Green, yellow and red questions move you 1, 2 or 3 steps. "
                + "Correct moves forward. Wrong moves back.</font></html>", 15, CREAM);
        intro.add(text, BorderLayout.CENTER);
        challenge.add(intro, BorderLayout.NORTH);
        JButton confirm = button("Confirm Answer", true);
        confirm.setEnabled(false);
        ButtonGroup choices = new ButtonGroup();
        JPanel options = transparent(new GridLayout(4, 1, 0, 5));
        for (int i = 0; i < question.getChoices().size(); i++) {
            JRadioButton choice = new JRadioButton(question.getChoices().get(i));
            choice.setActionCommand(Integer.toString(i));
            choice.setFont(prompt.getFont());
            choice.setForeground(CREAM);
            choice.setOpaque(false);
            choice.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            choice.addActionListener(e -> {
                confirm.setEnabled(true);
                prompt.setText("Confirm your choice");
                prompt.setForeground(MINT);
            });
            choices.add(choice);
            options.add(choice);
        }
        challenge.add(options, BorderLayout.CENTER);
        JPanel footer = transparent(new BorderLayout(0, 6));
        instruction = "Choose an answer";
        restorePrompt();
        footer.add(prompt, BorderLayout.NORTH);
        footer.add(confirm, BorderLayout.SOUTH);
        challenge.add(footer, BorderLayout.SOUTH);
        confirm.addActionListener(e -> {
            if (choices.getSelection() != null && phase == Phase.ANSWER) {
                confirm.setEnabled(false);
                submit.accept(Integer.parseInt(choices.getSelection().getActionCommand()));
            }
        });
        guide.add(challenge, BorderLayout.CENTER);
        options.getComponent(0).requestFocusInWindow();
    }

    public void outcome(GameplayEvent.Cue cue) {
        if (cue.royalOutcome().kind() == Model.RoyalOutcome.Kind.EXTRA_ROLL) title.setText("Surprise!");
    }

    public void nudge() {
        prompt.setText(switch (phase) {
            case ROLL -> "Try the gold Roll Dice button";
            case SELECT -> "Follow the arrow to your piece";
            case ANSWER -> "Choose an answer, then confirm";
            default -> instruction;
        });
        prompt.setForeground(new Color(255, 228, 164));
        reminder.restart();
        repaint();
    }

    private void restorePrompt() {
        prompt.setText(instruction);
        prompt.setForeground(phase == Phase.FEEDBACK ? MINT : GOLD);
        if (phase != Phase.ANSWER && prompt.getParent() != card) card.add(prompt, BorderLayout.SOUTH);
    }

    private void tick() {
        if (phase != Phase.ROLL && phase != Phase.SELECT && System.nanoTime() - transition > 300_000_000L) {
            pulse.stop();
        }
        repaint();
    }

    public void stop() {
        pulse.stop();
        reminder.stop();
        phase = Phase.CLOSED;
        submit = null;
        select = null;
        focused = null;
        screen.setOnRoll(null);
        screen.setOnPieceSelected(piece -> {});
        screen.setVisible(false);
    }

    @Override public void removeNotify() {
        stop();
        super.removeNotify();
    }

    static JButton button(String text, boolean primary) {
        JButton button = new GameScreen.RoyalButton(text, primary);
        button.setFont(new Font("SansSerif", Font.BOLD, 16));
        button.setPreferredSize(new Dimension(220, 50));
        return button;
    }

    static JLabel label(String text, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("SansSerif", Font.BOLD, size));
        label.setForeground(color);
        return label;
    }

    static JPanel transparent(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }
}
