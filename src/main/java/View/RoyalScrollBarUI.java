package View;

import javax.swing.*;
import javax.swing.plaf.ComponentUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;

/** Shared by scroll panes, popups and dialogs. BasicScrollBarUI handles input and layout. */
public final class RoyalScrollBarUI extends BasicScrollBarUI {
    private static final Color TRACK = new Color(34, 14, 54);
    private static final Color GOLD = new Color(232, 176, 76);
    private static final Color LIGHT = new Color(255, 225, 150);

    public static ComponentUI createUI(JComponent component) {
        return new RoyalScrollBarUI();
    }

    @Override protected Dimension getMinimumThumbSize() {
        return scrollbar.getOrientation() == JScrollBar.VERTICAL
                ? new Dimension(10, 26) : new Dimension(26, 10);
    }

    @Override protected void paintTrack(Graphics graphics, JComponent component, Rectangle bounds) {
        graphics.setColor(TRACK);
        graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
    }

    @Override protected void paintThumb(Graphics graphics, JComponent component, Rectangle bounds) {
        if (bounds.isEmpty()) return;
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        boolean vertical = scrollbar.getOrientation() == JScrollBar.VERTICAL;
        boolean active = isDragging || isThumbRollover() || scrollbar.hasFocus();
        Color start = active ? new Color(255, 244, 193) : LIGHT;
        Color end = active ? GOLD : new Color(192, 127, 42);
        g.setPaint(new GradientPaint(bounds.x, bounds.y, start,
                vertical ? bounds.x + bounds.width : bounds.x,
                vertical ? bounds.y : bounds.y + bounds.height, end));
        if (!scrollbar.isEnabled()) g.setColor(new Color(146, 114, 83));
        int arc = Math.min(bounds.width, bounds.height) - 4;
        g.fillRoundRect(bounds.x + 2, bounds.y + 2, bounds.width - 4, bounds.height - 4, arc, arc);
        g.dispose();
    }

    @Override protected JButton createDecreaseButton(int direction) {
        return arrow(direction);
    }

    @Override protected JButton createIncreaseButton(int direction) {
        return arrow(direction);
    }

    private JButton arrow(int direction) {
        JButton button = new JButton() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(TRACK);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.translate(getWidth() / 2, getHeight() / 2);
                g.rotate(switch (direction) {
                    case EAST -> Math.PI / 2;
                    case SOUTH -> Math.PI;
                    case WEST -> -Math.PI / 2;
                    default -> 0;
                });
                g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(getModel().isRollover() ? LIGHT : GOLD);
                g.drawPolyline(new int[]{-3, 0, 3}, new int[]{1, -2, 1}, 3);
                g.dispose();
            }
        };
        button.setPreferredSize(new Dimension(16, 16));
        button.setFocusable(false);
        button.setBorderPainted(false);
        button.setRolloverEnabled(true);
        button.getAccessibleContext().setAccessibleName(switch (direction) {
            case NORTH -> "Scroll up";
            case SOUTH -> "Scroll down";
            case WEST -> "Scroll left";
            default -> "Scroll right";
        });
        return button;
    }
}
