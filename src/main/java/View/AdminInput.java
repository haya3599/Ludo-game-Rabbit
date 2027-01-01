package View;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

/** A labelled, rounded input with space for an accessible inline message. */
class AdminInput extends JPanel {
    private static final Color INVALID = new Color(243, 67, 83);
    private static final Icon ALERT = new Icon() {
        @Override public int getIconWidth() { return 16; }
        @Override public int getIconHeight() { return 16; }

        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(x, y);
            g.setColor(AdminForms.ERROR);
            g.fillOval(0, 0, 16, 16);
            g.setColor(AdminViews.PURPLE);
            g.fillRoundRect(7, 3, 2, 6, 2, 2);
            g.fillOval(7, 11, 2, 2);
            g.dispose();
        }
    };

    private final JTextField input;
    private final JTextArea message;
    private final JLabel alert = new JLabel();
    private boolean invalid;
    final JPanel control = new JPanel(new BorderLayout()) {
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(AdminViews.CREAM);
            g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 14, 14);
            g.setColor(invalid ? INVALID : input.hasFocus() ? AdminViews.GOLD : AdminViews.OUTLINE);
            g.setStroke(new BasicStroke(invalid ? 3 : 2));
            g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 14, 14);
            g.dispose();
        }
    };

    AdminInput(String title, JTextField input, JTextArea message) {
        super(new BorderLayout(0, 5));
        this.input = input;
        this.message = message;
        setOpaque(false);
        AdminViews.field(input);
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        control.setOpaque(false);
        control.setBorder(BorderFactory.createEmptyBorder(6, 3, 6, 3));
        control.add(input);
        JLabel label = AdminViews.forField(title, input);
        label.setFont(AdminViews.BODY.deriveFont(Font.BOLD));
        add(label, BorderLayout.NORTH);
        add(control, BorderLayout.CENTER);
        JPanel feedback = QuestionUi.transparent(new BorderLayout(7, 0));
        alert.setPreferredSize(new Dimension(ALERT.getIconWidth(), ALERT.getIconHeight()));
        feedback.add(alert, BorderLayout.WEST);
        feedback.add(message, BorderLayout.CENTER);
        add(feedback, BorderLayout.SOUTH);
        input.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { control.repaint(); }
            @Override public void focusLost(FocusEvent event) { control.repaint(); }
        });
        input.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { edited(); }
            @Override public void removeUpdate(DocumentEvent event) { edited(); }
            @Override public void changedUpdate(DocumentEvent event) { edited(); }
        });
    }

    void edited() {
        if (invalid || alert.getIcon() != null) {
            error(null);
        }
    }

    void error(String text) {
        mark(text);
        notice(text);
    }

    void mark(String text) {
        invalid = text != null;
        input.getAccessibleContext().setAccessibleDescription(text);
        control.repaint();
    }

    void notice(String text) {
        alert.setIcon(text == null ? null : ALERT);
        alert.getAccessibleContext().setAccessibleName(text == null ? null : "Error");
        message.setForeground(AdminForms.ERROR);
        message.setText(text);
        input.getAccessibleContext().setAccessibleDescription(text);
    }
}
