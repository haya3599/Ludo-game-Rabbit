package View;

import Model.PlayerColor;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.Random;

import static View.TutorialScreen.*;

/** The first-run invitation and the final celebration share a royal dialog frame. */
public final class TutorialMilestone extends JPanel {
    private final EffectsTimeline timeline = new EffectsTimeline();
    private final boolean reduced;
    private final boolean complete;
    private final JPanel dialog = transparent(new GridBagLayout());
    private final GameOpeningOverlay opening;
    private final JButton primary;
    private VictoryCelebration celebration;
    private double progress;
    private boolean dismissed;

    public static TutorialMilestone welcome(EffectSettings settings, Runnable start, Runnable skip) {
        return new TutorialMilestone(settings, start, skip, null);
    }

    public static TutorialMilestone victory(EffectSettings settings, Runnable play, Runnable replay, Runnable home) {
        return new TutorialMilestone(settings, play, replay, home);
    }

    private TutorialMilestone(EffectSettings settings, Runnable first, Runnable second, Runnable home) {
        super(new GridBagLayout());
        complete = home != null;
        reduced = settings.get().reducedMotion();
        opening = complete ? null : new GameOpeningOverlay();
        setBackground(INK);
        dialog.setVisible(false);
        dialog.setBorder(new EmptyBorder(22, 54, 36, 54));
        dialog.getAccessibleContext().setAccessibleName(complete ? "Tutorial complete" : "Welcome to Ludo Royal");
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = GridBagConstraints.RELATIVE;
        c.insets = new Insets(5, 0, 5, 0);
        RoyalRabbitAvatar art = new RoyalRabbitAvatar();
        art.setPreferredSize(new Dimension(230, 175));
        dialog.add(art, c);
        dialog.add(label(complete ? "ALL  11  LESSONS  COMPLETE" : "T E A M    R A B B I T", 13, GOLD), c);
        JLabel heading = label(complete ? "Congratulations!" : "Welcome to Ludo Royal!", 36, CREAM);
        heading.setFont(new Font("Georgia", Font.BOLD, 37));
        dialog.add(heading, c);
        JLabel intro = label(complete ? "You’re ready to play Ludo Royal!"
                : "<html><center>New to the game? Learn to play on the real board<br>in a short guided practice session.</center></html>",
                17, CREAM);
        intro.setFont(intro.getFont().deriveFont(Font.PLAIN));
        dialog.add(intro, c);
        c.insets = new Insets(18, 0, 4, 0);
        primary = action(complete ? "Start a Real Game" : "Start Tutorial", true, first);
        dialog.add(primary, c);
        c.insets = new Insets(0, 0, 0, 0);
        JPanel options = transparent(new FlowLayout(FlowLayout.CENTER, 6, 0));
        options.add(action(complete ? "Replay Tutorial" : "Skip & Play", false, second));
        if (complete) options.add(action("Back to Main Menu", false, home));
        dialog.add(options, c);
        add(dialog);
    }

    private JButton action(String text, boolean main, Runnable callback) {
        JButton button = button(text, main);
        button.setPreferredSize(new Dimension(main ? 310 : 210, main ? 56 : 48));
        button.addActionListener(event -> {
            if (dismissed || !dialog.isVisible()) return;
            stop();
            callback.run();
        });
        return button;
    }

    public void start(int speed) {
        if (complete || reduced) reveal();
        else timeline.play(1300 * 100 / speed, value -> {
            progress = value;
            repaint();
        }, this::reveal);
    }

    private void reveal() {
        if (dismissed) return;
        progress = 1;
        dialog.setVisible(true);
        revalidate();
        repaint();
        primary.requestFocusInWindow();
        if (complete && !reduced) {
            celebration = new VictoryCelebration(System.nanoTime(), PlayerColor.RED);
            timeline.play((int) (VictoryCelebration.DURATION_NANOS / 1_000_000), t -> repaint(), () -> {
                celebration = null;
                repaint();
            });
        }
    }

    public void stop() {
        dismissed = true;
        timeline.cancel();
        celebration = null;
    }

    @Override public void removeNotify() {
        stop();
        super.removeNotify();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight();
        g.setPaint(new RadialGradientPaint(w / 2f, h / 2f, Math.max(w, h) * .63f,
                new float[]{0, .6f, 1}, new Color[]{new Color(107, 48, 135), new Color(51, 19, 75), INK}));
        g.fillRect(0, 0, w, h);
        Random stars = new Random(37);
        for (int i = 0; i < 120; i++) {
            int x = stars.nextInt(w), y = stars.nextInt(h), r = 1 + stars.nextInt(4);
            g.setColor(new Color(255, 205, 124, 45 + stars.nextInt(125)));
            g.drawLine(x, y - r, x, y + r);
            g.drawLine(x - r, y, x + r, y);
        }
        if (progress < 1 && opening != null) {
            opening.paint(g, new Rectangle(w, h), progress, reduced);
        } else if (dialog.isVisible()) {
            if (celebration != null) celebration.paintBackdrop(g, new Rectangle(w, h), System.nanoTime());
            Rectangle b = dialog.getBounds();
            g.translate(b.x, b.y);
            g.setColor(new Color(15, 5, 31, 105));
            g.fillRoundRect(-4, 8, b.width + 8, b.height + 7, 56, 56);
            g.setPaint(new GradientPaint(0, 0, new Color(80, 35, 104), 0, b.height, INK));
            g.fillRoundRect(0, 0, b.width, b.height, 48, 48);
            g.setColor(GOLD);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(0, 0, b.width, b.height, 48, 48);
            g.setStroke(new BasicStroke(1));
            g.drawRoundRect(8, 8, b.width - 16, b.height - 16, 38, 38);
            for (int y : new int[]{4, b.height - 4}) {
                int x = b.width / 2;
                g.fillPolygon(new int[]{x - 12, x, x + 12, x}, new int[]{y, y - 9, y, y + 9}, 4);
            }
        }
        g.dispose();
    }
}
