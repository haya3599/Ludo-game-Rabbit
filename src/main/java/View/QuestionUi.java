package View;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicScrollPaneUI;
import javax.swing.text.JTextComponent;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.Locale;

/** Swing styling shared by the administration screens and dialogs. */
final class QuestionUi {
    static final Color PAGE = new Color(23, 16, 33);
    static final Color SURFACE = new Color(35, 26, 49);
    static final Color RAISED = new Color(46, 34, 62);
    static final Color INPUT = new Color(27, 20, 39);
    static final Color OUTLINE = new Color(67, 52, 85);
    static final Color TEXT = new Color(247, 239, 251);
    static final Color MUTED = new Color(191, 177, 206);
    static final Color GOLD = UiKit.GOLD;
    static final Color GREEN = new Color(123, 217, 172);
    static final Color AMBER = new Color(249, 190, 111);
    static final Color RED = new Color(249, 150, 165);
    private static final Color BUTTON_INK = new Color(49, 27, 21);
    private static final String SYSTEM_FONT = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
            .contains("win") ? "Segoe UI" : Font.SANS_SERIF;

    enum Tone { GOLD, SECONDARY, QUIET, DANGER }

    enum Symbol {
        DASHBOARD, LOG_OUT, BOOK, LEAF, BOLT, FLAME, SEARCH, CHEVRON, SORT_UP, SORT_DOWN, DOWNLOAD, ADD,
        EDIT, DELETE, CLOSE, LOCK, USERS, SHIELD, CROWN, ARROW_RIGHT, CHECK
    }

    private QuestionUi() {}

    static Font font(int weight, int size) {
        return new Font(SYSTEM_FONT, weight, size);
    }

    static JLabel text(String value, Color color, int weight, int size) {
        JLabel label = new JLabel(value);
        label.setFont(font(weight, size));
        label.setForeground(color);
        return label;
    }

    static JPanel transparent(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    static JPanel rounded(LayoutManager layout, Color top, Color bottom, Color outline, int arc, boolean shadow) {
        JPanel panel = new JPanel(layout) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = graphics(graphics);
                int height = getHeight() - (shadow ? 5 : 1);
                if (shadow) {
                    g.setColor(new Color(11, 6, 17, 90));
                    g.fillRoundRect(0, 5, getWidth() - 1, height - 1, arc, arc);
                }
                var face = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, height - 0.5f, arc, arc);
                g.setPaint(new GradientPaint(0, 0, top, 0, Math.max(1, height), bottom));
                g.fill(face);
                if (outline != null) {
                    g.setColor(outline);
                    g.draw(face);
                }
                g.dispose();
            }
        };
        panel.setOpaque(false);
        return panel;
    }

    static void paintBackdrop(Graphics graphics, int width, int height) {
        Graphics2D g = graphics(graphics);
        g.setPaint(new GradientPaint(0, 0, new Color(34, 23, 47), width, height, PAGE));
        g.fillRect(0, 0, width, height);
        g.setPaint(new RadialGradientPaint(width * .22f, 0, Math.max(1, width * .66f),
                new float[]{0, 1}, new Color[]{new Color(99, 54, 127, 92), new Color(99, 54, 127, 0)}));
        g.fillRect(0, 0, width, height);
        g.dispose();
    }

    static JButton button(String title, Symbol symbol, Tone tone, Runnable action) {
        boolean iconOnly = title.isEmpty();
        Color foreground = switch (tone) {
            case GOLD -> BUTTON_INK;
            case DANGER -> new Color(255, 228, 234);
            default -> TEXT;
        };
        JButton button = UiKit.royalButton(title, RAISED, foreground, tone == Tone.GOLD);
        button.setFont(font(Font.BOLD, 14));
        button.setBorder(BorderFactory.createEmptyBorder(0, iconOnly ? 7 : 13, 0, iconOnly ? 7 : 13));
        button.setIconTextGap(8);
        button.setRolloverEnabled(true);
        if (symbol != null) {
            button.setIcon(icon(symbol, iconOnly ? 16 : 18, tone == Tone.SECONDARY ? GOLD : foreground));
        }
        button.setUI(new BasicButtonUI() {
            @Override public void paint(Graphics graphics, JComponent component) {
                Graphics2D g = graphics(graphics);
                paintButton(g, button, tone);
                if (!button.isEnabled()) {
                    g.setComposite(AlphaComposite.SrcOver.derive(.48f));
                }
                super.paint(g, component);
                g.dispose();
            }
        });
        int iconWidth = symbol == null ? 0 : 18 + button.getIconTextGap();
        int width = iconOnly ? 34 : button.getFontMetrics(button.getFont()).stringWidth(title) + iconWidth + 39;
        button.setPreferredSize(new Dimension(width, iconOnly ? 32 : 44));
        button.setMinimumSize(button.getPreferredSize());
        button.addActionListener(event -> action.run());
        return button;
    }

    private static void paintButton(Graphics2D g, JButton button, Tone tone) {
        boolean pressed = button.getModel().isPressed();
        boolean highlighted = button.getModel().isRollover() || button.hasFocus();
        Color fill = switch (tone) {
            case GOLD -> highlighted ? new Color(255, 224, 148) : new Color(248, 211, 123);
            case SECONDARY -> highlighted ? new Color(66, 49, 87) : RAISED;
            case DANGER -> highlighted ? new Color(160, 57, 81) : new Color(126, 43, 64);
            case QUIET -> new Color(81, 61, 101);
        };
        if (pressed) {
            fill = fill.darker();
        }
        var face = new RoundRectangle2D.Float(0.5f, 0.5f, button.getWidth() - 1f, button.getHeight() - 1f, 13, 13);
        if (tone != Tone.QUIET || highlighted || pressed) {
            Color bottom = tone == Tone.GOLD && !pressed ? new Color(231, 177, 79) : fill;
            g.setPaint(new GradientPaint(0, 0, fill, 0, Math.max(1, button.getHeight()), bottom));
            g.fill(face);
        }
        if (button.hasFocus() || tone == Tone.SECONDARY || tone == Tone.DANGER) {
            g.setColor(button.hasFocus() ? GOLD : tone == Tone.DANGER ? new Color(187, 81, 105) : OUTLINE);
            g.draw(face);
        }
    }

    static void inputText(JTextComponent text) {
        text.setFont(font(Font.PLAIN, 14));
        text.setForeground(TEXT);
        text.setBackground(INPUT);
        text.setCaretColor(GOLD);
        text.setSelectionColor(new Color(100, 71, 120));
        text.setSelectedTextColor(TEXT);
        text.setBorder(BorderFactory.createEmptyBorder(8, 11, 8, 11));
    }

    static <T> JComboBox<T> combo(T[] choices) {
        JComboBox<T> combo = new JComboBox<>(choices);
        combo.setFont(font(Font.PLAIN, 14));
        combo.setForeground(TEXT);
        combo.setBackground(INPUT);
        combo.setOpaque(false);
        combo.setBorder(BorderFactory.createEmptyBorder(1, 4, 1, 7));
        combo.setUI(new BasicComboBoxUI() {
            @Override protected JButton createArrowButton() {
                JButton arrow = new JButton(icon(Symbol.CHEVRON, 16, GOLD));
                arrow.setBorderPainted(false);
                arrow.setContentAreaFilled(false);
                arrow.setFocusable(false);
                return arrow;
            }

            @Override public void paintCurrentValueBackground(Graphics graphics, Rectangle bounds, boolean focus) {
                // The field shell paints the shared rounded background.
            }
        });
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                   boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                setOpaque(index >= 0);
                setFont(combo.getFont());
                setForeground(TEXT);
                setBackground(selected ? RAISED.brighter() : SURFACE);
                setBorder(BorderFactory.createEmptyBorder(7, 9, 7, 8));
                return this;
            }
        });
        combo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return combo;
    }

    static JPanel inputShell(JComponent content, JComponent focusTarget) {
        JPanel panel = new JPanel(new java.awt.BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = graphics(graphics);
                var face = new RoundRectangle2D.Float(.5f, .5f, getWidth() - 1f, getHeight() - 1f, 12, 12);
                g.setColor(INPUT);
                g.fill(face);
                g.setColor(focusTarget.hasFocus() ? GOLD : OUTLINE);
                g.draw(face);
                g.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(1, 1, 1, 1));
        panel.add(content);
        focusTarget.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { panel.repaint(); }
            @Override public void focusLost(FocusEvent event) { panel.repaint(); }
        });
        return panel;
    }

    static JScrollPane scroll(JComponent component, Color background) {
        JScrollPane scroll = new JScrollPane(component, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setUI(new BasicScrollPaneUI());
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setViewportBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setBackground(background);
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setPreferredSize(new Dimension(13, 0));
        bar.setUnitIncrement(14);
        bar.setBackground(background);
        bar.setUI(new BasicScrollBarUI() {
            @Override protected JButton createDecreaseButton(int orientation) { return invisibleArrow(); }
            @Override protected JButton createIncreaseButton(int orientation) { return invisibleArrow(); }
            @Override protected Dimension getMinimumThumbSize() { return new Dimension(9, 24); }

            @Override protected void paintTrack(Graphics graphics, JComponent component, Rectangle bounds) {
                graphics.setColor(background);
                graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            @Override protected void paintThumb(Graphics graphics, JComponent component, Rectangle bounds) {
                Graphics2D g = graphics(graphics);
                g.setColor(isThumbRollover() || isDragging ? new Color(157, 124, 179) : new Color(104, 80, 126));
                g.fillRoundRect(bounds.x + 4, bounds.y + 3, bounds.width - 7, Math.max(0, bounds.height - 6), 7, 7);
                g.dispose();
            }

            private JButton invisibleArrow() {
                JButton button = new JButton();
                button.setPreferredSize(new Dimension());
                button.setFocusable(false);
                return button;
            }
        });
        return scroll;
    }

    static Icon icon(Symbol symbol, int size, Color ink) {
        return new Icon() {
            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }

            @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Graphics2D g = graphics(graphics);
                g.translate(x, y);
                g.scale(size / 24.0, size / 24.0);
                g.setColor(ink);
                g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                paintSymbol(g, symbol);
                g.dispose();
            }
        };
    }

    private static void paintSymbol(Graphics2D g, Symbol symbol) {
        switch (symbol) {
            case LOCK -> {
                g.drawRoundRect(4, 10, 16, 11, 4, 4);
                g.drawArc(7, 2, 10, 10, 0, 180);
                line(g, 7, 7, 7, 10);
                line(g, 17, 7, 17, 10);
                line(g, 12, 14, 12, 17);
            }
            case USERS -> {
                g.drawOval(5, 4, 8, 8);
                g.drawArc(2, 15, 14, 10, 0, 180);
                g.drawArc(12, 4, 7, 8, -75, 150);
                g.drawArc(12, 15, 10, 10, 0, 78);
            }
            case SHIELD -> {
                Path2D shield = new Path2D.Double();
                shield.moveTo(12, 2);
                shield.lineTo(21, 6);
                shield.curveTo(21, 15, 19, 18, 12, 22);
                shield.curveTo(5, 18, 3, 15, 3, 6);
                shield.closePath();
                g.draw(shield);
                line(g, 8, 12, 11, 15, 16, 9);
            }
            case CROWN -> {
                line(g, 2, 6, 7, 11, 12, 3, 17, 11, 22, 6, 19, 17, 5, 17, 2, 6);
                line(g, 6, 21, 18, 21);
            }
            case ARROW_RIGHT -> {
                line(g, 3, 12, 21, 12);
                line(g, 14, 5, 21, 12, 14, 19);
            }
            case CHECK -> line(g, 4, 12, 10, 18, 20, 6);
            case DASHBOARD -> {
                g.drawRoundRect(3, 4, 18, 16, 4, 4);
                line(g, 3, 9, 21, 9);
                line(g, 10, 9, 10, 20);
            }
            case LOG_OUT -> {
                line(g, 11, 4, 4, 4, 4, 20, 11, 20);
                line(g, 9, 12, 21, 12);
                line(g, 16, 7, 21, 12, 16, 17);
            }
            case BOOK -> {
                line(g, 3, 5, 8, 5, 12, 7, 16, 5, 21, 5, 21, 18, 16, 18, 12, 20, 8, 18, 3, 18, 3, 5);
                line(g, 12, 7, 12, 20);
            }
            case LEAF -> {
                Path2D leaf = new Path2D.Double();
                leaf.moveTo(20, 4);
                leaf.curveTo(9, 3, 3, 9, 6, 16);
                leaf.curveTo(13, 21, 21, 14, 20, 4);
                g.draw(leaf);
                line(g, 4, 20, 15, 9);
            }
            case BOLT -> line(g, 13, 3, 5, 13, 11, 13, 10, 21, 19, 10, 13, 10, 13, 3);
            case FLAME -> {
                Path2D flame = new Path2D.Double();
                flame.moveTo(13, 3);
                flame.curveTo(15, 9, 20, 10, 20, 15);
                flame.curveTo(20, 23, 4, 23, 4, 15);
                flame.curveTo(4, 12, 6, 10, 8, 7);
                flame.curveTo(8, 10, 10, 11, 10, 11);
                flame.curveTo(12, 9, 13, 6, 13, 3);
                g.draw(flame);
            }
            case SEARCH -> {
                g.drawOval(4, 4, 11, 11);
                line(g, 13, 13, 20, 20);
            }
            case CHEVRON -> line(g, 6, 9, 12, 15, 18, 9);
            case SORT_UP -> line(g, 6, 15, 12, 9, 18, 15);
            case SORT_DOWN -> line(g, 6, 9, 12, 15, 18, 9);
            case DOWNLOAD -> {
                line(g, 12, 3, 12, 15);
                line(g, 7, 10, 12, 15, 17, 10);
                line(g, 4, 15, 4, 20, 20, 20, 20, 15);
            }
            case ADD -> {
                line(g, 5, 12, 19, 12);
                line(g, 12, 5, 12, 19);
            }
            case EDIT -> {
                line(g, 4, 20, 5, 15, 16, 4, 20, 8, 9, 19, 4, 20);
                line(g, 13, 7, 17, 11);
            }
            case DELETE -> {
                line(g, 4, 7, 20, 7);
                line(g, 9, 7, 9, 4, 15, 4, 15, 7);
                line(g, 6, 7, 7, 20, 17, 20, 18, 7);
                line(g, 10, 11, 10, 16);
                line(g, 14, 11, 14, 16);
            }
            case CLOSE -> {
                line(g, 6, 6, 18, 18);
                line(g, 18, 6, 6, 18);
            }
        }
    }

    private static void line(Graphics2D g, int... points) {
        Path2D path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        g.draw(path);
    }

    static Graphics2D graphics(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        return g;
    }
}
