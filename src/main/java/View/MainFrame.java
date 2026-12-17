package View;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.HashMap;
import java.util.Map;

/**
 * The single application window. Screens are swapped with a card layout.
 */
public final class MainFrame extends JFrame {
    private static final Dimension DEFAULT_MINIMUM = new Dimension(1020, 740);

    private final CardLayout cards = new CardLayout();
    private final JPanel container = new JPanel(cards);
    private final Map<String, JComponent> screens = new HashMap<>();

    public MainFrame() {
        this(null);
    }

    public MainFrame(AudioManager audio) {
        super("Ludo Educational Game");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setContentPane(audio == null ? container : new ButtonFeedback(audio).decorate(container));
        setMinimumSize(DEFAULT_MINIMUM);
        setSize(1180, 820);
        setLocationRelativeTo(null);
    }

    public void addOrReplace(String id, JComponent screen) {
        JComponent previous = screens.put(id, screen);
        if (previous != null) {
            container.remove(previous);
        }
        container.add(screen, id);
        container.revalidate();
        container.repaint();
    }

    public boolean hasScreen(String id) {
        return screens.containsKey(id);
    }

    public void removeScreen(String id) {
        JComponent screen = screens.remove(id);
        if (screen != null) {
            container.remove(screen);
            container.revalidate();
            container.repaint();
        }
    }

    public void showScreen(String id) {
        JComponent selected = screens.get(id);
        if (selected == null) {
            return;
        }
        for (JComponent screen : screens.values()) {
            screen.setVisible(screen == selected);
        }
        container.setComponentZOrder(selected, 0);
        cards.show(container, id);
        selected.setVisible(true);
        if (selected instanceof QuestionManagementScreen) {
            fitQuestionWorkspace(selected.getMinimumSize());
        } else if (!DEFAULT_MINIMUM.equals(getMinimumSize())) {
            setMinimumSize(DEFAULT_MINIMUM);
        }
        container.revalidate();
        container.repaint();
    }

    private void fitQuestionWorkspace(Dimension preferredMinimum) {
        Rectangle work = workingBounds(getGraphicsConfiguration());
        Dimension minimum = new Dimension(Math.min(preferredMinimum.width, work.width),
                Math.min(preferredMinimum.height, work.height));
        if (!minimum.equals(getMinimumSize())) {
            setMinimumSize(minimum);
        }
        if ((getExtendedState() & MAXIMIZED_BOTH) == MAXIMIZED_BOTH) {
            return;
        }
        int width = Math.min(getWidth(), work.width);
        int height = Math.min(getHeight(), work.height);
        int x = Math.max(work.x, Math.min(getX(), work.x + work.width - width));
        int y = Math.max(work.y, Math.min(getY(), work.y + work.height - height));
        if (width != getWidth() || height != getHeight() || x != getX() || y != getY()) {
            setBounds(x, y, width, height);
        }
    }

    static Rectangle workingBounds(GraphicsConfiguration configuration) {
        Rectangle bounds = configuration.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        return new Rectangle(bounds.x + insets.left, bounds.y + insets.top,
                bounds.width - insets.left - insets.right, bounds.height - insets.top - insets.bottom);
    }
}
