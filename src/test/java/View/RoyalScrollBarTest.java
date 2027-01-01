package View;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class RoyalScrollBarTest {
    @Test
    void bothAxesUseGoldThumbsAndRetainKeyboardAndArrowActions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (int axis : new int[]{JScrollBar.VERTICAL, JScrollBar.HORIZONTAL}) {
                JScrollBar bar = new JScrollBar(axis, 40, 20, 0, 100);
                bar.setUI(new RoyalScrollBarUI());
                boolean vertical = axis == JScrollBar.VERTICAL;
                bar.setSize(vertical ? 17 : 220, vertical ? 220 : 17);
                bar.doLayout();
                var image = new BufferedImage(bar.getWidth(), bar.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = image.createGraphics();
                try {
                    bar.paint(graphics);
                } finally {
                    graphics.dispose();
                }
                Color thumb = new Color(image.getRGB(bar.getWidth() / 2, bar.getHeight() / 2));
                assertTrue(thumb.getRed() > 190 && thumb.getGreen() > thumb.getBlue());
                Color track = new Color(image.getRGB(vertical ? 8 : 32, vertical ? 32 : 8));
                assertTrue(track.getBlue() > track.getRed() && track.getRed() < 60);
                assertEquals(2, Arrays.stream(bar.getComponents()).filter(JButton.class::isInstance)
                        .filter(b -> b.getAccessibleContext().getAccessibleName().startsWith("Scroll ")).count());
                Action forward = bar.getActionMap().get("positiveUnitIncrement");
                assertNotNull(forward);
                forward.actionPerformed(new java.awt.event.ActionEvent(bar, 0, "next"));
                assertTrue(bar.getValue() > 40);
            }
        });
    }

    @Test
    void questionEditorKeepsItsScrollIncrement() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var bar = QuestionUi.scroll(new JTextArea(), Color.BLACK).getVerticalScrollBar();
            assertInstanceOf(RoyalScrollBarUI.class, bar.getUI());
            assertEquals(14, bar.getUnitIncrement());
        });
    }
}
