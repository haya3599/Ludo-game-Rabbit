package View;

import Model.PlayerColor;

import java.awt.*;
import java.util.ArrayDeque;

/** Short notifications and celebrations painted over unused screen space. */
final class GameFeedback {
    private static final long NOTICE_DURATION = 2_700_000_000L;
    private static final long TURN_DURATION = 1_850_000_000L;
    private static final Color INK = new Color(42, 16, 58);
    private static final Font NOTICE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 17);
    private final ArrayDeque<Notice> queued = new ArrayDeque<>();
    private Notice active;
    private Notice turn;
    private long started;
    private long turnStarted;
    private VictoryCelebration celebration;

    private record Notice(String text, Color color) { }

    void prioritize(String text, Color color) {
        Notice notice = new Notice(text, color);
        if (notice.equals(active)) return;
        queued.remove(notice);
        active = notice;
        started = System.nanoTime();
    }

    void notify(String text, Color color) {
        Notice notice = new Notice(text, color);
        if (notice.equals(active) || queued.contains(notice)) return;
        if (queued.size() >= 5) queued.removeFirst();
        queued.addLast(notice);
        if (active == null) tick(System.nanoTime());
    }

    void celebrate(long now, PlayerColor winner) {
        celebration = new VictoryCelebration(now, winner);
    }

    VictoryCelebration celebration() {
        return celebration;
    }

    void announceTurn(String text) {
        turn = new Notice(text, Color.WHITE);
        turnStarted = System.nanoTime();
    }

    boolean tick(long now) {
        boolean repaint = active != null || turn != null || !queued.isEmpty() || celebration != null;
        if (active == null || now - started >= NOTICE_DURATION) {
            active = queued.pollFirst();
            started = now;
        }
        if (celebration != null && celebration.finishedAt(now)) celebration = null;
        if (turn != null && now - turnStarted >= TURN_DURATION) turn = null;
        return repaint;
    }

    void clear() {
        active = null;
        turn = null;
        queued.clear();
        celebration = null;
    }

    void paintNotice(Graphics2D graphics, Rectangle area, boolean reducedMotion) {
        if (active == null || area.width < 70 || area.height < 30) return;
        Graphics2D g = (Graphics2D) graphics.create(area.x, area.y, area.width, area.height);
        g.setComposite(fade(started, NOTICE_DURATION, reducedMotion));
        int textSpace = area.width - 52;
        g.setFont(NOTICE_FONT);
        while (g.getFont().getSize() > 13 && g.getFontMetrics().stringWidth(active.text()) > textSpace) {
            g.setFont(g.getFont().deriveFont(g.getFont().getSize2D() - 1));
        }
        FontMetrics fm = g.getFontMetrics();
        String displayed = fit(active.text(), fm, textSpace);
        int width = fm.stringWidth(displayed) + 52;
        int mid = area.height / 2;
        g.setPaint(new GradientPaint(0, 0, active.color().brighter(), 0, area.height, active.color()));
        g.fillRoundRect(0, 0, width, area.height, 20, 20);
        g.setColor(INK);
        g.fillOval(9, mid - 11, 22, 22);
        g.drawString(displayed, 39, mid + (fm.getAscent() - fm.getDescent()) / 2);
        g.setColor(Color.WHITE);
        g.fillRoundRect(19, mid - 7, 3, 9, 3, 3);
        g.fillOval(19, mid + 4, 3, 3);
        g.dispose();
    }

    private static AlphaComposite fade(long start, long duration, boolean reducedMotion) {
        double age = (System.nanoTime() - start) / (double) duration;
        float alpha = reducedMotion ? 1 : (float) Math.max(0, Math.min(1, Math.min(age * 11, (1 - age) * 5)));
        return AlphaComposite.SrcOver.derive(alpha);
    }

    void paintTurn(Graphics2D g, Rectangle area, boolean reducedMotion) {
        if (turn == null || area.height < 21 || area.width < 55) return;
        g.setComposite(fade(turnStarted, TURN_DURATION, reducedMotion));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        FontMetrics fm = g.getFontMetrics();
        String displayed = fit(turn.text(), fm, area.width - 20);
        int width = Math.min(area.width, fm.stringWidth(displayed) + 20);
        g.setColor(new Color(53, 23, 71, 240));
        g.fillRoundRect(area.x, area.y, width, area.height, 14, 14);
        g.setColor(turn.color());
        g.drawRoundRect(area.x, area.y, width - 1, area.height - 1, 14, 14);
        g.drawString(displayed, area.x + 10, area.y + (area.height - fm.getHeight()) / 2 + fm.getAscent());
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static String fit(String text, FontMetrics fm, int width) {
        if (fm.stringWidth(text) <= width) return text;
        int end = text.length();
        while (end > 0 && fm.stringWidth(text.substring(0, end) + "\u2026") > width) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end) + "\u2026";
    }

}
