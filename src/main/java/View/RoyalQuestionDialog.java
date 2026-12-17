
package View;

import Model.Question;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.Locale;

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

        Window owner = SwingUtilities.getWindowAncestor(parent);

        JDialog dialog = new JDialog(
                owner,
                "Royal Challenge",
                Dialog.ModalityType.APPLICATION_MODAL
        );

        dialog.setUndecorated(true);
        dialog.setBackground(new Color(0, 0, 0, 0));
        dialog.setDefaultCloseOperation(
                WindowConstants.DISPOSE_ON_CLOSE
        );

        int[] selected = {-1};
        int[] result = {-1};

        Rectangle bounds = owner != null
                ? owner.getGraphicsConfiguration().getBounds()
                : GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getMaximumWindowBounds();

        int width = Math.min(900, bounds.width - 70);
        int sidebarWidth = Math.min(250, width / 3);
        int answerWidth = width - sidebarWidth - 110;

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
        sidebar.setPreferredSize(new Dimension(sidebarWidth, 450));
        sidebar.setBorder(new EmptyBorder(24, 18, 22, 18));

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
                "CURRENT PLAYER",
                10, MUTED, Font.PLAIN, "SansSerif"
        ));

        sidebar.add(Box.createVerticalStrut(6));

        JLabel identity = label(playerName, 20, CREAM, Font.BOLD, "SansSerif");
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
        sidebar.add(identity);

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

        root.add(sidebar, BorderLayout.WEST);

        // RIGHT SIDE: Question and answers

        JPanel content = new JPanel();

        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(new EmptyBorder(24, 26, 24, 24));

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

        JTextArea prompt = new JTextArea(question.getPrompt());

prompt.setFont(new Font("SansSerif", Font.BOLD, 19));
prompt.setForeground(CREAM);

prompt.setOpaque(false);
prompt.setEditable(false);
prompt.setFocusable(false);

prompt.setLineWrap(true);
prompt.setWrapStyleWord(true);

prompt.setBorder(null);
prompt.setMargin(new Insets(0, 0, 0, 0));

prompt.setSize(
        new Dimension(Math.max(100, answerWidth - 40), Short.MAX_VALUE)
);

prompt.setPreferredSize(new Dimension(
        Math.max(100, answerWidth - 40),
        prompt.getPreferredSize().height
));

        questionCard.add(prompt, BorderLayout.CENTER);

        questionCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        questionCard.setMaximumSize(new Dimension(
                Integer.MAX_VALUE,
                questionCard.getPreferredSize().height
        ));

        content.add(questionCard);
        content.add(Box.createVerticalStrut(18));

        JButton submit = new JButton("Confirm Answer") {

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

                g.setColor(isEnabled() ? DARK : MUTED);

                FontMetrics fm = g.getFontMetrics();

                g.drawString(
                        getText(),
                        (w - fm.stringWidth(getText())) / 2,
                        (h - fm.getHeight()) / 2 + fm.getAscent()
                );

                if (hasFocus()) {
                    g.drawRoundRect(
                            5, 5, w - 11, h - 11, 10, 10
                    );
                }

                g.dispose();
            }
        };

        submit.setFont(new Font("SansSerif", Font.BOLD, 15));
        submit.setOpaque(false);
        submit.setContentAreaFilled(false);
        submit.setBorderPainted(false);
        submit.setFocusPainted(false);
        submit.setRolloverEnabled(true);
        submit.setEnabled(false);
        submit.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        ButtonGroup group = new ButtonGroup();

        for (int i = 0; i < question.getChoices().size(); i++) {

            final int index = i;
            final char letter = (char) ('A' + i);

            JToggleButton option = new JToggleButton(
                    html(question.getChoices().get(i), answerWidth - 55)
            ) {

                @Override
                protected void paintComponent(Graphics graphics) {

                    Graphics2D g = prepare(graphics);

                    int w = getWidth();
                    int h = getHeight();

                    Color top;
                    Color bottom;

                    if (isSelected()) {
                        top = new Color(106, 79, 48);
                        bottom = new Color(65, 44, 49);
                    } else if (getModel().isRollover()) {
                        top = new Color(84, 46, 105);
                        bottom = new Color(58, 28, 80);
                    } else {
                        top = new Color(61, 32, 81);
                        bottom = new Color(43, 21, 61);
                    }

                    g.setPaint(new GradientPaint(
                            0, 0, top, 0, h, bottom
                    ));

                    g.fillRoundRect(
                            1, 1, w - 2, h - 2, 16, 16
                    );

                    g.setColor(isSelected()
                            ? LIGHT_GOLD
                            : new Color(113, 80, 133));

                    g.setStroke(new BasicStroke(
                            isSelected() ? 1.4f : 0.8f
                    ));

                    g.drawRoundRect(
                            1, 1, w - 3, h - 3, 16, 16
                    );

                    int badgeY = (h - 34) / 2;

                    g.setPaint(new GradientPaint(
                            0, badgeY,
                            isSelected() ? LIGHT_GOLD : new Color(100, 62, 120),
                            0, badgeY + 34,
                            isSelected() ? GOLD : new Color(65, 34, 85)
                    ));

                    g.fillRoundRect(12, badgeY, 34, 34, 10, 10);

                    g.setColor(isSelected() ? DARK : LIGHT_GOLD);
                    g.setFont(new Font("SansSerif", Font.BOLD, 16));

                    String letterText = String.valueOf(letter);

                    g.drawString(
                            letterText,
                            29 - g.getFontMetrics()
                                    .stringWidth(letterText) / 2,
                            badgeY + 23
                    );

                    int cx = w - 22;
                    int cy = h / 2;

                    g.setColor(isSelected()
                            ? LIGHT_GOLD
                            : new Color(143, 115, 159));

                    g.drawOval(cx - 6, cy - 6, 12, 12);

                    if (isSelected()) {
                        g.fillOval(cx - 3, cy - 3, 6, 6);
                    }

                    if (hasFocus()) {

    g.setColor(new Color(255, 232, 181, 90));
    g.setStroke(new BasicStroke(0.7f));

    g.drawRoundRect(
            4, 4, w - 9, h - 9, 12, 12
    );
}

                    g.dispose();

                    // Native Swing button renders the answer text.
                    super.paintComponent(graphics);
                }
            };

            option.setFont(new Font("SansSerif", Font.PLAIN, 15));
            option.setForeground(CREAM);
            option.setHorizontalAlignment(SwingConstants.LEFT);

            option.setOpaque(false);
            option.setContentAreaFilled(false);
            option.setBorderPainted(false);
            option.setFocusPainted(false);
            option.setRolloverEnabled(true);

            option.setBorder(new EmptyBorder(12, 60, 12, 40));

            option.setCursor(
                    Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            );

            int height = Math.max(
                    58, option.getPreferredSize().height
            );

            option.setPreferredSize(new Dimension(
                    width - sidebarWidth - 70, height
            ));

            option.setMaximumSize(new Dimension(
                    Integer.MAX_VALUE, height
            ));

            option.setAlignmentX(Component.LEFT_ALIGNMENT);

            option.addActionListener(event -> {

                selected[0] = index;
                submit.setEnabled(true);
                content.repaint();
            });

            group.add(option);
            content.add(option);
            content.add(Box.createVerticalStrut(9));
        }

        content.add(Box.createVerticalStrut(8));

        submit.setAlignmentX(Component.LEFT_ALIGNMENT);

        submit.setPreferredSize(new Dimension(
                width - sidebarWidth - 70, 50
        ));

        submit.setMaximumSize(new Dimension(
                Integer.MAX_VALUE, 50
        ));

        submit.addActionListener(event -> {

            if (selected[0] >= 0) {
                result[0] = selected[0];
                dialog.dispose();
            }
        });

        content.add(submit);
        content.add(Box.createVerticalGlue());

        root.add(content, BorderLayout.CENTER);

        root.setPreferredSize(new Dimension(
                width,
                Math.max(480, root.getPreferredSize().height)
        ));

        dialog.setContentPane(root);
        dialog.getRootPane().setDefaultButton(submit);

        dialog.getRootPane().registerKeyboardAction(
                event -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );

        dialog.pack();

        if (dialog.getHeight() > bounds.height - 80) {

            JScrollPane scroll = new JScrollPane(root);

            scroll.setBorder(null);

            scroll.setHorizontalScrollBarPolicy(
                    JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
            );

            scroll.getViewport().setBackground(DARK);

            dialog.setContentPane(scroll);

            dialog.setSize(
                    Math.min(width + 18, bounds.width - 30),
                    bounds.height - 80
            );
        }

        dialog.setLocationRelativeTo(parent);
        RoyalEventDialog.showDimmed(parent, dialog);

        return result[0];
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

    private static String html(String text, int width) {

    String escaped = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");

    return "<html><table width='"
            + Math.max(100, width - 30)
            + "' cellspacing='0' cellpadding='0'>"
            + "<tr><td>"
            + escaped
            + "</td></tr></table></html>";
}
}
