
package View;

import Model.BoardGeometry;
import Model.DiceRoll;
import Model.GameplayEvent;
import Model.GridPoint;
import Model.Piece;
import Model.Player;
import Model.PlayerColor;
import Model.Question;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public final class GameScreen extends JPanel {
    public enum SquareEffect { RING, SPARKS, SHIELD, CROWN }

    public enum CelebrationMode {
        FULL(true, true, true, true), WINNER(true, false, false, false),
        CONFETTI(false, true, false, false), FIREWORKS(false, false, true, false),
        AUDIO_ONLY(false, false, false, true);

        final boolean winner;
        final boolean confetti;
        final boolean fireworks;
        final boolean audio;

        CelebrationMode(boolean winner, boolean confetti, boolean fireworks, boolean audio) {
            this.winner = winner;
            this.confetti = confetti;
            this.fireworks = fireworks;
            this.audio = audio;
        }
    }

    private static final Color DARK = new Color(23, 9, 39);
    private static final Color PURPLE = new Color(57, 20, 76);
    private static final Color GOLD = new Color(245, 190, 92);
    private static final Color LIGHT_GOLD = new Color(255, 226, 158);
    private static final Color SOFT = new Color(225, 205, 230);

    private final BoardPanel board;
    private final JPanel side = new RoyalSidePanel();
    private final JPanel diceRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
    private final JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
    private final EffectSettings settings;
    private final AudioManager audio;
    private final EffectControls effectControls;
    private final EffectsTimeline timeline = new EffectsTimeline();
    private final GameFeedback feedback = new GameFeedback();
    private final GameOpeningOverlay openingOverlay = new GameOpeningOverlay();
    private double openingProgress = 1.0;
    private boolean rollRequestedEnabled = true;
    private final Timer cosmetics = new Timer(32, event -> updateEffects());

    private final JLabel turnLabel = new JLabel("Turn 1");
    private final JLabel playerLabel = new JLabel("Player 1");
    private final JLabel portrait = new JLabel() {
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = quality(graphics);
            g.clip(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 24, 24));
            super.paintComponent(g);
            g.dispose();
        }
    };
    private final JLabel playerColor = new JLabel("", SwingConstants.CENTER) {
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = quality(graphics);
            g.setColor(getBackground());
            g.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g.dispose();
            super.paintComponent(graphics);
        }
    };
    private final JPanel playerCard = new JPanel(new BorderLayout(14, 0)) {
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = quality(graphics);
            g.setPaint(new GradientPaint(0, 0, new Color(73, 23, 76), getWidth(), getHeight(), DARK));
            g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 18, 18);
            g.setColor(LIGHT_GOLD);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 18, 18);
            g.dispose();
        }
    };
    private final DiceDisplay regularDice = new DiceDisplay("Regular Dice");
    private final DiceDisplay multiplierDice;
    private final JLabel movementResult = caption(" ");
    private final JLabel timeLabel = new JLabel("00:00");
    private final JTextArea message = new JTextArea("Roll the dice.");

    private final JButton rollButton = new RoyalButton("⚄  Roll Dice", true);
    private final JButton leaveButton = new RoyalButton("Back to Home", false);

    private final Timer clock;
    private final long startedAt = System.currentTimeMillis();
    private long elapsedSeconds;
    private final JLabel historySaveFailure = caption("This game could not be saved to history.");
    private final JLabel historySaving = caption("Saving game…");
    private final RoyalDialogSupport.KeyboardHandoff royalKeyboard = new RoyalDialogSupport.KeyboardHandoff();
    private boolean savingHistory;
    private boolean rematchRequested;
    private JButton rematchButton;

    private Player displayedPlayer;
    private boolean finished;
    private boolean timeFrozen;
    private boolean presentationStarted;
    private boolean presentationDeactivated;
    private boolean tweening;
    private long playerPulse;
    private long sixGlow;
    private Runnable onRoll = () -> {};
    private Runnable onLeave = () -> {};
    private Runnable onRematch;
    private Runnable onDeactivated = () -> {};
    private ResultsOverlay resultsOverlay;

    private record ResultsOverlay(JLabel emblem, JLabel winner, String name, JViewport rankings, JButton home,
                                  CelebrationMode mode) { }

    public GameScreen(List<Player> players) {
        this(players, BoardGeometry.easy());
    }

    public GameScreen(List<Player> players, BoardGeometry boardGeometry) {
        this(players, boardGeometry, new EffectSettings(), null);
    }

    public GameScreen(List<Player> players, BoardGeometry boardGeometry, EffectSettings settings, AudioManager audio) {
        historySaveFailure.setVisible(false);
        historySaving.setVisible(false);
        this.settings = settings;
        this.audio = audio;
        board = new BoardPanel(boardGeometry);
        board.setPreferences(settings.get());
        effectControls = new EffectControls(settings, this::applySettings);
        String multiplierName = boardGeometry.getDifficulty().getMultiplierDieName();
        multiplierDice = multiplierName == null ? null : new DiceDisplay(multiplierName);
        setLayout(new BorderLayout());
        setOpaque(false);
        setBorder(new EmptyBorder(15, 15, 15, 15));

        board.setPlayers(players);

        JPanel boardArea = new JPanel(new GridBagLayout());
        boardArea.setOpaque(false);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 1;
        gbc.weighty = 1;
        gbc.fill = GridBagConstraints.BOTH;
        boardArea.add(board, gbc);

        // Royal right panel.
        side.setOpaque(false);
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBorder(new EmptyBorder(12, 25, 15, 25));
        side.setPreferredSize(new Dimension(390, 0));

        JComponent emblem = createEmblem();
        emblem.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel mode = new JLabel(boardGeometry.getDifficulty().getDisplayName().toUpperCase(Locale.ROOT) + " GAME");
        mode.setFont(new Font("Serif", Font.BOLD, 19));
        mode.setForeground(LIGHT_GOLD);
        center(mode);

        JLabel elapsedCaption = caption("Elapsed Time");

        fixed(playerCard, 310, 108);
        playerCard.setOpaque(false);
        playerCard.setBorder(new EmptyBorder(6, 8, 6, 12));
        playerCard.add(portrait, BorderLayout.WEST);

        JPanel identity = new JPanel(new BorderLayout());
        identity.setOpaque(false);
        identity.setBorder(new EmptyBorder(6, 0, 6, 0));
        JLabel heading = new JLabel("NOW PLAYING");
        heading.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        heading.setForeground(GOLD);
        identity.add(heading, BorderLayout.NORTH);
        playerLabel.setForeground(Color.WHITE);
        playerLabel.putClientProperty("html.disable", true);
        identity.add(playerLabel, BorderLayout.CENTER);

        JPanel details = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        details.setOpaque(false);
        playerColor.setPreferredSize(new Dimension(72, 23));
        playerColor.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        turnLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        turnLabel.setForeground(LIGHT_GOLD);
        details.add(playerColor);
        details.add(Box.createHorizontalStrut(12));
        details.add(turnLabel);
        identity.add(details, BorderLayout.SOUTH);
        playerCard.add(identity, BorderLayout.CENTER);

        diceRow.setOpaque(false);
        diceRow.add(regularDice);
        if (multiplierDice != null) {
            diceRow.add(multiplierDice);
        }
        diceRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        diceRow.setMaximumSize(diceRow.getPreferredSize());
        movementResult.setForeground(LIGHT_GOLD);
        fixed(movementResult, 290, 20);

        // Timer with a fine ornamental divider, not a rectangle.
        timeLabel.setFont(new Font("Monospaced", Font.BOLD, 29));
        timeLabel.setForeground(LIGHT_GOLD);

        JLabel clockIcon = new JLabel("◷");
        clockIcon.setFont(new Font("Serif", Font.BOLD, 27));
        clockIcon.setForeground(GOLD);

        JPanel timerRow = new JPanel(
                new FlowLayout(FlowLayout.CENTER, 9, 3));
        timerRow.setOpaque(false);
        timerRow.add(clockIcon);
        timerRow.add(timeLabel);

        JPanel timerDecoration = decoratedRow(timerRow, 265, 48);

        // Action button.
        rollButton.setFont(new Font("SansSerif", Font.BOLD, 19));
        fixed(rollButton, 305, 52);
        rollButton.addActionListener(e -> {
            if (openingProgress >= 1.0) {
                onRoll.run();
    }
});
        message.setEditable(false);
        message.setOpaque(false);
        message.setLineWrap(true);
        message.setWrapStyleWord(true);
        message.setFont(new Font("SansSerif", Font.PLAIN, 13));
        message.setForeground(SOFT);
        message.setRows(2);
        fixed(message, 290, 34);
        message.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Compact, predictable layout: no vertical glue between controls.
        // This keeps every action inside the royal frame at normal window sizes.
        side.add(emblem);
        side.add(Box.createVerticalStrut(3));
        side.add(royalTitle(mode, 285, 38));
        side.add(Box.createVerticalStrut(3));
        side.add(ornament(220, 12));
        side.add(Box.createVerticalStrut(5));

        side.add(playerCard);
        side.add(Box.createVerticalStrut(6));

        side.add(diceRow);
        if (multiplierDice != null) {
            side.add(Box.createVerticalStrut(4));
            side.add(movementResult);
        }
        side.add(Box.createVerticalStrut(6));

        side.add(elapsedCaption);
        side.add(Box.createVerticalStrut(3));
        side.add(timerDecoration);
        side.add(Box.createVerticalStrut(7));

        side.add(rollButton);
        side.add(Box.createVerticalStrut(4));
        side.add(message);

        // Small royal back button, positioned at the upper-left of the game area.
        // Its custom icon is painted in Java, so no extra image file is needed.
        leaveButton.setFont(new Font("SansSerif", Font.BOLD, 11));
        leaveButton.setIcon(new CurvedBackIcon());
        leaveButton.setIconTextGap(5);
        leaveButton.setPreferredSize(new Dimension(148, 34));
        leaveButton.addActionListener(e -> onLeave.run());

        // Keep the right panel dedicated to game information.
        side.add(Box.createVerticalGlue());
        side.add(Box.createVerticalStrut(10));

        backRow.setOpaque(false);
        backRow.add(leaveButton);
        backRow.add(effectControls);

        JPanel boardWithBack = new JPanel(new BorderLayout());
        boardWithBack.setOpaque(false);
        boardWithBack.add(backRow, BorderLayout.NORTH);
        boardWithBack.add(boardArea, BorderLayout.CENTER);

        JPanel mainArea = new JPanel(new BorderLayout(12, 0));
        mainArea.setOpaque(false);
        mainArea.add(boardWithBack, BorderLayout.CENTER);
        mainArea.add(side, BorderLayout.EAST);
        add(mainArea, BorderLayout.CENTER);

        if (players != null && !players.isEmpty()) {
            setCurrentPlayer(players.get(0));
        }

        clock = new Timer(1000, e -> updateClock());
        clock.setInitialDelay(0);
        clock.start();
    }

    /** Embed the live match controls in a guided sidebar without a second clock or exit button. */
    void installGuide(JPanel guide, JPanel controls) {
        freezeTime();
        backRow.removeAll();
        backRow.setVisible(false);
        side.removeAll();
        side.setLayout(new BorderLayout(0, 12));
        side.setBorder(new EmptyBorder(32, 29, 30, 29));
        side.add(playerCard, BorderLayout.NORTH);
        side.add(guide, BorderLayout.CENTER);
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.add(diceRow);
        if (multiplierDice != null) controls.add(movementResult);
        controls.add(Box.createVerticalStrut(14));
        controls.add(rollButton);
        side.add(controls, BorderLayout.SOUTH);
    }

    BoardPanel board() { return board; }
    JButton rollControl() { return rollButton; }

    private static final class DiceDisplay extends JPanel {
        private final String name;
        private final JLabel label;
        private final DiceFacePanel face = new DiceFacePanel();

        private DiceDisplay(String name) {
            this.name = name;
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));

            label = caption(name);
            label.setForeground(LIGHT_GOLD);
            label.setFont(new Font("SansSerif", Font.BOLD, 14));
            label.setLabelFor(face);
            add(label);
            add(Box.createVerticalStrut(4));

            JPanel frame = new JPanel(new BorderLayout()) {
                @Override
                protected void paintComponent(Graphics graphics) {
                    Graphics2D g = quality(graphics);
                    int w = getWidth();
                    int h = getHeight();

                    g.setPaint(new GradientPaint(
                            0, 0, LIGHT_GOLD,
                            0, h, new Color(170, 105, 34)));
                    g.fillRoundRect(0, 0, w, h, 23, 23);
                    g.setColor(new Color(255, 221, 130, 90));
                    g.setStroke(new BasicStroke(2.0f));
                    g.drawRoundRect(1, 1, w - 3, h - 3, 23, 23);

                    g.setColor(new Color(38, 14, 56));
                    g.fillRoundRect(4, 4, w - 8, h - 8, 18, 18);
                    g.dispose();
                }
            };
            frame.setOpaque(false);
            frame.setBorder(new EmptyBorder(8, 8, 8, 8));
            frame.add(face, BorderLayout.CENTER);
            fixed(frame, 104, 104);
            add(frame);
            fixed(this, 132, label.getPreferredSize().height + 4 + frame.getPreferredSize().height);
            setValue(0);
        }

        private void setValue(int value) {
            setValue(value, name);
        }

        private void setValue(int value, String displayName) {
            face.setPose(0, 0);
            face.setValue(value);
            String text = value == 0 ? displayName : displayName + ": " + value;
            label.setText(text);
            face.getAccessibleContext().setAccessibleName(text);
        }

        private void animate(int faceValue, double tilt, double lift) {
            face.setValue(faceValue);
            face.setPose(tilt, lift);
        }
    }

    private JComponent createEmblem() {
        final BufferedImage original;
        BufferedImage loaded = null;
        try {
            URL url = GameScreen.class.getResource("/team_rabbit_royal.png");
            if (url != null) loaded = javax.imageio.ImageIO.read(url);
        } catch (java.io.IOException ex) {
            System.err.println("Could not load royal logo: " + ex.getMessage());
        }
        original = loaded;

        JComponent emblem = new JComponent() {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY);
                if (original != null) {
                    double scale = Math.min((getWidth() - 4.0) / original.getWidth(),
                            (getHeight() - 4.0) / original.getHeight());
                    int w = (int) Math.round(original.getWidth() * scale);
                    int h = (int) Math.round(original.getHeight() * scale);
                    int x = (getWidth() - w) / 2;
                    int y = (getHeight() - h) / 2;
                    g.drawImage(original, x, y, w, h, null);
                } else {
                    g.setColor(LIGHT_GOLD);
                    g.setFont(new Font("Serif", Font.BOLD, 22));
                    String title = "TEAM RABBIT";
                    FontMetrics fm = g.getFontMetrics();
                    g.drawString(title, (getWidth() - fm.stringWidth(title)) / 2,
                            getHeight() / 2);
                }
                g.dispose();
            }
        };
        emblem.setOpaque(false);
        fixed(emblem, 340, 142);
        return emblem;
    }

    // Fine golden lines and diamond ends.
    private static JComponent ornament(int width, int height) {
        JComponent decoration = new JComponent() {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = quality(graphics);
                int w = getWidth();
                int cy = getHeight() / 2;

                g.setColor(new Color(247, 192, 91, 175));
                g.setStroke(new BasicStroke(1.1f));
                g.drawLine(15, cy, w / 2 - 17, cy);
                g.drawLine(w / 2 + 17, cy, w - 15, cy);

                drawDiamond(g, w / 2, cy, 6);
                drawDiamond(g, 10, cy, 3);
                drawDiamond(g, w - 10, cy, 3);
                g.dispose();
            }
        };
        fixed(decoration, width, height);
        return decoration;
    }

    private static JPanel decoratedRow(
            JComponent content, int width, int height) {

        JPanel panel = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = quality(graphics);
                int w = getWidth();
                int h = getHeight();

                g.setColor(new Color(245, 190, 92, 190));
                g.setStroke(new BasicStroke(1.3f));

                // Two fine curved lines instead of a box.
                QuadCurve2D upper = new QuadCurve2D.Double(
                        18, 3, w / 2.0, 1, w - 18, 3);
                QuadCurve2D lower = new QuadCurve2D.Double(
                        18, h - 3, w / 2.0, h - 1,
                        w - 18, h - 3);

                g.draw(upper);
                g.draw(lower);

                drawDiamond(g, 12, h / 2, 4);
                drawDiamond(g, w - 12, h / 2, 4);
                g.dispose();
            }
        };
        panel.setOpaque(false);
        panel.add(content, BorderLayout.CENTER);
        fixed(panel, width, height);
        return panel;
    }

    private static void drawDiamond(
            Graphics2D g, int x, int y, int size) {
        Path2D p = new Path2D.Double();
        p.moveTo(x, y - size);
        p.lineTo(x + size, y);
        p.lineTo(x, y + size);
        p.lineTo(x - size, y);
        p.closePath();
        g.fill(p);
    }

    // Golden royal nameplate with pointed ornamental ends.
    private static JPanel royalTitle(JLabel title, int width, int height) {
        JPanel plate = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = quality(graphics);
                int w = getWidth(), h = getHeight();
                Path2D shape = new Path2D.Double();
                shape.moveTo(24, 3);
                shape.lineTo(w - 24, 3);
                shape.quadTo(w - 7, h / 2.0, w - 24, h - 3);
                shape.lineTo(24, h - 3);
                shape.quadTo(7, h / 2.0, 24, 3);
                shape.closePath();
                g.setPaint(new GradientPaint(0, 0, new Color(255, 236, 172),
                        0, h, new Color(205, 130, 35)));
                g.fill(shape);
                g.setColor(new Color(255, 238, 172));
                g.setStroke(new BasicStroke(1.5f));
                g.draw(shape);
                g.setColor(new Color(112, 47, 63, 120));
                g.drawLine(35, h - 8, w - 35, h - 8);
                drawDiamond(g, 11, h / 2, 5);
                drawDiamond(g, w - 11, h / 2, 5);
                g.dispose();
            }
        };
        plate.setOpaque(false);
        title.setForeground(new Color(49, 18, 61));
        plate.add(title, BorderLayout.CENTER);
        fixed(plate, width, height);
        return plate;
    }

    private static final class RoyalSidePanel extends JPanel {
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = quality(graphics);
            int w = getWidth(), h = getHeight();
            g.setPaint(new GradientPaint(0, 0, new Color(69, 21, 86),
                    w, h, new Color(28, 8, 47)));
            g.fillRoundRect(3, 4, w - 6, h - 8, 43, 43);
            g.setStroke(new BasicStroke(3.2f));
            g.setColor(new Color(230, 158, 52));
            g.drawRoundRect(3, 4, w - 7, h - 9, 43, 43);
            g.setStroke(new BasicStroke(1.2f));
            g.setColor(new Color(255, 226, 144));
            g.drawRoundRect(8, 9, w - 17, h - 19, 39, 39);
            g.setColor(new Color(243, 186, 77, 115));
            g.drawRoundRect(16, 17, w - 33, h - 35, 30, 30);

            // Mirrored baroque scrollwork: top and bottom corners.
            for (int sx : new int[]{1, -1}) {
                for (int sy : new int[]{1, -1}) {
                    Graphics2D c = (Graphics2D) g.create();
                    c.translate(sx == 1 ? 0 : w, sy == 1 ? 0 : h);
                    c.scale(sx, sy);
                    c.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND,
                            BasicStroke.JOIN_ROUND));
                    c.setColor(new Color(255, 205, 100));
                    Path2D scroll = new Path2D.Double();
                    scroll.moveTo(24, 95);
                    scroll.curveTo(10, 73, 17, 39, 43, 25);
                    scroll.curveTo(62, 13, 84, 24, 83, 42);
                    scroll.curveTo(82, 58, 60, 60, 54, 47);
                    c.draw(scroll);
                    Path2D inner = new Path2D.Double();
                    inner.moveTo(27, 72);
                    inner.curveTo(23, 48, 40, 30, 59, 33);
                    inner.curveTo(69, 34, 72, 45, 64, 49);
                    c.draw(inner);
                    c.dispose();
                }
            }
            g.setColor(new Color(255, 214, 116));
            drawDiamond(g, w / 2, 7, 7);
            drawDiamond(g, w / 2, h - 7, 7);
            g.dispose();
        }
    }

    // Gold curved arrow, matching the royal theme.
    // A clearly readable left-pointing curved return arrow.
    private static final class CurvedBackIcon implements Icon {
        @Override public int getIconWidth() { return 25; }
        @Override public int getIconHeight() { return 20; }

        @Override
        public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = quality(graphics);
            g.translate(x, y);
            g.setColor(LIGHT_GOLD);
            g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));

            // The tail begins at the right, bends upward, and points LEFT.
            Path2D shaft = new Path2D.Double();
            shaft.moveTo(22, 16);
            shaft.curveTo(22, 5, 13, 5, 5, 10);
            g.draw(shaft);

            // Distinct arrowhead at the leftmost end.
            Path2D head = new Path2D.Double();
            head.moveTo(11, 3);
            head.lineTo(4, 10);
            head.lineTo(12, 14);
            g.draw(head);
            g.dispose();
        }
    }

    private static final class RematchIcon implements Icon {
        @Override public int getIconWidth() { return 18; }
        @Override public int getIconHeight() { return 18; }

        @Override
        public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = quality(graphics);
            g.translate(x, y);
            g.setColor(c.getForeground());
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawArc(2, 2, 14, 14, -25, -290);
            g.drawLine(14, 4, 10, 4);
            g.drawLine(14, 4, 14, 1);
            g.dispose();
        }
    }

    static final class RoyalButton extends JButton {
        private final boolean primary;

        RoyalButton(String text, boolean primary) {
            super(text);
            this.primary = primary;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(
                    Cursor.HAND_CURSOR));
            setForeground(primary ? DARK : LIGHT_GOLD);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = quality(graphics);
            int w = getWidth();
            int h = getHeight();

            Color top = primary
                    ? new Color(255, 230, 156)
                    : new Color(80, 32, 99);
            Color bottom = primary
                    ? new Color(222, 154, 48)
                    : new Color(37, 13, 59);

            if (!isEnabled()) {
                top = new Color(130, 112, 135);
                bottom = new Color(83, 68, 93);
            } else if (getModel().isPressed()) {
                Color tmp = top;
                top = bottom;
                bottom = tmp;
            }

            g.setPaint(new GradientPaint(
                    0, 0, top, 0, h, bottom));
            g.fillRoundRect(7, 3, w - 14, h - 6, h, h);

            g.setColor(GOLD);
            g.setStroke(new BasicStroke(1.6f));
            g.drawRoundRect(7, 3, w - 15, h - 7, h, h);

            if (primary) {
                drawDiamond(g, 7, h / 2, 5);
                drawDiamond(g, w - 7, h / 2, 5);
            }

            RoyalDialogSupport.focusRing(g, this, primary ? DARK : LIGHT_GOLD);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static Graphics2D quality(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }

    private static JLabel caption(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("SansSerif", Font.PLAIN, 14));
        label.setForeground(SOFT);
        center(label);
        return label;
    }

    private static void center(JLabel label) {
        label.setHorizontalAlignment(SwingConstants.CENTER);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
    }

    private static void fixed(
            JComponent component, int width, int height) {
        Dimension size = new Dimension(width, height);
        component.setPreferredSize(size);
        component.setMinimumSize(size);
        component.setMaximumSize(size);
        component.setAlignmentX(Component.CENTER_ALIGNMENT);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = quality(graphics);
        int w = getWidth();
        int h = getHeight();

        g.setPaint(new GradientPaint(
                0, 0, DARK,
                w, h, PURPLE));
        g.fillRect(0, 0, w, h);

        // Subtle golden waves.
        g.setColor(new Color(232, 171, 80, 75));
        g.setStroke(new BasicStroke(1.3f));
        g.drawArc(-230, -180, 800, 380, 190, 150);
        g.drawArc(-200, -160, 830, 380, 190, 150);
        g.drawArc(-250, h - 150, 760, 350, 45, 130);

        g.dispose();
    }

    @Override
    protected void paintChildren(Graphics graphics) {
        if (finished) {
            paintResults(graphics);
            return;
        }
        super.paintChildren(graphics);
        Graphics2D g = quality(graphics);
        boolean reduced = settings.get().reducedMotion();
        if (effectControls.getParent() != null) {
            Point anchor = SwingUtilities.convertPoint(effectControls, effectControls.getWidth() + 12, -2, this);
            int right = SwingUtilities.convertPoint(board, board.getWidth(), 0, this).x;
            feedback.paintNotice(g, new Rectangle(anchor.x, anchor.y, right - anchor.x - 10,
                    effectControls.getHeight() + 4), reduced);
            Point turnNotice = SwingUtilities.convertPoint(message, 0, message.getHeight() + 6, this);
            int available = getHeight() - turnNotice.y - getInsets().bottom - 10;
            feedback.paintTurn(g, new Rectangle(turnNotice.x, turnNotice.y, message.getWidth(), Math.min(27, available)), reduced);
            paintIndicator(g, playerCard, playerPulse, 1_150_000_000L, 3, reduced);
            paintIndicator(g, regularDice.face, sixGlow, 700_000_000L, 2, reduced);
        }
        if (openingProgress < 1.0) {
        Rectangle openingArea = SwingUtilities.convertRectangle(
                board.getParent(), board.getBounds(), this);

        openingOverlay.paint(g, openingArea, openingProgress, reduced);
    }
        g.dispose();
    }

    private void paintResults(Graphics graphics) {
        VictoryCelebration celebration = feedback.celebration();
        if (celebration == null || resultsOverlay == null || resultsOverlay.emblem().getWidth() == 0) {
            super.paintChildren(graphics);
            return;
        }
        long now = System.nanoTime();
        boolean reduced = settings.get().reducedMotion();
        CelebrationMode mode = resultsOverlay.mode();
        Graphics2D g = quality(graphics);
        VictoryCelebration.WinnerName winner = winnerName(resultsOverlay);
        if (mode.winner) celebration.paintWinnerGlow(g, winner, reduced, now);
        super.paintChildren(graphics);

        Rectangle emblem = resultBounds(resultsOverlay.emblem());
        Rectangle home = resultBounds(resultsOverlay.home());
        int protectedWidth = Math.min(480, getWidth());
        int contentTop = Math.max(0, emblem.y - 65);
        Rectangle content = new Rectangle((getWidth() - protectedWidth) / 2, contentTop, protectedWidth,
                home.y + home.height + 15 - contentTop);
        celebration.paint(g, new Rectangle(0, 0, getWidth(), getHeight()), content, emblem, winner, reduced, now, mode);
        g.dispose();
    }

    private VictoryCelebration.WinnerName winnerName(ResultsOverlay results) {
        JLabel row = results.winner();
        FontMetrics font = row.getFontMetrics(row.getFont());
        Rectangle text = new Rectangle();
        SwingUtilities.layoutCompoundLabel(row, font, row.getText(), null, row.getVerticalAlignment(),
                row.getHorizontalAlignment(), row.getVerticalTextPosition(), row.getHorizontalTextPosition(),
                SwingUtilities.calculateInnerArea(row, null), new Rectangle(), text, row.getIconTextGap());
        Point origin = SwingUtilities.convertPoint(row, text.x + font.stringWidth("1.  "), text.y, this);
        Rectangle viewport = resultBounds(results.rankings());
        Rectangle name = new Rectangle(origin.x, origin.y, font.stringWidth(results.name()), text.height);
        return new VictoryCelebration.WinnerName(results.name(), row.getFont(), origin.x, origin.y + font.getAscent(),
                viewport.intersection(name), viewport);
    }

    private Rectangle resultBounds(JComponent component) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), this);
    }

    private void paintIndicator(Graphics2D g, JComponent component, long start, long duration, int padding, boolean reduced) {
        double age = (System.nanoTime() - start) / (double) duration;
        if (start == 0 || age >= 1 || component.getParent() == null) return;
        double intensity = reduced ? .65 : (1 - age) * (.65 + .35 * Math.cos(age * Math.PI * 3));
        Point origin = SwingUtilities.convertPoint(component, 0, 0, this);
        g.setColor(BoardEffects.withAlpha(BoardEffects.GOLD, (int) (235 * intensity)));
        g.setStroke(new BasicStroke(2.2f));
        g.draw(BoardEffects.outline(origin.x - padding, origin.y - padding, component.getWidth() + padding * 2,
                component.getHeight() + padding * 2, 12));
    }

    // Public API: preserved for the existing controller.

    public void setTurnNumber(int turnNumber) {
        turnLabel.setText("Turn " + turnNumber);
    }

    public void setCurrentPlayer(Player player) {
        if (player == null) return;

        if (displayedPlayer != player) {
            setDiceRoll(null);
            displayedPlayer = player;
            portrait.setIcon(RabbitIcons.icon(player.getAvatar(), 96));
            portrait.getAccessibleContext().setAccessibleName(player.getAvatar().name());
            board.activateCastle(player.getColor());
        }

        PlayerColor color = player.getColor();
        playerColor.setBackground(new Color(color.getRed(), color.getGreen(), color.getBlue()));
        playerColor.setForeground(color == PlayerColor.YELLOW ? DARK : Color.WHITE);
        playerColor.setText(color.getDisplayName());
        playerLabel.setText(player.getName());
        playerLabel.setToolTipText(player.getName());
        Font font = new Font(Font.SANS_SERIF, Font.BOLD, 27);
        int available = playerCard.getPreferredSize().width - playerCard.getInsets().left - playerCard.getInsets().right;
        available -= portrait.getPreferredSize().width + ((BorderLayout) playerCard.getLayout()).getHgap();
        int width = playerLabel.getFontMetrics(font).stringWidth(player.getName());
        if (width > available) font = font.deriveFont(Math.max(15f, font.getSize2D() * available / width));
        playerLabel.setFont(font);
    }

    public void setDiceRoll(DiceRoll roll) {
        setDiceRoll(roll, null);
    }

    public void setDiceRoll(DiceRoll roll, String multiplierName) {
        regularDice.setValue(roll == null ? 0 : roll.regularValue());
        if (multiplierDice != null) {
            int multiplierValue = roll == null ? 0 : roll.multiplierValue();
            if (multiplierName == null) {
                multiplierDice.setValue(multiplierValue);
            } else {
                multiplierDice.setValue(multiplierValue, multiplierName);
            }
            if (roll == null || !roll.hasMultiplier()) {
                movementResult.setText(" ");
            } else {
                movementResult.setText("Shared: %d × (%d − 1) = %d  |  Home: %d".formatted(
                        roll.regularValue(), roll.multiplierValue(), roll.movementSteps(), roll.regularValue()));
            }
        }
    }

    public int askQuestion(Question question, Player respondent) {
        PlayerColor color = respondent.getColor();
        return RoyalQuestionDialog.show(this, question, respondent.getName(),
                new Color(color.getRed(), color.getGreen(), color.getBlue()));
    }

    RoyalDialogSupport.KeyboardHandoff royalKeyboardHandoff() {
        return royalKeyboard;
    }

    public void setMessage(String text) {
        message.setText(text == null ? " " : text);
    }

    public void setRollEnabled(boolean enabled) {
    rollRequestedEnabled = enabled;
    rollButton.setEnabled(enabled && openingProgress >= 1.0);
}

    public void setHighlights(List<Piece> pieces) {
        board.setHighlights(pieces);
        startCosmetics();
    }

    public void setLegalPaths(Map<Piece, List<GridPoint>> paths) {
        board.setPaths(paths);
    }

    public void refreshBoard() {
        board.repaint();
    }

    public void setOnRoll(Runnable onRoll) {
        this.onRoll = onRoll == null ? () -> {} : onRoll;
    }

    public void setOnPieceSelected(Consumer<Piece> onPieceSelected) {
    board.setOnPieceSelected(piece -> {
        if (openingProgress >= 1.0) {
            onPieceSelected.accept(piece);
        }
    });
}

    public void setOnLeave(Runnable onLeave) {
        this.onLeave = onLeave == null ? () -> {} : onLeave;
    }

    public void setOnRematch(Runnable onRematch) {
        this.onRematch = onRematch;
    }

    public void setOnDeactivated(Runnable onDeactivated) {
        this.onDeactivated = onDeactivated;
    }

    public void startMatchPresentation() {
        startMatchPresentation(true);
    }

    public void startMatchPresentation(boolean playStartCue) {
    boolean firstStart = !presentationStarted;
    presentationStarted = true;

    if (audio != null) audio.startMatch();
    if (playStartCue) sound(AudioManager.Sound.START);

    if (firstStart && playStartCue && isShowing()
        && !finished && !presentationDeactivated
        && !settings.get().reducedMotion()) {
        openingProgress = 0.0;
        rollButton.setEnabled(false);

        timeline.play(scaled(1300), progress -> {
            openingProgress = progress;
            repaint();
        }, () -> {
            openingProgress = 1.0;
            setRollEnabled(rollRequestedEnabled);
            repaint();
        });
    }
}

    public void sound(AudioManager.Sound sound) {
        if (audio != null && isShowing()) audio.play(sound);
    }

    public void showRoyalEvent(GameplayEvent.Cue cue) {
        RoyalEventDialog.show(this, cue, settings, audio);
    }

    public void announceTurn(Player player) {
        playerPulse = System.nanoTime();
        if (isShowing()) {
            feedback.announceTurn(player.isComputer() ? player.getName() + " is playing" : "Your turn! " + player.getName());
            startCosmetics();
        }
    }

    public void notifyPlayer(String text, Color color) {
        if (!isShowing() || text.isEmpty()) return;
        feedback.notify(text, color);
        startCosmetics();
    }

    public void notifyAchievement(String text, Color color) {
        if (!isShowing()) return;
        feedback.prioritize(text, color);
        startCosmetics();
    }

    public void flashSquare(GridPoint square, Color color, SquareEffect effect, int milliseconds) {
        if (!isShowing()) return;
        board.flash(square, color, effect, milliseconds);
        startCosmetics();
    }

    public void playRoll(DiceRoll roll, String multiplierName, Runnable completion) {
        movementResult.setText(" ");
        if (multiplierDice != null && multiplierName != null) {
            multiplierDice.setValue(0, multiplierName);
        }
        boolean boost = "Boost".equals(multiplierName);
        boolean animated = motionEnabled();
        tweening = animated;
        timeline.play(animated ? scaled(620) : 0, progress -> {
            if (!animated || progress == 1) return;
            double strength = 1 - progress;
            int frame = (int) (progress * 12);
            double phase = progress * Math.PI * 8;
            regularDice.animate(1 + (frame * 5 + 2) % 6, Math.sin(phase) * strength * .145,
                    Math.abs(Math.sin(phase)) * strength * 4);
            if (multiplierDice != null && roll.hasMultiplier()) {
                multiplierDice.animate(1 + (frame * 5 + 1) % (boost ? 3 : 6), -Math.sin(phase) * strength * .13,
                        Math.abs(Math.sin(phase + .7)) * strength * 3.5);
            }
        }, () -> {
            tweening = false;
            setDiceRoll(roll, multiplierName);
            if (roll.regularValue() == 6) {
                sixGlow = System.nanoTime();
                startCosmetics();
            }
            completion.run();
        });
    }

    public void beginMovement() {
        board.beginSequence();
    }

    public void endMovement() {
        board.endSequence();
    }

    public void playMotion(GameplayEvent.Motion motion, Consumer<GridPoint> onStep, Runnable completion) {
        List<GridPoint> path = motion.path();
        int steps = path.size() - 1;
        boolean walking = motion.travel() == GameplayEvent.Travel.ROUTE;
        int milliseconds = walking ? steps * Math.max(72, Math.min(148, 2050 / steps)) : 340;
        if (!motionEnabled()) {
            GridPoint destination = path.get(steps);
            board.arrive(motion.piece(), destination);
            if (walking) onStep.accept(destination);
            completion.run();
            return;
        }
        int[] arrived = {0};
        tweening = true;
        timeline.play(scaled(milliseconds), progress -> {
            double travel = progress * steps;
            int completed = Math.min(steps, (int) travel);
            while (arrived[0] < completed) {
                GridPoint entered = path.get(++arrived[0]);
                board.arrive(motion.piece(), entered);
                if (walking && (!settings.get().reducedMotion() || arrived[0] == steps)) onStep.accept(entered);
            }
            if (completed < steps) {
                board.setPawnFrame(new BoardEffects.Pawn(motion.piece(), path.get(completed), path.get(completed + 1),
                        travel - completed, !walking));
            }
        }, () -> {
            tweening = false;
            completion.run();
        });
    }

    public void waitForPresentation(int milliseconds, Runnable completion) {
        timeline.play(milliseconds, progress -> {}, completion);
    }

    public boolean motionEnabled() {
        return isShowing() && !settings.get().reducedMotion();
    }

    public int scaled(int milliseconds) {
        return milliseconds * 100 / settings.get().speed();
    }

    public void pausePresentation() {
        timeline.pause();
    }

    public void resumePresentation() {
        timeline.resume();
    }

    public void freezeTime() {
        if (timeFrozen) return;
        updateClock();
        timeFrozen = true;
        clock.stop();
    }

    public long getElapsedSeconds() {
        return elapsedSeconds;
    }

    public void showHistorySaveFailure() {
        if (presentationDeactivated) return;
        historySaveFailure.setVisible(true);
    }

    public void setHistorySaving(boolean saving) {
        if (presentationDeactivated) return;
        savingHistory = saving;
        historySaving.setVisible(saving);
        if (rematchButton != null) {
            rematchButton.setEnabled(!saving && !rematchRequested);
        }
    }

    private void applySettings() {
        board.setPreferences(settings.get());
        if (audio != null) audio.settingsChanged();
        if (tweening && settings.get().reducedMotion()) {
            SwingUtilities.invokeLater(() -> {
                if (!presentationDeactivated && tweening && settings.get().reducedMotion()) timeline.finish();
            });
        }
        startCosmetics();
    }

    private void startCosmetics() {
        if (isShowing() && !cosmetics.isRunning()) cosmetics.start();
    }

    private void updateEffects() {
        long now = System.nanoTime();
        boolean boardNeedsUpdate = !finished && board.tick(now);
        boolean overlayNeedsUpdate = feedback.tick(now);
        if (playerPulse != 0 || sixGlow != 0) {
            overlayNeedsUpdate = true;
            if (now - playerPulse >= 1_150_000_000L) playerPulse = 0;
            if (now - sixGlow >= 700_000_000L) sixGlow = 0;
        }
        if (overlayNeedsUpdate) repaint();
        if (!boardNeedsUpdate && !overlayNeedsUpdate) cosmetics.stop();
    }

    private void deactivatePresentation() {
        if (presentationDeactivated) return;
        presentationDeactivated = true;
        royalKeyboard.close();
        timeline.cancel();
        openingProgress = 1.0;
        cosmetics.stop();
        board.cancelEffects();
        feedback.clear();
        resultsOverlay = null;
        playerPulse = 0;
        sixGlow = 0;
        if (audio != null) audio.leaveMatch();
        onDeactivated.run();
    }

    public void showResults(List<Player> rankings) {
        freezeTime();
        showResults(rankings, timeLabel.getText(), CelebrationMode.FULL);
    }

    public void showResults(List<Player> rankings, long elapsedSeconds, CelebrationMode mode) {
        showResults(rankings, formatElapsed(elapsedSeconds), mode);
    }

    private void showResults(List<Player> rankings, String elapsedTime, CelebrationMode mode) {
        if (finished || presentationDeactivated) return;
        finished = true;
        royalKeyboard.close();
        freezeTime();
        setRollEnabled(false);
        setHighlights(List.of());
        board.setOnPieceSelected(piece -> {});

        JPanel results = new JPanel();
        results.setOpaque(false);
        results.setLayout(new BoxLayout(results, BoxLayout.Y_AXIS));
        JLabel rabbit = RoyalLeaveDialog.createRabbitLabel();
        fixed(rabbit, 140, 140);
        results.add(rabbit);
        results.add(Box.createVerticalStrut(18));
        JLabel title = new JLabel("GAME COMPLETE");
        title.setFont(new Font("Serif", Font.BOLD, 43));
        title.setForeground(LIGHT_GOLD);
        center(title);
        results.add(title);
        results.add(Box.createVerticalStrut(18));
        JLabel elapsed = caption("Elapsed Time: " + elapsedTime);
        results.add(elapsed);
        results.add(Box.createVerticalStrut(24));

        JPanel rankingRows = new JPanel(new GridBagLayout());
        rankingRows.setOpaque(false);
        GridBagConstraints rowConstraints = new GridBagConstraints();
        rowConstraints.gridwidth = GridBagConstraints.REMAINDER;
        rowConstraints.anchor = GridBagConstraints.WEST;
        rowConstraints.insets = new Insets(0, 0, 16, 0);
        JLabel winnerRow = null;
        for (int index = 0; index < rankings.size(); index++) {
            Player player = rankings.get(index);
            JLabel row = new JLabel((index + 1) + ".  " + player.getName()
                    + "  (" + player.getColor().getDisplayName() + ")"
                    + (player.isFinished() ? " — Finished" : " — Remaining player"));
            row.setIcon(RabbitIcons.icon(player.getAvatar(), 30));
            row.setFont(new Font("SansSerif", Font.BOLD, 21));
            row.setForeground(index == 0 ? LIGHT_GOLD : SOFT);
            if (index == 0) winnerRow = row;
            rankingRows.add(row, rowConstraints);
        }

        JScrollPane rankingScroll = new JScrollPane(rankingRows,
                JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        rankingScroll.setBorder(null);
        rankingScroll.setOpaque(false);
        rankingScroll.getViewport().setOpaque(false);
        rankingScroll.setAlignmentX(Component.CENTER_ALIGNMENT);
        Dimension rankingSize = rankingScroll.getPreferredSize();
        // Reserve space so a scrollbar never covers a ranking row.
        rankingSize.height += rankingScroll.getHorizontalScrollBar().getPreferredSize().height;
        rankingScroll.setPreferredSize(rankingSize);
        rankingScroll.setMinimumSize(new Dimension(0, rankingSize.height));
        rankingScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, rankingSize.height));
        results.add(rankingScroll);

        JButton home = new RoyalButton("Back to Home", true);
        fixed(home, 260, 52);
        home.addActionListener(event -> onLeave.run());
        results.add(Box.createVerticalStrut(16));
        if (onRematch != null) {
            rematchButton = new RoyalButton("Rematch", true);
            Icon rematchIcon = new RematchIcon();
            rematchButton.setIcon(rematchIcon);
            rematchButton.setDisabledIcon(rematchIcon);
            rematchButton.setHorizontalTextPosition(SwingConstants.RIGHT);
            rematchButton.setIconTextGap(5);
            fixed(rematchButton, 176, 52);
            rematchButton.setEnabled(!savingHistory);
            rematchButton.addActionListener(event -> {
                if (savingHistory || rematchRequested || presentationDeactivated) return;
                rematchRequested = true;
                rematchButton.setEnabled(false);
                onRematch.run();
            });
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
            actions.setOpaque(false);
            fixed(actions, 472, 52);
            actions.add(home);
            actions.add(rematchButton);
            results.add(actions);
            results.add(historySaving);
        } else {
            results.add(home);
        }
        results.add(historySaveFailure);

        removeAll();
        setLayout(new GridBagLayout());
        GridBagConstraints resultsConstraints = new GridBagConstraints();
        resultsConstraints.weightx = 1;
        resultsConstraints.fill = GridBagConstraints.HORIZONTAL;
        add(results, resultsConstraints);
        feedback.clear();
        if (isShowing() && winnerRow != null && mode != CelebrationMode.AUDIO_ONLY) {
            Player winner = rankings.get(0);
            resultsOverlay = new ResultsOverlay(rabbit, winnerRow, winner.getName(), rankingScroll.getViewport(), home, mode);
            feedback.celebrate(System.nanoTime(), winner.getColor());
            if (!settings.get().reducedMotion()) cosmetics.setDelay(16);
            startCosmetics();
        }
        if (audio != null) audio.finishMatch(mode.audio);
        revalidate();
        repaint();
    }

    private void updateClock() {
        elapsedSeconds = Math.max(0,
                (System.currentTimeMillis() - startedAt) / 1000);
        timeLabel.setText(formatElapsed(elapsedSeconds));
    }

    private static String formatElapsed(long seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    @Override
    public void setVisible(boolean visible) {
        boolean deactivating = !visible && isVisible() && (presentationStarted || getParent() == null);
        super.setVisible(visible);
        if (clock != null) {
            if (visible && !finished && !timeFrozen) clock.start();
            else {
                clock.stop();
                if (deactivating) deactivatePresentation();
            }
        }
    }

    @Override
    public void removeNotify() {
        if (clock != null) {
            clock.stop();
            deactivatePresentation();
        }
        super.removeNotify();
    }
}
