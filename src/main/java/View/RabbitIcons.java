package View;

import Model.Avatar;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import java.awt.Image;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

/** The two rows of four portraits follow Avatar declaration order. */
final class RabbitIcons {
    private static final Map<Integer, ImageIcon[]> sizes = new HashMap<>();
    private static final BufferedImage sheet = loadSheet();

    private static BufferedImage loadSheet() {
        try {
            return ImageIO.read(RabbitIcons.class.getResource("/rabbit_avatars.png"));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static ImageIcon icon(Avatar avatar, int size) {
        ImageIcon[] icons = sizes.computeIfAbsent(size, key -> new ImageIcon[Avatar.values().length]);
        int i = avatar.ordinal();
        if (icons[i] == null) {
            // The artwork has wider outer margins and a narrow gap between rows.
            int x = 18 + (i % 4) * 432;
            int y = i < 4 ? 0 : 430;
            BufferedImage portrait = sheet.getSubimage(x, y, 430, 430);
            // Let Swing select the actual pixel density when moving between displays.
            icons[i] = new ImageIcon(new BaseMultiResolutionImage(
                    portrait.getScaledInstance(size, size, Image.SCALE_AREA_AVERAGING),
                    portrait.getScaledInstance(size * 2, size * 2, Image.SCALE_AREA_AVERAGING),
                    portrait.getScaledInstance(size * 3, size * 3, Image.SCALE_AREA_AVERAGING)));
        }
        return icons[i];
    }
}
