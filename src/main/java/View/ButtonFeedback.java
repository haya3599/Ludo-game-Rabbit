package View;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLayer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.plaf.LayerUI;
import java.awt.*;
import java.awt.event.ActionListener;
import java.awt.event.ContainerEvent;
import java.awt.event.ContainerListener;
import java.util.IdentityHashMap;
import java.util.Map;

/** Adds temporary feedback to existing buttons without changing their layout or painters. */
final class ButtonFeedback extends LayerUI<JPanel> implements ContainerListener {
    private final AudioManager audio;
    private final Map<AbstractButton, Listeners> attached = new IdentityHashMap<>();
    private JLayer<JPanel> layer;

    private record Listeners(ChangeListener change, ActionListener action) { }

    ButtonFeedback(AudioManager audio) {
        this.audio = audio;
    }

    JLayer<JPanel> decorate(JPanel panel) {
        layer = new JLayer<>(panel, this);
        track(panel);
        return layer;
    }

    private void track(Component component) {
        if (component instanceof AbstractButton button) {
            button.setRolloverEnabled(true);
            ChangeListener change = event -> {
                if (button.isShowing()) layer.repaint(bounds(button));
            };
            ActionListener action = event -> {
                if (button.isShowing()) audio.play(AudioManager.Sound.CLICK);
            };
            button.addChangeListener(change);
            button.addActionListener(action);
            attached.put(button, new Listeners(change, action));
        }
        if (component instanceof Container container) {
            container.addContainerListener(this);
            for (Component child : container.getComponents()) track(child);
        }
    }

    private void untrack(Component component) {
        if (component instanceof AbstractButton button) {
            Listeners listeners = attached.remove(button);
            if (listeners != null) {
                button.removeChangeListener(listeners.change());
                button.removeActionListener(listeners.action());
            }
        }
        if (component instanceof Container container) {
            container.removeContainerListener(this);
            for (Component child : container.getComponents()) untrack(child);
        }
    }

    @Override public void componentAdded(ContainerEvent event) { track(event.getChild()); }
    @Override public void componentRemoved(ContainerEvent event) { untrack(event.getChild()); }

    @Override
    public void paint(Graphics graphics, JComponent component) {
        super.paint(graphics, component);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (AbstractButton button : attached.keySet()) {
            if (!button.isShowing() || !button.isEnabled()) continue;
            boolean pressed = button.getModel().isArmed() && button.getModel().isPressed();
            if (!pressed && !button.getModel().isRollover()) continue;
            Rectangle bounds = bounds(button);
            int padding = Math.min(9, bounds.width / 7);
            g.setColor(BoardEffects.withAlpha(BoardEffects.GOLD, pressed ? 190 : 106));
            g.setStroke(new BasicStroke(pressed ? 2.2f : 1.6f));
            g.draw(BoardEffects.outline(bounds.x + padding, bounds.y + 4,
                    bounds.width - 2 * padding, bounds.height - 8, Math.min(28, bounds.height / 2)));
        }
        g.dispose();
    }

    private Rectangle bounds(AbstractButton button) {
        return SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), layer);
    }
}
