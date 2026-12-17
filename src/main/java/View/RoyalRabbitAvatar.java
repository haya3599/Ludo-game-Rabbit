package View;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import java.awt.AlphaComposite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** Presents the intact mascot artwork with a gentle entrance and idle drift. */
final class RoyalRabbitAvatar extends JComponent {
    private static final BufferedImage ART = loadArt();
    private double seconds;
    private boolean animated;

    void animate(double seconds, boolean animated) {
        this.seconds = seconds;
        this.animated = animated;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (ART == null) return;
        double scale = Math.min((getWidth() - 12.0) / ART.getWidth(), (getHeight() - 12.0) / ART.getHeight());
        if (scale <= 0) return;

        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            double drift = 0;
            if (animated) {
                double progress = Math.min(1, seconds / .45);
                double settle = (1 - progress) * (1 - progress);
                drift = 3 * settle - 1.8 * Math.sin(seconds * 1.45);
                g.setComposite(AlphaComposite.SrcOver.derive((float) (1 - .12 * settle)));
            }
            g.translate(getWidth() / 2.0, getHeight() / 2.0 + drift);
            g.scale(scale, scale);
            g.translate(-ART.getWidth() / 2.0, -ART.getHeight() / 2.0);
            g.drawImage(ART, 0, 0, null);
        } finally {
            g.dispose();
        }
    }

    private static BufferedImage loadArt() {
        try (var input = RoyalRabbitAvatar.class.getResourceAsStream("/royal_rabbit.png")) {
            return input == null ? null : ImageIO.read(input);
        } catch (IOException exception) {
            return null;
        }
    }
}
