package View;

import Model.PlayerColor;

import java.awt.*;
import java.util.ArrayDeque;

/** Short notifications and celebrations painted over unused screen space. */
final class GameFeedback {
    private static final long NOTICE_DURATION = 1_850_000_000L;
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
        if (turn != null && now - turnStarted >= NOTICE_DURATION) turn = null;
        return repaint;
    }

    void clear() {
        active = null;
        turn = null;
        queued.clear();
        celebration = null;
    }

    void paintNotice(Graphics2D g, Rectangle area, boolean reducedMotion) {
        paintNotice(g, area, active, started, reducedMotion);
    }

    void paintTurn(Graphics2D g, Rectangle area, boolean reducedMotion) {
        paintNotice(g, area, turn, turnStarted, reducedMotion);
    }

    private static void paintNotice(Graphics2D g, Rectangle area, Notice notice, long start, boolean reducedMotion) {
        if (notice == null || area.height < 21 || area.width < 55) return;
        double age = (System.nanoTime() - start) / (double) NOTICE_DURATION;
        float alpha = reducedMotion ? 1 : (float) Math.max(0, Math.min(1, Math.min(age * 11, (1 - age) * 5)));
        g.setComposite(AlphaComposite.SrcOver.derive(alpha));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        FontMetrics fm = g.getFontMetrics();
        String displayed = fit(notice.text(), fm, area.width - 20);
        int width = Math.min(area.width, fm.stringWidth(displayed) + 20);
        g.setColor(new Color(53, 23, 71, 240));
        g.fillRoundRect(area.x, area.y, width, area.height, 14, 14);
        g.setColor(notice.color());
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
