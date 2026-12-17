package View;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;

/** Paints the welcome artwork without changing game state. */
final class GameOpeningOverlay {

    private final BufferedImage rabbit;

    GameOpeningOverlay() {
        rabbit = loadRabbit();
    }

    private static BufferedImage loadRabbit() {
        URL resource = GameOpeningOverlay.class
                .getResource("/royal_rabbit.png");

        if (resource == null) {
            return null;
        }

        try {
            return ImageIO.read(resource);
        } catch (IOException exception) {
            // The welcome text can still appear without the artwork.
            return null;
        }
    }

    void paint(Graphics2D graphics, Rectangle area,
               double progress, boolean reducedMotion) {
        if (progress < 0 || progress >= 1
                || area.width <= 0 || area.height <= 0) {
            return;
        }

        double opacity = reducedMotion ? 1.0
                : Math.min(1.0,
                    Math.min(progress / 0.2, (1.0 - progress) / 0.3));

        double hopProgress = Math.min(1.0,
                Math.max(0.0, (progress - 0.15) / 0.55));
        double hop = reducedMotion ? 0.0
                : Math.sin(Math.PI * hopProgress);

        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.clip(area);
            g.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(
                    RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setComposite(AlphaComposite.SrcOver
                    .derive((float) opacity));

            int fontSize = Math.max(12, Math.min(24, area.width / 22));
            g.setFont(new Font("Serif", Font.BOLD, fontSize));

            String text = "Let's Play!";
            FontMetrics metrics = g.getFontMetrics();
            int gap = 10;
            int centerX = area.x + area.width / 2;

            int baseHeight = 0;
            int peakHeight = 0;
            if (rabbit != null) {
                int maxHeightForWidth = (int) (area.width
                        * (double) rabbit.getHeight() / rabbit.getWidth());
                int availableHeight = Math.max(0,
                        area.height - gap - metrics.getHeight());
                int maxImageHeight = Math.min(maxHeightForWidth, availableHeight);

                baseHeight = Math.min(maxImageHeight, (int) (area.height * 0.40));
                peakHeight = Math.min(maxImageHeight, (int) (area.height * 0.50));
            }

            int totalHeight = baseHeight + gap + metrics.getHeight();
            int top = area.y + (area.height - totalHeight) / 2;
            int imageBottom = top + baseHeight;

            if (baseHeight > 0) {
                int growth = (int) Math.round((peakHeight - baseHeight) * hop);
                int lift = (int) Math.round((area.height / 15.0) * hop);
                int imageHeight = baseHeight + growth;
                int imageWidth = (int) (imageHeight
                        * (double) rabbit.getWidth() / rabbit.getHeight());
                int imageY = Math.max(area.y, imageBottom - imageHeight - lift);

                g.drawImage(rabbit,
                        centerX - imageWidth / 2, imageY,
                        imageWidth, imageHeight, null);
            }

            int textX = centerX - metrics.stringWidth(text) / 2;
            int baseline = imageBottom + gap + metrics.getAscent();

            g.setColor(new Color(30, 12, 40));
            g.drawString(text, textX + 1, baseline + 2);
            g.setColor(new Color(255, 226, 158));
            g.drawString(text, textX, baseline);
               } finally {
            g.dispose();
        }
    }
}