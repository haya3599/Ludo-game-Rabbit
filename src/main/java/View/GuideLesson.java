package View;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

import static View.TutorialScreen.transparent;

/** A single scrolling surface for illustrations and optional rule details. */
final class GuideLesson extends JPanel implements Scrollable {
    private static final Color GOLD = new Color(255, 215, 138);
    private static final Color CREAM = new Color(255, 245, 226);
    private static final int GAP = 12;
    private static final int MIN_ROW = 178;
    private final JPanel[] tiles;
    private final JPanel example = new Surface();
    private final JEditorPane details = new JEditorPane();

    GuideLesson(GuideTopic topic) {
        super(null);
        setOpaque(false);
        GuideCard[] cards = GuideCard.forTopic(topic);
        tiles = new JPanel[cards.length];
        for (int i = 0; i < cards.length; i++) {
            tiles[i] = card(cards[i]);
            add(tiles[i]);
        }
        example.setLayout(new GridLayout(1, 1));
        if (topic == GuideTopic.LEVEL) {
            example.add(new Calculation(topic.example));
        } else {
            example.add(label("<html><center>" + topic.example + "</center></html>",
                    new Font(Font.SANS_SERIF, Font.BOLD, 15), GOLD));
        }
        add(example);
        details.setContentType("text/html");
        details.setEditable(false);
        details.setBackground(new Color(48, 24, 76));
        details.setBorder(new EmptyBorder(0, 22, 20, 22));
        details.setText(topic.html);
        details.setCaretPosition(0);
        details.getAccessibleContext().setAccessibleName(topic.title + " special rules and exceptions");
        details.setVisible(false);
        add(details);
    }

    void expand(boolean show) {
        details.setVisible(show);
        revalidate();
        SwingUtilities.invokeLater(() -> {
            if (getParent() instanceof JViewport viewport) {
                // The scrollbar changes the wrapping width. Measure the text at that width
                // before choosing whether the last card row still fits above the rules.
                if (show) {
                    details.setSize(viewport.getWidth(), viewport.getHeight());
                    viewport.setViewSize(getPreferredSize());
                    doLayout();
                }
                int bottom = Math.max(0, getHeight() - viewport.getHeight());
                viewport.setViewPosition(new Point(0, show ? Math.min(details.getY(), bottom) : 0));
            }
        });
    }

    private static JLabel label(String text, Font font, Color color) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(font);
        label.setForeground(color);
        return label;
    }

    private static JPanel card(GuideCard card) {
        JPanel tile = new Surface();
        tile.setLayout(new GridBagLayout());
        GridBagConstraints row = new GridBagConstraints();
        row.gridx = 0;
        row.insets = new Insets(2, 0, 2, 0);
        JLabel illustration = new JLabel(new GuideIllustration(card.art(), 142));
        illustration.getAccessibleContext().setAccessibleName(card.title());
        tile.add(illustration, row);
        tile.add(label(card.title(), new Font("Georgia", Font.BOLD, 19), GOLD), row);
        JLabel caption = label("<html><center style='width:200pt'>" + card.caption() + "</center></html>",
                new Font(Font.SANS_SERIF, Font.PLAIN, 15), CREAM);
        caption.setVerticalAlignment(SwingConstants.TOP);
        tile.add(caption, row);
        return tile;
    }

    private static final class Surface extends JPanel {
        Surface() { setOpaque(false); }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, new Color(78, 41, 114), getWidth(), getHeight(), new Color(44, 21, 69)));
            g.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 22, 22);
            g.setColor(new Color(166, 117, 120));
            g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 22, 22);
            g.dispose();
        }
    }

    private static final class Calculation extends JPanel {
        private static DiceFacePanel die(int value) {
            DiceFacePanel face = new DiceFacePanel();
            face.setValue(value);
            face.setPreferredSize(new Dimension(44, 44));
            return face;
        }

        Calculation(String hint) {
            super(new BorderLayout());
            setBorder(new EmptyBorder(4, 8, 9, 8));
            setOpaque(false);
            Font math = new Font(Font.SANS_SERIF, Font.BOLD, 22);
            JPanel equation = transparent(new FlowLayout(FlowLayout.CENTER, 4, 0));
            equation.add(die(4));
            equation.add(label("× (", math, GOLD));
            equation.add(die(3));
            equation.add(label("− 1) = 8", math, GOLD));
            equation.getAccessibleContext().setAccessibleName("4 × (3 − 1) = 8");
            JPanel route = transparent(new FlowLayout(FlowLayout.CENTER, 3, 0));
            for (int i = 0; i <= 8; i++) {
                JLabel square = label(i == 0 ? "♟" : Integer.toString(i), math, TutorialScreen.INK);
                square.setPreferredSize(new Dimension(37, 37));
                square.setOpaque(true);
                square.setBorder(BorderFactory.createLineBorder(GOLD, 2, true));
                square.setBackground(i == 8 ? GOLD : i == 0 ? new Color(250, 137, 145) : CREAM);
                route.add(square);
            }
            JPanel demo = transparent(new FlowLayout(FlowLayout.CENTER, 14, 6));
            demo.add(equation);
            demo.add(route);
            add(demo);
            JLabel caption = label("<html><center>" + hint + "</center></html>",
                    new Font(Font.SANS_SERIF, Font.PLAIN, 15), CREAM);
            caption.setPreferredSize(new Dimension(0, 38));
            add(caption, BorderLayout.SOUTH);
        }
    }

    private boolean compact() {
        Container pane = SwingUtilities.getAncestorOfClass(JScrollPane.class, this);
        return pane != null && pane.getWidth() < 680;
    }

    private int bandHeight() {
        if (example.getComponent(0) instanceof Calculation) return compact() ? 158 : 104;
        return compact() ? 64 : 48;
    }

    private int pictureHeight() {
        int rows = compact() ? 3 : 2;
        return Math.max(getParent() == null ? 0 : getParent().getHeight(), (MIN_ROW + GAP) * rows + bandHeight());
    }

    private int rowHeight() {
        return (pictureHeight() - bandHeight()) / (compact() ? 3 : 2) - GAP;
    }

    // Snap to a complete last row when it fits above the rules. Otherwise start at the rules.
    private int expandedHeight() {
        int available = getParent() == null ? 0 : getParent().getHeight();
        int required = details.getPreferredSize().height;
        int belowRow = available - rowHeight() - GAP;
        return required <= belowRow ? belowRow : Math.max(available, required);
    }

    @Override public Dimension getPreferredSize() {
        int height = pictureHeight();
        if (details.isVisible()) height += GAP + expandedHeight();
        return new Dimension(460, height);
    }

    @Override public void doLayout() {
        int columns = compact() ? 2 : 3;
        int height = rowHeight();
        int width = (getWidth() + GAP) / columns - GAP;
        for (int i = 0; i < tiles.length; i++) {
            int row = i / columns;
            int y = row * (height + GAP) + (row == 0 ? 0 : bandHeight() + GAP);
            tiles[i].setBounds(i % columns * (width + GAP), y, width, height);
        }
        example.setBounds(0, height + GAP, getWidth(), bandHeight());
        if (details.isVisible()) {
            if (details.getWidth() != getWidth()) details.setSize(getWidth(), 1);
            details.setBounds(0, pictureHeight() + GAP, getWidth(), expandedHeight());
        }
    }

    public boolean getScrollableTracksViewportWidth() { return true; }
    public boolean getScrollableTracksViewportHeight() { return false; }
    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    public int getScrollableUnitIncrement(Rectangle r, int axis, int direction) { return 28; }
    public int getScrollableBlockIncrement(Rectangle r, int axis, int direction) { return r.height - 28; }
}
