package View;

import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.beans.PropertyChangeListener;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class RoyalDialogSupport {
    private static final Object KEYBOARD_ACTION = new Object();

    private RoyalDialogSupport() {}

    static Rectangle usableBounds(Component parent) {
        GraphicsConfiguration screen = parent.getGraphicsConfiguration();
        if (screen == null) {
            return GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        }
        Rectangle bounds = new Rectangle(screen.getBounds());
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        bounds.x += insets.left;
        bounds.y += insets.top;
        bounds.width -= insets.left + insets.right;
        bounds.height -= insets.top + insets.bottom;
        return bounds;
    }

    static int contentWidth(Rectangle bounds, int preferred) {
        return Math.min(preferred, bounds.width - 24 - scrollbarWidth());
    }

    private static int scrollbarWidth() {
        return new JScrollBar().getPreferredSize().width;
    }

    static void fit(JDialog dialog, JPanel content, Rectangle bounds, int width, int height, Color background) {
        int viewportHeight = Math.min(height, bounds.height - 24);
        content.setPreferredSize(new Dimension(width, height));
        if (height > viewportHeight) {
            JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_ALWAYS,
                    JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setBorder(null);
            scroll.setFocusable(false);
            scroll.getVerticalScrollBar().setFocusable(false);
            scroll.getVerticalScrollBar().setUnitIncrement(24);
            scroll.getViewport().setBackground(background);
            scroll.setPreferredSize(new Dimension(width + scrollbarWidth(), viewportHeight));
            dialog.setContentPane(scroll);
        } else {
            dialog.setContentPane(content);
        }
        dialog.pack();
        dialog.setLocationRelativeTo(dialog.getOwner());
        dialog.setLocation(Math.max(bounds.x, Math.min(dialog.getX(), bounds.x + bounds.width - dialog.getWidth())),
                Math.max(bounds.y, Math.min(dialog.getY(), bounds.y + bounds.height - dialog.getHeight())));
    }

    static void focusOrder(JDialog dialog, List<? extends JComponent> order) {
        if (dialog.getContentPane() instanceof JScrollPane scroll) {
            for (JComponent target : order) {
                bindPageScroll(target, scroll.getVerticalScrollBar(), "PAGE_UP", -1);
                bindPageScroll(target, scroll.getVerticalScrollBar(), "PAGE_DOWN", 1);
            }
        }
        dialog.setFocusTraversalPolicy(new FocusTraversalPolicy() {
            private Component move(Component from, int direction) {
                int index = from == null ? -1 : order.indexOf(from);
                for (int i = 0; i < order.size(); i++) {
                    index = Math.floorMod(index + direction, order.size());
                    JComponent target = order.get(index);
                    if (target.isVisible() && target.isEnabled() && target.isFocusable()) return target;
                }
                return null;
            }

            @Override public Component getComponentAfter(Container container, Component from) { return move(from, 1); }
            @Override public Component getComponentBefore(Container container, Component from) { return move(from, -1); }
            @Override public Component getFirstComponent(Container container) { return move(null, 1); }
            @Override public Component getLastComponent(Container container) { return move(order.get(0), -1); }
            @Override public Component getDefaultComponent(Container container) { return getFirstComponent(container); }
        });
    }

    private static void bindPageScroll(JComponent component, JScrollBar bar, String key, int direction) {
        String action = "royalScroll" + key;
        component.getInputMap().put(KeyStroke.getKeyStroke(key), action);
        component.getActionMap().put(action, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                bar.setValue(bar.getValue() + direction * bar.getBlockIncrement(direction));
            }
        });
    }

    static void trackFocus(JComponent component) {
        component.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) {
                component.scrollRectToVisible(new Rectangle(component.getSize()));
                component.repaint();
            }

            @Override public void focusLost(FocusEvent event) {
                component.repaint();
            }
        });
    }

    static void readableText(JTextArea text, Color focusColor) {
        KeyboardFocusManager keyboard = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        text.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS,
                keyboard.getDefaultFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS));
        text.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS,
                keyboard.getDefaultFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS));
        Border resting = BorderFactory.createEmptyBorder(2, 2, 2, 2);
        text.setBorder(resting);
        trackFocus(text);
        if (focusColor == null) return;
        Border focused = BorderFactory.createLineBorder(focusColor, 2);
        text.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { text.setBorder(focused); }
            @Override public void focusLost(FocusEvent event) { text.setBorder(resting); }
        });
    }

    static JTextArea wrappedText(String text, Font font, Color color) {
        JTextArea area = new JTextArea(text);
        area.setFont(font);
        area.setForeground(color);
        area.setOpaque(false);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    static void sizeText(JTextArea text, int width) {
        // A one-pixel height leaves no editor rectangle once the focus border is included.
        text.setSize(Math.max(1, width), Short.MAX_VALUE);
        Dimension size = text.getPreferredSize();
        text.setPreferredSize(new Dimension(text.getWidth(), size.height));
        text.setSize(text.getPreferredSize());
    }

    static void action(AbstractButton button, String description) {
        if (button instanceof JButton pushButton) pushButton.setDefaultCapable(false);
        button.getAccessibleContext().setAccessibleDescription(description);
        button.putClientProperty(KEYBOARD_ACTION, Boolean.TRUE);
        trackFocus(button);
    }

    static void show(Component parent, JDialog dialog) {
        KeyboardFocusManager keyboard = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        KeyboardHandoff handoff = parent instanceof GameScreen screen ? screen.royalKeyboardHandoff() : null;
        ActivationKeys activation = handoff == null ? new ActivationKeys() : handoff.resume();
        activation.windowFocusChanged(isOwnedBy(keyboard.getFocusedWindow(), dialog));
        PropertyChangeListener focusChanged = event -> activation.cancelTarget(event.getOldValue());
        PropertyChangeListener windowChanged = event ->
                activation.windowFocusChanged(isOwnedBy((Window) event.getNewValue(), dialog));
        KeyEventDispatcher keys = event -> {
            int key = event.getKeyCode();
            if (key != KeyEvent.VK_ENTER && key != KeyEvent.VK_SPACE && key != KeyEvent.VK_TAB) return false;
            Component focused = keyboard.getFocusOwner();
            AbstractButton button = focused instanceof AbstractButton candidate
                    && Boolean.TRUE.equals(candidate.getClientProperty(KEYBOARD_ACTION)) ? candidate : null;
            Window window = focused == null ? null : SwingUtilities.getWindowAncestor(focused);
            boolean inDialog = isOwnedBy(window, dialog);

            // Swing's toggle-group traversal jumps past answers. Follow the dialog order instead.
            if (key == KeyEvent.VK_TAB) {
                int modifiers = event.getModifiersEx();
                if (!inDialog || button == null || (modifiers & ~InputEvent.SHIFT_DOWN_MASK) != 0) return false;
                if (event.getID() == KeyEvent.KEY_PRESSED) {
                    activation.cancelTargets();
                    FocusTraversalPolicy policy = window.getFocusTraversalPolicy();
                    Component next = modifiers == 0 ? policy.getComponentAfter(window, button)
                            : policy.getComponentBefore(window, button);
                    if (next != null) next.requestFocusInWindow();
                }
                event.consume();
                return true;
            }

            if (event.getID() == KeyEvent.KEY_PRESSED && inDialog) {
                activation.press(key, event.getModifiersEx() == 0 ? button : null);
            } else if (event.getID() == KeyEvent.KEY_RELEASED) {
                AbstractButton target = activation.release(key);
                if (inDialog && target != null && target == button && target.isShowing() && target.isEnabled()) {
                    target.doClick(0);
                }
            }
            // Leave ordinary text fields and native mouse/accessibility activation alone.
            if (!inDialog || button == null) return false;
            event.consume();
            return true;
        };
        keyboard.addPropertyChangeListener("focusOwner", focusChanged);
        keyboard.addPropertyChangeListener("focusedWindow", windowChanged);
        keyboard.addKeyEventDispatcher(keys);
        try {
            RoyalEventDialog.showDimmed(parent, dialog);
        } finally {
            keyboard.removeKeyEventDispatcher(keys);
            keyboard.removePropertyChangeListener("focusedWindow", windowChanged);
            keyboard.removePropertyChangeListener("focusOwner", focusChanged);
            if (handoff != null) handoff.pause(keyboard);
        }
    }

    static final class KeyboardHandoff {
        private final ActivationKeys activation = new ActivationKeys();
        private KeyboardFocusManager watching;
        private boolean closed;
        private final KeyEventDispatcher releases = event -> {
            if (event.getID() == KeyEvent.KEY_RELEASED) {
                activation.release(event.getKeyCode());
                if (!activation.hasReleaseGuards()) stopWatching();
            }
            return false;
        };

        ActivationKeys resume() {
            stopWatching();
            return activation;
        }

        void pause(KeyboardFocusManager keyboard) {
            if (closed) {
                activation.clear();
                return;
            }
            activation.windowFocusChanged(false);
            // No dialog owns the keys during board animations. Observe releases without consuming input.
            if (activation.hasReleaseGuards()) {
                watching = keyboard;
                watching.addKeyEventDispatcher(releases);
            }
        }

        void close() {
            closed = true;
            stopWatching();
            activation.clear();
        }

        private void stopWatching() {
            if (watching == null) return;
            watching.removeKeyEventDispatcher(releases);
            watching = null;
        }
    }

    static final class ActivationKeys {
        // A null target tracks a held key without permitting activation after a focus transfer.
        private final Map<Integer, AbstractButton> held = new HashMap<>();
        private final Set<Integer> awaitingRelease = new HashSet<>();
        private boolean windowFocused;

        void press(int key, AbstractButton target) {
            if (windowFocused && !awaitingRelease.contains(key) && !held.containsKey(key)) {
                held.put(key, target);
            }
        }

        AbstractButton release(int key) {
            awaitingRelease.remove(key);
            return held.remove(key);
        }

        boolean hasReleaseGuards() {
            return !awaitingRelease.isEmpty();
        }

        void clear() {
            windowFocused = false;
            held.clear();
            awaitingRelease.clear();
        }

        void cancelTarget(Object previous) {
            held.replaceAll((key, target) -> target == previous ? null : target);
        }

        void cancelTargets() {
            held.replaceAll((key, target) -> null);
        }

        void windowFocusChanged(boolean focused) {
            windowFocused = focused;
            if (!focused) {
                // AWT does not distinguish a new press from a repeat after focus returns.
                // Require a release for each affected key before it can arm another action.
                awaitingRelease.addAll(held.keySet());
                held.clear();
            }
        }
    }

    private static boolean isOwnedBy(Window window, Window owner) {
        for (Window current = window; current != null; current = current.getOwner()) {
            if (current == owner) return true;
        }
        return false;
    }

    static void focusRing(Graphics2D graphics, JComponent component, Color color) {
        if (!component.hasFocus()) return;
        graphics.setColor(color);
        graphics.setStroke(new BasicStroke(2f));
        graphics.drawRoundRect(5, 5, component.getWidth() - 11, component.getHeight() - 11, 12, 12);
    }
}
