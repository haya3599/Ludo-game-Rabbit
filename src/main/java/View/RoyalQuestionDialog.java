
package View;

import Model.Question;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;

public final class RoyalQuestionDialog {

    private static final Color GOLD = new Color(215, 178, 112);
    private static final Color LIGHT_GOLD = new Color(255, 232, 181);
    private static final Color DARK = new Color(27, 12, 40);
    private static final Color CREAM = new Color(255, 248, 235);
    private static final Color MUTED = new Color(184, 160, 199);

    private RoyalQuestionDialog() {}

    public static int show(
            Component parent,
            Question question,
            String playerName) {
        return show(parent, question, playerName, null);
    }

    public static int show(Component parent, Question question, String playerName, Color playerColor) {
        return show(parent, question, playerName, playerColor,
                RoyalDialogSupport.usableBounds(parent));
    }

    static int show(Component parent, Question question, String playerName, Color playerColor, Rectangle bounds) {
        Window owner = SwingUtilities.getWindowAncestor(parent);

        JDialog dialog = new JDialog(
                owner,
                "Royal Challenge",
                Dialog.ModalityType.APPLICATION_MODAL
        );

        dialog.setUndecorated(true);
        dialog.setBackground(new Color(0, 0, 0, 0));
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

        int[] selected = {-1};
        int[] result = {-1};

        int width = RoyalDialogSupport.contentWidth(bounds, 900);
        int sidebarWidth = Math.min(250, Math.max(158, width / 3));
        int padding = width < 650 ? 14 : 25;
        int answerWidth = width - 20 - sidebarWidth - 2 * padding;

        JPanel root = new JPanel(new BorderLayout()) {

            @Override
            protected void paintComponent(Graphics graphics) {

                Graphics2D g = prepare(graphics);

                int w = getWidth();
                int h = getHeight();

                g.setPaint(new GradientPaint(
                        0, 0, new Color(67, 31, 88),
                        w, h, DARK
                ));

                g.fillRoundRect(2, 2, w - 4, h - 4, 32, 32);

                g.setPaint(new GradientPaint(
                        0, 0, LIGHT_GOLD,
                        w, h, new Color(126, 88, 45)
                ));

                g.setStroke(new BasicStroke(2f));
                g.drawRoundRect(3, 3, w - 7, h - 7, 30, 30);
                g.setStroke(new BasicStroke(0.8f));

g.setColor(new Color(255, 223, 157, 90));

g.drawRoundRect(
        7, 7,
        w - 15, h - 15,
        24, 24
);

                g.dispose();
            }
        };

        root.setOpaque(false);
        root.setBorder(new EmptyBorder(10, 10, 10, 10));

        // LEFT SIDE: Royal identity and player information

        JPanel sidebar = new JPanel() {

            @Override
            protected void paintComponent(Graphics graphics) {

                Graphics2D g = prepare(graphics);

                int w = getWidth();
                int h = getHeight();

                g.setPaint(new LinearGradientPaint(
        0, 0, 0, Math.max(1, h),
        new float[]{0f, 0.35f, 0.7f, 1f},
        new Color[]{
                new Color(92, 46, 117),
                new Color(65, 30, 86),
                new Color(43, 20, 62),
                new Color(27, 12, 40)
        }
));

                g.fillRoundRect(0, 0, w, h, 24, 24);

                // Paint the glow behind the original logo, not over it.
                float glowY = 90f;
                for (Component child : getComponents()) {
                    if (child instanceof JLabel logo && logo.getPreferredSize().width == 130) {
                        glowY = child.getY() + child.getHeight() / 2f;
                        break;
                    }
                }
                g.setPaint(new RadialGradientPaint(
                        w / 2f, glowY, 90f,
                        new float[]{0f, 0.5f, 1f},
                        new Color[]{new Color(255, 218, 143, 100),
                                new Color(204, 151, 72, 40),
                                new Color(204, 151, 72, 0)}));
                g.fillRoundRect(0, 0, w, h, 24, 24);


                g.setColor(new Color(215, 178, 112, 75));
                g.drawRoundRect(1, 1, w - 3, h - 3, 24, 24);

                g.dispose();
            }
        };

        sidebar.setOpaque(false);
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBorder(new EmptyBorder(24, 8, 22, 8));

        sidebar.add(Box.createVerticalGlue());

        JLabel rabbit = RoyalLeaveDialog.createRabbitLabel();
        rabbit.setHorizontalAlignment(SwingConstants.CENTER);
        rabbit.setVerticalAlignment(SwingConstants.CENTER);

        if (rabbit.getIcon() instanceof ImageIcon icon) {

            Image image = icon.getImage().getScaledInstance(
                    126, 126, Image.SCALE_SMOOTH
            );

            rabbit.setIcon(new ImageIcon(image));
        }

        rabbit.setAlignmentX(Component.CENTER_ALIGNMENT);
        rabbit.setPreferredSize(new Dimension(130, 130));
        rabbit.setMaximumSize(new Dimension(130, 130));

        sidebar.add(rabbit);
        sidebar.add(Box.createVerticalStrut(14));

        sidebar.add(label("ROYAL", 30, LIGHT_GOLD, Font.BOLD, "Georgia"));
        sidebar.add(label("CHALLENGE", 23, GOLD, Font.BOLD, "Georgia"));

        sidebar.add(Box.createVerticalStrut(8));

        sidebar.add(label(
                "THE KNOWLEDGE ARENA",
                10, MUTED, Font.BOLD, "SansSerif"
        ));

        sidebar.add(Box.createVerticalStrut(22));
        sidebar.add(divider());
        sidebar.add(Box.createVerticalStrut(20));

        sidebar.add(label(
                "RESPONDENT",
                10, MUTED, Font.PLAIN, "SansSerif"
        ));

        sidebar.add(Box.createVerticalStrut(6));

        JLabel identity = label(playerName, 20, CREAM, Font.BOLD, "SansSerif");
        identity.putClientProperty("html.disable", Boolean.TRUE);
        identity.setToolTipText(playerName);
        identity.getAccessibleContext().setAccessibleName("Respondent: " + playerName);
        if (playerColor != null) {
            identity.setIcon(new Icon() {
                public int getIconWidth() { return 15; }
                public int getIconHeight() { return 15; }
                public void paintIcon(Component c, Graphics g, int x, int y) {
                    g.setColor(playerColor); g.fillRect(x, y, 14, 14);
                    g.setColor(GOLD); g.drawRect(x, y, 14, 14);
                }
            });
            identity.setIconTextGap(8);
        }
        int nameWidth = sidebarWidth - 16 - (playerColor == null ? 0 : 23);
        if (identity.getFontMetrics(identity.getFont()).stringWidth(playerName) <= nameWidth) {
            sidebar.add(identity);
        } else {
            JTextArea name = RoyalDialogSupport.wrappedText(playerName, identity.getFont(), CREAM);
            name.setFocusable(false);
            name.getAccessibleContext().setAccessibleName("Respondent: " + playerName);
            RoyalDialogSupport.sizeText(name, nameWidth);
            JPanel respondent = new JPanel(new BorderLayout(8, 0));
            respondent.setOpaque(false);
            respondent.add(new JLabel(identity.getIcon()), BorderLayout.WEST);
            respondent.add(name, BorderLayout.CENTER);
            respondent.setMaximumSize(respondent.getPreferredSize());
            sidebar.add(respondent);
        }

        sidebar.add(Box.createVerticalStrut(16));

        String difficulty = question.getDifficulty()
                .getDisplayName().toUpperCase(Locale.ROOT);

        Color levelColor = switch (question.getDifficulty()) {
            case EASY -> new Color(165, 218, 174);
            case MEDIUM -> LIGHT_GOLD;
            case HARD -> new Color(255, 161, 170);
        };

        JLabel level = label(
                difficulty + " LEVEL",
                12, levelColor, Font.BOLD, "SansSerif"
        );

        level.setBorder(new EmptyBorder(8, 16, 8, 16));

        sidebar.add(level);
        sidebar.add(Box.createVerticalStrut(15));

        int steps = switch (question.getDifficulty()) {
            case EASY -> 1;
            case MEDIUM -> 2;
            case HARD -> 3;
        };

        sidebar.add(label(
                String.format("%02d", steps),
                42, LIGHT_GOLD, Font.BOLD, "Georgia"
        ));

        sidebar.add(label(
                steps == 1 ? "Movement step" : "Movement steps",
                12, MUTED, Font.PLAIN, "SansSerif"
        ));

        sidebar.add(Box.createVerticalGlue());
        sidebar.add(Box.createVerticalStrut(15));

        sidebar.add(label(
                "T E A M   R A B B I T",
                10, GOLD, Font.PLAIN, "SansSerif"
        ));

        sidebar.setPreferredSize(new Dimension(sidebarWidth, sidebar.getPreferredSize().height));
        root.add(sidebar, BorderLayout.WEST);

        // RIGHT SIDE: Question and answers

        JPanel content = new JPanel();

        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(new EmptyBorder(24, padding, 24, padding));

        JLabel section = new JLabel("KNOWLEDGE CHALLENGE");

        section.setFont(new Font("SansSerif", Font.BOLD, 11));
        section.setForeground(GOLD);
        section.setAlignmentX(Component.LEFT_ALIGNMENT);

        content.add(section);
        content.add(Box.createVerticalStrut(10));

        JPanel questionCard = new JPanel(new BorderLayout()) {

            @Override
            protected void paintComponent(Graphics graphics) {

                Graphics2D g = prepare(graphics);

                g.setPaint(new GradientPaint(
                        0, 0, new Color(83, 43, 103),
                        getWidth(), getHeight(),
                        new Color(49, 24, 68)
                ));

                g.fillRoundRect(
                        0, 0, getWidth(), getHeight(), 20, 20
                );

                g.setColor(new Color(145, 107, 164));
                g.drawRoundRect(
                        1, 1, getWidth() - 3,
                        getHeight() - 3, 20, 20
                );

                g.dispose();
            }
        };

        questionCard.setOpaque(false);
        questionCard.setBorder(new EmptyBorder(18, 18, 18, 18));

        JTextArea prompt = RoyalDialogSupport.wrappedText(question.getPrompt(), new Font("SansSerif", Font.BOLD, 19), CREAM);
        prompt.getAccessibleContext().setAccessibleName("Question prompt");
        RoyalDialogSupport.readableText(prompt, LIGHT_GOLD);
        RoyalDialogSupport.sizeText(prompt, answerWidth - 36);

        questionCard.add(prompt, BorderLayout.CENTER);

        questionCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        questionCard.setMaximumSize(new Dimension(
                Integer.MAX_VALUE,
                questionCard.getPreferredSize().height
        ));

        content.add(questionCard);
        content.add(Box.createVerticalStrut(18));

        JButton submit = royalButton("Confirm Answer", true);
        RoyalDialogSupport.action(submit, "Submit the selected answer and reveal the result.");
        submit.setEnabled(false);

        JButton skip = royalButton("Skip Question", false);
        RoyalDialogSupport.action(skip, "Review the movement penalty before skipping this question.");
        boolean[] confirmingSkip = {false};
        Runnable requestSkip = () -> {
            if (confirmingSkip[0] || !dialog.isShowing()) return;
            confirmingSkip[0] = true;
            try {
                String movement = steps == 1 ? "one step" : steps + " steps";
                JButton keepAnswering = new JButton("Keep Answering");
                JButton confirmSkip = new JButton("Skip Question");
                RoyalDialogSupport.action(keepAnswering, "Return to the question and keep your selection.");
                RoyalDialogSupport.action(confirmSkip, "Skip the question and accept the movement penalty.");
                JOptionPane warning = new JOptionPane(
                        new String[]{"Skipping counts as an incorrect answer.",
                                "Your piece will try to move back " + movement + ".",
                                "The board rules determine how far it can move."},
                        JOptionPane.WARNING_MESSAGE, JOptionPane.DEFAULT_OPTION, null,
                        new Object[]{keepAnswering, confirmSkip}, keepAnswering);
                keepAnswering.addActionListener(event -> warning.setValue(keepAnswering));
                confirmSkip.addActionListener(event -> warning.setValue(confirmSkip));
                JDialog confirmation = warning.createDialog(dialog, "Skip Royal Challenge?");
                RoyalDialogSupport.focusOrder(confirmation, List.of(keepAnswering, confirmSkip));
                Component previousFocus = dialog.getFocusOwner();
                try {
                    confirmation.setVisible(true);
                } finally {
                    confirmation.dispose();
                }
                if (warning.getValue() == confirmSkip) {
                    dialog.dispose();
                } else if (previousFocus != null) {
                    previousFocus.requestFocusInWindow();
                }
            } finally {
                confirmingSkip[0] = false;
            }
        };
        skip.addActionListener(event -> requestSkip.run());

        ButtonGroup group = new ButtonGroup();
        List<JComponent> focusOrder = new ArrayList<>();
        focusOrder.add(prompt);

        for (int i = 0; i < question.getChoices().size(); i++) {

            final int index = i;
            final char letter = (char) ('A' + i);
            String choice = question.getChoices().get(i);
            JTextArea answer = RoyalDialogSupport.wrappedText(choice, new Font("SansSerif", Font.PLAIN, 15), CREAM);
            RoyalDialogSupport.sizeText(answer, answerWidth - 100);

            JToggleButton option = new JToggleButton() {

                @Override
                protected void paintComponent(Graphics graphics) {
                    Graphics2D g = prepare(graphics);
                    int w = getWidth();
                    int h = getHeight();
                    Color top = isSelected() ? new Color(106, 79, 48)
                            : getModel().isRollover() ? new Color(84, 46, 105) : new Color(61, 32, 81);
                    Color bottom = isSelected() ? new Color(65, 44, 49)
                            : getModel().isRollover() ? new Color(58, 28, 80) : new Color(43, 21, 61);
                    g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
                    g.fillRoundRect(1, 1, w - 2, h - 2, 16, 16);
                    g.setColor(isSelected() ? LIGHT_GOLD : new Color(113, 80, 133));
                    g.drawRoundRect(1, 1, w - 3, h - 3, 16, 16);

                    int badgeY = (h - 34) / 2;
                    g.setPaint(new GradientPaint(0, badgeY,
                            isSelected() ? LIGHT_GOLD : new Color(100, 62, 120),
                            0, badgeY + 34, isSelected() ? GOLD : new Color(65, 34, 85)));
                    g.fillRoundRect(12, badgeY, 34, 34, 10, 10);
                    g.setColor(isSelected() ? DARK : LIGHT_GOLD);
                    g.setFont(new Font("SansSerif", Font.BOLD, 16));
                    g.drawString(String.valueOf(letter), 29 - g.getFontMetrics().charWidth(letter) / 2, badgeY + 23);

                    int cx = w - 22;
                    int cy = h / 2;
                    g.setColor(isSelected() ? LIGHT_GOLD : MUTED);
                    g.drawOval(cx - 6, cy - 6, 12, 12);
                    if (isSelected()) g.fillOval(cx - 3, cy - 3, 6, 6);
                    RoyalDialogSupport.focusRing(g, this, CREAM);
                    g.dispose();

                    Graphics answerGraphics = graphics.create(60, (h - answer.getHeight()) / 2,
                            answer.getWidth(), answer.getHeight());
                    answer.paint(answerGraphics);
                    answerGraphics.dispose();
                }
            };
            option.setOpaque(false);
            option.setContentAreaFilled(false);
            option.setBorderPainted(false);
            option.setRolloverEnabled(true);
            option.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            option.getAccessibleContext().setAccessibleName(letter + ". " + choice);
            RoyalDialogSupport.action(option, "Select this answer. Use Confirm Answer to submit it.");
            sizeButton(option, answerWidth, Math.max(58, answer.getHeight() + 24));
            option.addActionListener(event -> {
                selected[0] = index;
                submit.setEnabled(true);
            });
            group.add(option);
            focusOrder.add(option);
            content.add(option);
            content.add(Box.createVerticalStrut(9));
        }

        sizeButton(submit, answerWidth, 50);
        submit.addActionListener(event -> {
            if (selected[0] >= 0 && result[0] < 0 && dialog.isShowing()) {
                result[0] = selected[0];
                dialog.dispose();
            }
        });
        sizeButton(skip, answerWidth, 42);
        content.add(submit);
        content.add(Box.createVerticalStrut(8));
        content.add(skip);
        root.add(content, BorderLayout.CENTER);

        dialog.getRootPane().registerKeyboardAction(event -> requestSkip.run(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                requestSkip.run();
            }
        });
        RoyalDialogSupport.fit(dialog, root, bounds, width, Math.max(480, root.getPreferredSize().height), DARK);
        focusOrder.add(submit);
        focusOrder.add(skip);
        RoyalDialogSupport.focusOrder(dialog, focusOrder);
        RoyalDialogSupport.show(parent, dialog);
        return result[0];
    }

    private static void sizeButton(AbstractButton button, int width, int height) {
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setPreferredSize(new Dimension(width, height));
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
    }

    private static JButton royalButton(String text, boolean primary) {
        JButton submit = new JButton(text) {

            @Override
            protected void paintComponent(Graphics graphics) {

                Graphics2D g = prepare(graphics);

                int w = getWidth();
                int h = getHeight();

                if (!isEnabled()) {

                    g.setPaint(new GradientPaint(
                            0, 0, new Color(84, 65, 97),
                            0, h, new Color(58, 43, 71)
                    ));

                } else if (!primary) {
                    g.setPaint(new GradientPaint(0, 0,
                            getModel().isRollover() ? new Color(93, 52, 115) : new Color(70, 39, 92),
                            0, h, DARK));

                } else if (getModel().isPressed()) {

                    g.setPaint(new GradientPaint(
                            0, 0, GOLD,
                            0, h, new Color(163, 116, 52)
                    ));

                } else if (getModel().isRollover()) {

                    g.setPaint(new GradientPaint(
                            0, 0, new Color(255, 244, 204),
                            0, h, GOLD
                    ));

                } else {

                    g.setPaint(new LinearGradientPaint(
                            0, 0, 0, Math.max(1, h),
                            new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
new Color[]{
        new Color(255, 239, 195),
        new Color(240, 211, 150),
        new Color(220, 181, 108),
        new Color(195, 151, 78),
        new Color(163, 116, 52)
}
                    ));
                }

                g.fillRoundRect(1, 1, w - 2, h - 2, 15, 15);

                g.setColor(isEnabled()
                        ? LIGHT_GOLD
                        : new Color(119, 95, 135));

                g.drawRoundRect(1, 1, w - 3, h - 3, 15, 15);

                g.setFont(getFont());

                g.setColor(!isEnabled() ? MUTED : primary ? DARK : CREAM);

                FontMetrics fm = g.getFontMetrics();

                g.drawString(
                        getText(),
                        (w - fm.stringWidth(getText())) / 2,
                        (h - fm.getHeight()) / 2 + fm.getAscent()
                );

                RoyalDialogSupport.focusRing(g, this, primary ? DARK : CREAM);

                g.dispose();
            }
        };

        submit.setFont(new Font("SansSerif", Font.BOLD, 15));
        submit.setOpaque(false);
        submit.setContentAreaFilled(false);
        submit.setBorderPainted(false);
        submit.setFocusPainted(false);
        submit.setRolloverEnabled(true);
        submit.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return submit;
    }

    private static Graphics2D prepare(Graphics graphics) {

        Graphics2D g = (Graphics2D) graphics.create();

        g.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
        );

        g.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON
        );

        return g;
    }

    private static JLabel label(
            String text,
            int size,
            Color color,
            int style,
            String font) {

        JLabel label = new JLabel(text, SwingConstants.CENTER);

        label.setFont(new Font(font, style, size));
        label.setForeground(color);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);

        return label;
    }

    private static JComponent divider() {

        JComponent component = new JComponent() {

            @Override
            protected void paintComponent(Graphics graphics) {

                Graphics2D g = prepare(graphics);

                int w = getWidth();
                int y = getHeight() / 2;

                g.setPaint(new GradientPaint(
        0f, y, new Color(215, 178, 112, 20),
        w / 2f, y, GOLD, true
));

                g.drawLine(0, y, w, y);

                g.dispose();
            }
        };

        component.setPreferredSize(new Dimension(170, 2));
        component.setMaximumSize(new Dimension(170, 2));
        component.setAlignmentX(Component.CENTER_ALIGNMENT);

        return component;
    }
}
