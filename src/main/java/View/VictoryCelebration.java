package View;

import Model.PlayerColor;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A time-based overlay for the existing Results card. All positions scale to the window. */
final class VictoryCelebration {
    static final long DURATION_NANOS = 6_300_000_000L;
    private static final Color GOLD = new Color(255, 199, 74);
    private static final Color PALE_GOLD = new Color(255, 237, 172);
    private static final Color PURPLE = new Color(174, 100, 235);
    private static final Shape STAR = star(5, .45);
    private static final Shape SPARKLE = star(4, .23);
    private static final Shape[] PAPER = {
            new Rectangle2D.Double(-.38, -.5, .76, 1), new Rectangle2D.Double(-.18, -.7, .36, 1.4),
            new Ellipse2D.Double(-.45, -.45, .9, .9), kite()
    };
    // Bursts follow the light popper accents in complete.wav, in seconds from results reveal.
    private static final Burst[] FIREWORKS = {
            new Burst(.38, .14, .28, 0), new Burst(.85, .85, .23, .27),
            new Burst(1.48, .24, .22, .44), new Burst(2.21, .76, .32, .12),
            new Burst(2.95, .12, .48, .39), new Burst(3.50, .89, .45, .18)
    };

    private final long started;
    private final List<Paper> paper;

    record WinnerName(String name, Font font, int x, int baseline, Rectangle visible, Rectangle viewport) { }

    private record Paper(double startsAt, double x, double y, double vx, double vy, double flutter,
                         double spin, double phase, double size, Color color, Shape shape) { }

    private record Burst(double startsAt, double x, double y, double angle) { }

    VictoryCelebration(long started, PlayerColor winner) {
        this.started = started;
        Color[] palette = {GOLD, PALE_GOLD, PURPLE, new Color(151, 88, 215), colorOf(winner), colorOf(winner),
                colorOf(PlayerColor.RED), colorOf(PlayerColor.BLUE), colorOf(PlayerColor.GREEN), colorOf(PlayerColor.YELLOW)};
        Random random = new Random(76 + winner.ordinal());
        List<Paper> pieces = new ArrayList<>(210);
        for (int side : new int[]{-1, 1}) {
            for (int i = 0; i < 56; i++) {
                double start = (i < 36 ? (side == 1 ? .035 : .12) : .82) + random.nextDouble() * .19;
                pieces.add(paper(random, palette, start, side == 1 ? .012 : .988, .58 + random.nextDouble() * .16,
                        side * (.14 + random.nextDouble() * .39), -.50 - random.nextDouble() * .59));
            }
        }
        for (int i = 0; i < 98; i++) {
            double x = .025 + random.nextDouble() * .35;
            if (i % 2 == 1) x = 1 - x;
            pieces.add(paper(random, palette, random.nextDouble() * 3.9, x, -.02 - random.nextDouble() * .18,
                    (random.nextDouble() - .5) * .09, .11 + random.nextDouble() * .24));
        }
        paper = List.copyOf(pieces);
    }

    private static Paper paper(Random random, Color[] palette, double start, double x, double y, double vx, double vy) {
        return new Paper(start, x, y, vx, vy, .009 + random.nextDouble() * .028, 2 + random.nextDouble() * 7,
                random.nextDouble() * Math.PI * 2, 5 + random.nextDouble() * 11,
                palette[random.nextInt(palette.length)], PAPER[random.nextInt(PAPER.length)]);
    }

    private static Color colorOf(PlayerColor color) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue());
    }

    boolean finishedAt(long now) {
        return now - started >= DURATION_NANOS;
    }

    private double secondsAt(long now) {
        return Math.max(0, (now - started) / 1_000_000_000.0);
    }

    private static float opacity(double seconds) {
        double duration = DURATION_NANOS / 1_000_000_000.0;
        double progress = Math.max(0, Math.min(1, (duration - seconds) / 1.45));
        return (float) (progress * progress * (3 - 2 * progress));
    }

    void paintWinnerGlow(Graphics2D source, WinnerName winner, boolean reduced, long now) {
        if (winner.visible().isEmpty() || winner.name().isEmpty()) return;
        double seconds = secondsAt(now);
        float alpha = opacity(seconds);
        if (alpha == 0) return;
        Graphics2D g = (Graphics2D) source.create();
        Rectangle clip = winner.viewport().intersection(new Rectangle(winner.visible().x - 9, winner.visible().y - 6,
                winner.visible().width + 18, winner.visible().height + 12));
        g.clip(clip);
        TextLayout name = new TextLayout(winner.name(), winner.font(), g.getFontRenderContext());
        Shape glyphs = name.getOutline(AffineTransform.getTranslateInstance(winner.x(), winner.baseline()));
        double glow = reduced ? .9 : .82 + .18 * Math.sin(seconds * 2.8);
        for (int stroke = 12; stroke >= 2; stroke -= 2) {
            g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(BoardEffects.withAlpha(stroke > 6 ? GOLD : PALE_GOLD, (int) (alpha * glow * (32 - stroke))));
            g.draw(glyphs);
        }
        g.dispose();
    }

    void paint(Graphics2D source, Rectangle window, Rectangle protectedContent, Rectangle emblem,
               WinnerName winner, boolean reduced, long now, GameScreen.CelebrationMode mode) {
        double seconds = secondsAt(now);
        float alpha = opacity(seconds);
        if (alpha == 0) return;
        Graphics2D g = (Graphics2D) source.create();
        g.setComposite(AlphaComposite.SrcOver.derive(alpha));
        if (!reduced && (mode.confetti || mode.fireworks)) {
            Area margins = new Area(window);
            margins.subtract(new Area(protectedContent));
            Rectangle rankings = new Rectangle(winner.viewport());
            rankings.grow(4, 2);
            margins.subtract(new Area(rankings));
            Shape previousClip = g.getClip();
            g.clip(margins);
            if (mode.confetti) paintPaper(g, window, seconds);
            if (mode.fireworks) paintFireworks(g, window, seconds);
            g.setClip(previousClip);
        }
        if (mode.winner) {
            paintCongratulations(g, emblem, seconds, reduced);
            if (!winner.visible().isEmpty()) paintCrown(g, winner.visible(), seconds, reduced);
        }
        g.dispose();
    }

    /** Paint the existing bursts and confetti behind a custom celebration card. */
    void paintBackdrop(Graphics2D source, Rectangle window, long now) {
        double seconds = secondsAt(now);
        Graphics2D g = (Graphics2D) source.create();
        g.setComposite(AlphaComposite.SrcOver.derive(opacity(seconds)));
        paintPaper(g, window, seconds);
        paintFireworks(g, window, seconds);
        g.dispose();
    }

    private void paintPaper(Graphics2D g, Rectangle window, double seconds) {
        AffineTransform transform = g.getTransform();
        for (Paper piece : paper) {
            double age = seconds - piece.startsAt();
            if (age < 0) continue;
            double x = piece.x() + piece.vx() * (1 - Math.exp(-.85 * age)) / .85
                    + piece.flutter() * (Math.sin(3.5 * age + piece.phase()) - Math.sin(piece.phase()));
            double y = piece.y() + piece.vy() * age + .29 * age * age;
            if (x < -.03 || x > 1.03 || y < -.05 || y > 1.04) continue;
            double tumble = Math.cos(piece.phase() + age * piece.spin());
            g.translate(window.x + x * window.width, window.y + y * window.height);
            g.rotate(piece.phase() + .65 * piece.spin() * age);
            g.scale(piece.size() * (.23 + .77 * Math.abs(tumble)), piece.size());
            g.setColor(BoardEffects.withAlpha(piece.color(), tumble > 0 ? 236 : 154));
            g.fill(piece.shape());
            g.setTransform(transform);
        }
    }

    private static void paintFireworks(Graphics2D g, Rectangle window, double seconds) {
        AffineTransform transform = g.getTransform();
        for (Burst burst : FIREWORKS) {
            double age = (seconds - burst.startsAt()) / 1.05;
            if (age < 0 || age >= 1) continue;
            double x = window.x + burst.x() * window.width;
            double y = window.y + burst.y() * window.height;
            double distance = 7 + 49 * (1 - (1 - age) * (1 - age));
            for (int i = 0; i < 12; i++) {
                double angle = burst.angle() + i * Math.PI / 6;
                double radius = distance * (.70 + .10 * (i % 4));
                double dx = Math.cos(angle) * radius;
                double dy = Math.sin(angle) * radius;
                g.setColor(BoardEffects.withAlpha(i % 3 == 0 ? PALE_GOLD : GOLD, (int) (226 * (1 - age))));
                g.setStroke(new BasicStroke(1.15f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(x + .66 * dx, y + .66 * dy + 9 * age * age, x + dx, y + dy + 9 * age * age));
                g.translate(x + dx, y + dy + 9 * age * age);
                g.rotate(angle + age * 2.2);
                double size = (i % 3 == 0 ? 12 : 8) * (1 - .46 * age);
                g.scale(size, size);
                g.fill(i % 3 == 0 ? STAR : SPARKLE);
                g.setTransform(transform);
            }
        }
    }

    private static void paintCongratulations(Graphics2D g, Rectangle emblem, double seconds, boolean reduced) {
        double entrance = reduced ? 1 : Math.min(1, seconds / .33);
        double ease = 1 - Math.pow(1 - entrance, 3);
        float fontSize = (float) (31 + 4 * ease);
        Font font = new Font(Font.SERIF, Font.BOLD, 35).deriveFont(fontSize);
        TextLayout title = new TextLayout("Congratulations!", font, g.getFontRenderContext());
        double centerX = emblem.getCenterX();
        double baseline = Math.max(fontSize, emblem.y - 17 - 11 * (1 - ease));
        Shape text = title.getOutline(AffineTransform.getTranslateInstance(centerX - title.getAdvance() / 2, baseline));
        g.setColor(BoardEffects.withAlpha(GOLD, (int) (65 * ease)));
        g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(text);
        g.setPaint(new GradientPaint(0, (float) (baseline - fontSize), PALE_GOLD,
                0, (float) baseline, GOLD));
        g.fill(text);
        double span = title.getAdvance() / 2 + 29;
        drawStar(g, centerX - span, baseline - 11, 13, GOLD);
        drawStar(g, centerX + span, baseline - 11, 13, GOLD);
    }

    private static void paintCrown(Graphics2D source, Rectangle winner, double seconds, boolean reduced) {
        Graphics2D g = (Graphics2D) source.create();
        double ease = reduced ? 1 : Math.min(1, seconds / .36);
        g.translate(winner.getCenterX(), winner.y - 10 - 5 * (1 - ease));
        Path2D crown = new Path2D.Double();
        crown.moveTo(-13, -5);
        crown.lineTo(-7, -1);
        crown.lineTo(0, -9);
        crown.lineTo(7, -1);
        crown.lineTo(13, -5);
        crown.lineTo(10, 7);
        crown.lineTo(-10, 7);
        crown.closePath();
        g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(BoardEffects.withAlpha(GOLD, 76));
        g.draw(crown);
        g.setPaint(new GradientPaint(0, -9, PALE_GOLD, 0, 7, GOLD));
        g.fill(crown);
        g.setStroke(new BasicStroke(1.1f));
        g.setColor(new Color(136, 72, 33));
        g.draw(crown);
        g.draw(new Line2D.Double(-10, 4, 10, 4));
        g.setColor(PURPLE);
        g.fill(new Ellipse2D.Double(-1.7, -2.4, 3.4, 3.4));
        g.dispose();
    }

    private static void drawStar(Graphics2D g, double x, double y, double size, Color color) {
        AffineTransform position = new AffineTransform();
        position.translate(x, y);
        position.scale(size, size);
        g.setColor(color);
        g.fill(position.createTransformedShape(STAR));
    }

    private static Shape star(int points, double inner) {
        Path2D shape = new Path2D.Double();
        for (int i = 0; i < 2 * points; i++) {
            double angle = Math.PI * i / points - Math.PI / 2;
            double radius = i % 2 == 0 ? .5 : .5 * inner;
            double x = Math.cos(angle) * radius;
            double y = Math.sin(angle) * radius;
            if (i == 0) shape.moveTo(x, y);
            else shape.lineTo(x, y);
        }
        shape.closePath();
        return shape;
    }

    private static Shape kite() {
        Path2D shape = new Path2D.Double();
        shape.moveTo(-.42, -.4);
        shape.lineTo(.52, -.24);
        shape.lineTo(.34, .50);
        shape.lineTo(-.48, .32);
        shape.closePath();
        return shape;
    }
}
