package View;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.Path2D;
import java.util.List;
import Model.GameplayEvent;

public final class RoyalEventDialog {
    private RoyalEventDialog() {}
    public static void showDimmed(Component parent, JDialog dialog) {
        JRootPane root = SwingUtilities.getRootPane(parent);
        if (root == null) { dialog.setVisible(true); return; }
        Component old = root.getGlassPane();
        boolean visible = old.isVisible();
        JPanel shade = new JPanel() {
            protected void paintComponent(Graphics g) {
                g.setColor(new Color(12, 5, 20, 155));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        shade.setOpaque(false);
        try {
            root.setGlassPane(shade); shade.setVisible(true);
            dialog.setVisible(true);
        } finally {
            shade.setVisible(false); root.setGlassPane(old); old.setVisible(visible);
        }
    }
    private static final Color GOLD = new Color(247, 213, 143);
    private static final Color CREAM = new Color(255, 243, 224);

    static void show(GameScreen parent, GameplayEvent.Cue cue, EffectSettings settings, AudioManager audio) {
        if (!parent.isShowing() || cue.royalOutcome() == null) return;
        show(parent, cue, settings, audio, RoyalDialogSupport.usableBounds(parent));
    }

    static void show(GameScreen parent, GameplayEvent.Cue cue, EffectSettings settings, AudioManager audio,
                     Rectangle bounds) {
        RoyalScript script = RoyalScript.forOutcome(cue.royalOutcome());
        boolean surprise = cue.type() == GameplayEvent.Type.SURPRISE_POSITIVE
                || cue.type() == GameplayEvent.Type.SURPRISE_NEGATIVE;
        boolean positive = cue.type() == GameplayEvent.Type.CORRECT;
        boolean available = cue.royalOutcome().kind() != Model.RoyalOutcome.Kind.NO_OPPONENT;
        Color light = surprise ? GOLD : positive ? new Color(147, 246, 195) : new Color(255, 167, 190);
        Color shadow = surprise ? new Color(117, 70, 32) : positive ? new Color(18, 101, 83)
                : new Color(129, 30, 72);
        RoyalRabbitAvatar avatar = new RoyalRabbitAvatar();

        Window owner = SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, "Royal Event", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        int width = RoyalDialogSupport.contentWidth(bounds, 860);
        int inset = width < 650 ? 18 : 34;
        RoyalFrame frame = new RoyalFrame(shadow);
        frame.setLayout(new BorderLayout(inset, 0));
        frame.setBorder(new EmptyBorder(24, inset, 24, inset));
        int avatarWidth = width * (width < 650 ? 34 : 43) / 100 - inset;
        int detailWidth = width - avatarWidth - 3 * inset;
        avatar.setPreferredSize(new Dimension(avatarWidth, 220));
        frame.add(avatar, BorderLayout.WEST);

        JPanel details = new JPanel(new GridBagLayout());
        details.setOpaque(false);
        GridBagConstraints row = new GridBagConstraints();
        row.gridx = 0;
        row.fill = GridBagConstraints.HORIZONTAL;
        row.weightx = 1;
        row.insets = new Insets(0, 0, 9, 0);
        details.add(label(surprise ? "ROYAL SURPRISE" : "ROYAL CHALLENGE", "SansSerif", 13, GOLD), row);
        String result = surprise ? !available ? "No eligible opponent"
                : cue.type() == GameplayEvent.Type.SURPRISE_POSITIVE ? "Royal Reward" : "Royal Setback"
                : positive ? "Correct Answer!" : "Incorrect Answer";
        dialog.getAccessibleContext().setAccessibleName(result);
        details.add(wrappingText(result, "Georgia", width < 650 ? 22 : 31, light, detailWidth), row);

        if (cue.affectedPlayer() != null) {
            String name = cue.affectedPlayer().getName();
            JComponent recipient = wrappingText(name, "SansSerif", 14, CREAM, detailWidth);
            recipient.getAccessibleContext().setAccessibleName("Affected player: " + name);
            recipient.setMinimumSize(new Dimension(0, recipient.getPreferredSize().height));
            recipient.setToolTipText(name);
            details.add(recipient, row);
        }

        boolean showRoll = cue.royalOutcome().kind() == Model.RoyalOutcome.Kind.OPPONENT_RETREAT;
        if (showRoll) {
            details.add(wrappingText(cue.message().split("\\.", 2)[0], "SansSerif", 13, CREAM, detailWidth), row);
        }

        SpeechBubble bubble = new SpeechBubble(script.subtitle(), width < 650 ? 15 : 18);
        RoyalDialogSupport.readableText(bubble.text, GOLD);
        RoyalDialogSupport.sizeText(bubble.text, detailWidth - 41);
        row.insets = new Insets(4, 0, 16, 0);
        details.add(bubble, row);

        JButton next = new ContinueButton();
        RoyalDialogSupport.action(next, "Close this result and return to the game.");
        next.addActionListener(event -> dialog.dispose());
        row.insets = new Insets(0, 0, 0, 0);
        details.add(next, row);
        frame.add(details, BorderLayout.CENTER);

        int height = Math.max(Math.min(490, bounds.height - 24), frame.getPreferredSize().height);
        RoyalDialogSupport.fit(dialog, frame, bounds, width, height, new Color(24, 8, 39));
        RoyalDialogSupport.focusOrder(dialog, List.of(bubble.text, next));

        AudioManager.Narration speech = audio == null ? null : audio.narrate(script.recording());
        Timer animation = new Timer(32, null);
        long started = System.nanoTime();
        animation.addActionListener(event -> {
            boolean reducedMotion = settings.get().reducedMotion();
            double seconds = reducedMotion ? 0 : (System.nanoTime() - started) / 1_000_000_000.0;
            avatar.animate(seconds, !reducedMotion);
            frame.advance(seconds);
            if (reducedMotion) animation.stop();
        });
        try {
            if (!settings.get().reducedMotion()) {
                avatar.animate(0, true);
                animation.start();
            }
            RoyalDialogSupport.show(parent, dialog);
        } finally {
            animation.stop();
            if (speech != null) speech.close();
            dialog.dispose();
        }
    }

    private static JLabel label(String text, String font, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(new Font(font, Font.BOLD, size));
        return label;
    }

    private static JComponent wrappingText(String text, String font, int size, Color color, int width) {
        JLabel label = label("", font, size, color);
        if (label.getFontMetrics(label.getFont()).stringWidth(text) <= width) {
            label.putClientProperty("html.disable", Boolean.TRUE);
            label.setText(text);
            return label;
        }
        JTextArea wrapped = RoyalDialogSupport.wrappedText(text, label.getFont(), color);
        wrapped.setFocusable(false);
        RoyalDialogSupport.sizeText(wrapped, width);
        return wrapped;
    }

    private static Graphics2D painting(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        return g;
    }

    private static final class RoyalFrame extends JPanel {
        private final Color shadow;
        private double seconds;

        RoyalFrame(Color shadow) {
            this.shadow = shadow;
        }

        void advance(double time) {
            seconds = time;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = painting(graphics);
            int w = getWidth();
            int h = getHeight();
            g.setPaint(new GradientPaint(0, 0, new Color(83, 38, 120), w, h, new Color(24, 8, 39)));
            g.fillRect(0, 0, w, h);
            g.setPaint(new RadialGradientPaint(w * .32f, h * .5f, w * .56f,
                    new float[]{0, .65f, 1}, new Color[]{shadow, new Color(shadow.getRed(),
                    shadow.getGreen(), shadow.getBlue(), 70), new Color(0, 0, 0, 0)}));
            g.fillRect(0, 0, w, h);
            g.setPaint(new LinearGradientPaint(0, 0, w, h, new float[]{0, .28f, .52f, .78f, 1},
                    new Color[]{GOLD, new Color(145, 84, 29), new Color(255, 236, 171),
                            new Color(168, 100, 35), GOLD}));
            g.setStroke(new BasicStroke(3));
            g.drawRoundRect(6, 6, w - 13, h - 13, 24, 24);
            g.setStroke(new BasicStroke(1));
            g.drawRoundRect(12, 12, w - 25, h - 25, 18, 18);
            diamond(g, w / 2, 9, 7);
            diamond(g, w / 2, h - 10, 7);
            for (int index = 0; index < 25; index++) {
                int x = 20 + index * 113 % Math.max(1, w - 40);
                double phase = index * 1.73;
                int y = 23 + index * 71 % Math.max(1, h - 46)
                        + (int) Math.round(4 * (Math.sin(seconds * .7 + phase) - Math.sin(phase)));
                int alpha = (int) (62 + 25 * Math.sin(seconds * .85 + phase));
                g.setColor(new Color(255, 218, 119, alpha));
                diamond(g, x, y, 1 + index % 3);
            }
            g.dispose();
        }

        private static void diamond(Graphics2D g, int x, int y, int radius) {
            g.fillPolygon(new int[]{x, x + radius, x, x - radius},
                    new int[]{y - radius, y, y + radius, y}, 4);
        }
    }

    private static final class SpeechBubble extends JPanel {
        private final JTextArea text;

        SpeechBubble(String subtitle, int fontSize) {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(new EmptyBorder(15, 25, 16, 16));
            text = RoyalDialogSupport.wrappedText(subtitle, new Font("SansSerif", Font.PLAIN, fontSize), CREAM);
            text.getAccessibleContext().setAccessibleName("Royal Rabbit subtitle");
            add(text, BorderLayout.CENTER);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = painting(graphics);
            int mid = getHeight() / 2;
            Path2D tail = new Path2D.Double();
            tail.moveTo(13, mid - 8);
            tail.lineTo(2, mid + 3);
            tail.lineTo(13, mid + 7);
            tail.closePath();
            g.setPaint(new GradientPaint(0, 0, new Color(70, 39, 92), 0, getHeight(), new Color(32, 17, 49)));
            g.fillRoundRect(10, 1, getWidth() - 12, getHeight() - 3, 22, 22);
            g.fill(tail);
            g.setColor(GOLD);
            g.drawRoundRect(10, 1, getWidth() - 12, getHeight() - 3, 22, 22);
            g.drawLine(10, mid - 5, 2, mid + 3);
            g.drawLine(2, mid + 3, 10, mid + 6);
            g.dispose();
        }
    }

    private static final class ContinueButton extends JButton {
        ContinueButton() {
            super("Continue");
            setFont(new Font("SansSerif", Font.BOLD, 16));
            setForeground(new Color(54, 26, 31));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setBorder(new EmptyBorder(12, 20, 12, 20));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = painting(graphics);
            Color top = getModel().isRollover() ? new Color(255, 249, 210) : new Color(255, 232, 165);
            Color bottom = getModel().isPressed() ? new Color(181, 106, 33) : new Color(216, 153, 56);
            g.setPaint(new GradientPaint(0, 1, top, 0, getHeight() - 2, bottom));
            g.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 24, 24);
            g.setColor(GOLD);
            g.setStroke(new BasicStroke(1));
            g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 23, 23);
            RoyalDialogSupport.focusRing(g, this, new Color(54, 26, 31));
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
