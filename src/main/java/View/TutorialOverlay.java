package View;

import Model.BoardGeometry;
import Model.GridPoint;
import Model.Piece;
import Model.TutorialSession.Phase;

import javax.swing.*;
import javax.swing.plaf.LayerUI;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.util.List;

/** A paint-only spotlight. Mouse input still goes directly to the real controls. */
final class TutorialOverlay extends LayerUI<GameScreen> {
    private final GameScreen screen;
    private final boolean reduced;
    private final Runnable nudge;
    private Phase phase;
    private Piece piece;
    private List<GridPoint> path = List.of();
    private long changed;
    private long nudged;

    TutorialOverlay(GameScreen screen, boolean reduced, Runnable nudge) {
        this.screen = screen;
        this.reduced = reduced;
        this.nudge = nudge;
    }

    void focus(Phase phase, Piece piece, List<GridPoint> path) {
        this.phase = phase;
        this.piece = piece;
        this.path = path;
        changed = System.nanoTime();
        nudged = 0;
        screen.repaint();
    }

    @Override
    public void installUI(JComponent component) {
        super.installUI(component);
        ((JLayer<?>) component).setLayerEventMask(AWTEvent.MOUSE_EVENT_MASK);
    }

    @Override
    public void uninstallUI(JComponent component) {
        ((JLayer<?>) component).setLayerEventMask(0);
        super.uninstallUI(component);
    }

    @Override
    protected void processMouseEvent(MouseEvent event, JLayer<? extends GameScreen> layer) {
        if (event.getID() != MouseEvent.MOUSE_PRESSED || event.getClickCount() > 1) return;
        Component source = event.getComponent();
        if (phase == Phase.ROLL) {
            if (source == screen.rollControl()) return;
        } else if (phase == Phase.SELECT) {
            Point point = SwingUtilities.convertPoint(source, event.getPoint(), screen.board());
            if (screen.board().pieceAt(point.x, point.y) == piece) return;
        } else if (phase == Phase.ANSWER) {
            if (source instanceof AbstractButton button && button.isEnabled()) return;
        } else return;
        nudged = System.nanoTime();
        nudge.run();
    }

    @Override
    public void paint(Graphics graphics, JComponent layer) {
        super.paint(graphics, layer);
        if (phase == null) return;
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        BoardPanel board = screen.board();
        long now = System.nanoTime();
        double age = (now - changed) / 1e9;
        double wave = reduced ? .5 : .5 + .5 * Math.sin(age * 4);
        double entrance = reduced ? 1 : Math.min(1, age / .24);
        boolean choosing = phase == Phase.SELECT;
        boolean rolling = phase == Phase.ROLL;
        int shade = choosing ? 124 : phase == Phase.ANSWER ? 144 : 86;
        float strength = (float) (choosing || rolling || phase == Phase.ANSWER ? entrance : 1 - entrance);
        if (strength <= 0) {
            g.dispose();
            return;
        }
        g.setComposite(AlphaComposite.SrcOver.derive(strength));
        Rectangle boardBounds = SwingUtilities.convertRectangle(board.getParent(), board.getBounds(), layer);
        Area veil = new Area(boardBounds);
        Rectangle target = null;
        if (choosing) {
            target = SwingUtilities.convertRectangle(board, board.boundsFor(BoardGeometry.cellFor(piece)), layer);
            target.grow(5, 5);
            veil.subtract(new Area(outline(target, true)));
            // Keep the destination, special marker and path preview legible.
            for (GridPoint step : path.subList(1, path.size())) {
                Rectangle cell = SwingUtilities.convertRectangle(board, board.boundsFor(step), layer);
                veil.subtract(new Area(BoardEffects.outline(cell.x, cell.y, cell.width, cell.height, 9)));
            }
        } else if (rolling) {
            JButton button = screen.rollControl();
            target = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), layer);
            target.grow(1, 2);
        }
        g.setColor(new Color(15, 4, 32, shade));
        g.fill(veil);
        if (target != null) {
            boolean hint = now - nudged < 900_000_000L;
            Shape outline = outline(target, choosing);
            Color gold = hint ? new Color(255, 247, 179) : new Color(255, 200, 72);
            for (int width = 16; width > 3; width -= 4) {
                g.setStroke(new BasicStroke(width));
                g.setColor(BoardEffects.withAlpha(gold, (int) (18 + wave * 21)));
                g.draw(outline);
            }
            g.setColor(new Color(52, 20, 36));
            g.setStroke(new BasicStroke(5));
            g.draw(outline);
            g.setColor(gold);
            g.setStroke(new BasicStroke(hint ? 4 : 2.6f));
            g.draw(outline);
            boolean fromRight = choosing && target.getCenterX() < boardBounds.getCenterX();
            // Approach perpendicular to a horizontal route to avoid covering its first few cells.
            boolean vertical = choosing && path.get(0).row() == path.get(1).row();
            double angle = vertical ? (target.getCenterY() < boardBounds.getCenterY() ? -Math.PI / 2 : Math.PI / 2)
                    : fromRight ? Math.PI : 0;
            g.translate(target.getCenterX(), target.getCenterY());
            g.rotate(angle);
            g.translate(-target.width / 2.0 - 6 - wave * 6, 0);
            arrow(g, gold);
        }
        g.dispose();
    }

    private static Shape outline(Rectangle bounds, boolean piece) {
        int arc = piece ? bounds.width : bounds.height;
        return BoardEffects.outline(bounds.x, bounds.y, bounds.width, bounds.height, arc);
    }

    private static void arrow(Graphics2D g, Color gold) {
        Path2D p = new Path2D.Double();
        p.moveTo(0, 0);
        p.lineTo(-20, -15);
        p.lineTo(-18, -6);
        p.lineTo(-37, -6);
        p.lineTo(-37, 6);
        p.lineTo(-18, 6);
        p.lineTo(-20, 15);
        p.closePath();
        g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(48, 18, 47));
        g.draw(p);
        g.setPaint(new GradientPaint(0, -10, Color.WHITE, 0, 8, gold));
        g.fill(p);
    }
}
