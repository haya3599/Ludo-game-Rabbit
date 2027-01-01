package View;

import Model.GridPoint;
import Model.Piece;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/** Temporary board lighting in cell coordinates. The original tile painter is independent. */
final class BoardEffects {
    static final Color GOLD = new Color(246, 183, 50);
    static final Color GREEN = new Color(100, 232, 154);
    static final Color RED = new Color(237, 101, 113);

    record Pawn(Piece piece, GridPoint from, GridPoint to, double progress, boolean fade) { }

    private record Flash(GridPoint square, Color color, GameScreen.SquareEffect shape, long start, int duration) { }

    private final List<Flash> flashes = new ArrayList<>();

    void flash(GridPoint square, Color color, GameScreen.SquareEffect shape, int duration) {
        if (flashes.size() >= 18) flashes.remove(0);
        flashes.add(new Flash(square, color, shape, System.nanoTime(), duration));
    }

    boolean tick(long now) {
        boolean repaint = !flashes.isEmpty();
        flashes.removeIf(flash -> now - flash.start() >= flash.duration() * 1_000_000L);
        return repaint;
    }

    void clear() {
        flashes.clear();
    }

    void paint(Graphics2D source, int x, int y, int cell, boolean reducedMotion) {
        long now = System.nanoTime();
        for (Flash flash : flashes) {
            double age = Math.min(1, (now - flash.start()) / (flash.duration() * 1_000_000.0));
            double animation = reducedMotion ? .20 : age;
            Graphics2D g = (Graphics2D) source.create();
            g.translate(x + (flash.square().column() + .5) * cell, y + (flash.square().row() + .5) * cell);
            g.scale(cell, cell);
            g.setColor(withAlpha(flash.color(), (int) (218 * (1 - age) + 10)));
            g.setStroke(new BasicStroke(.045f));
            switch (flash.shape()) {
                case RING -> {
                    double radius = .32 + .24 * animation;
                    g.draw(new Ellipse2D.Double(-radius, -radius, 2 * radius, 2 * radius));
                }
                case SPARKS -> {
                    double radius = .35 + animation * .56;
                    for (int i = 0; i < 8; i++) {
                        double angle = i * Math.PI / 4 + .12;
                        double px = Math.cos(angle) * radius;
                        double py = Math.sin(angle) * radius;
                        g.draw(new Ellipse2D.Double(px - .031, py - .031, .062, .062));
                    }
                }
                case SHIELD -> {
                    Path2D shield = new Path2D.Double();
                    shield.moveTo(0, -.47);
                    shield.lineTo(.42, -.34);
                    shield.quadTo(.41, .31, 0, .51);
                    shield.quadTo(-.41, .31, -.42, -.34);
                    shield.closePath();
                    g.draw(shield);
                }
                case CROWN -> {
                    g.translate(0, -.72 - animation * .18);
                    Path2D crown = new Path2D.Double();
                    crown.moveTo(-.43, -.20);
                    crown.lineTo(-.21, -.06);
                    crown.lineTo(0, -.29);
                    crown.lineTo(.21, -.06);
                    crown.lineTo(.43, -.20);
                    crown.lineTo(.31, .14);
                    crown.lineTo(-.31, .14);
                    crown.closePath();
                    g.fill(crown);
                }
            }
            g.dispose();
        }
    }

    static RoundRectangle2D outline(double x, double y, double width, double height, double arc) {
        return new RoundRectangle2D.Double(x, y, width, height, arc, arc);
    }

    static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }
}
