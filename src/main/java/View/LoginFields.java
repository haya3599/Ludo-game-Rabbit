package View;

import Model.AdminService.AccessDenied;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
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
import java.nio.CharBuffer;
import java.util.Locale;
import java.util.regex.Pattern;

/** The two sign-in fields share a single error when the credentials are rejected. */
final class LoginFields extends JPanel {
    private static final Color INVALID = new Color(243, 67, 83);
    private static final String INCORRECT = "The email or password is incorrect.";
    private static final String RETRY = "Too many unsuccessful attempts. Wait a moment and try again.";
    // Match the address format accepted at account creation, without querying the account store.
    private static final String DOMAIN_LABEL = "[a-z0-9](?:[a-z0-9-]*[a-z0-9])?";
    private static final Pattern EMAIL = Pattern.compile(
            "[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@" + DOMAIN_LABEL + "(?:\\." + DOMAIN_LABEL + ")+");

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

    final JTextField email = new JTextField(26);
    final JPasswordField password = new JPasswordField(18);
    private final char mask = password.getEchoChar();
    private final JButton visibility = UiKit.button("Show password", AdminViews.CREAM, AdminViews.PURPLE);
    private final Field address = new Field("Email", email, AdminForms.note("", AdminForms.ERROR, 1, 36));
    private final Field secret;
    private boolean rejected;

    LoginFields(JTextArea status) {
        super(new BorderLayout(0, 10));
        setOpaque(false);
        // Progress, service errors and password feedback occupy the same line.
        status.setRows(1);
        secret = new Field("Password", password, status);
        visibility.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, AdminViews.OUTLINE),
                BorderFactory.createEmptyBorder(0, 12, 0, 12)));
        visibility.setContentAreaFilled(false);
        visibility.setFocusPainted(true);
        visibility.setFont(AdminViews.BODY.deriveFont(Font.BOLD, 14f));
        // Reserve the wider label plus room for font rounding on scaled displays.
        Dimension size = visibility.getPreferredSize();
        size.width += 12;
        visibility.setPreferredSize(size);
        visibility.addActionListener(event -> setPasswordVisible(password.echoCharIsSet()));
        secret.control.add(visibility, BorderLayout.EAST);
        add(address, BorderLayout.NORTH);
        add(secret, BorderLayout.CENTER);
    }

    @Override public void addNotify() {
        super.addNotify();
        SwingUtilities.invokeLater(email::requestFocusInWindow);
    }

    private void setPasswordVisible(boolean visible) {
        password.setEchoChar(visible ? '\0' : mask);
        visibility.setText(visible ? "Hide password" : "Show password");
    }

    boolean validateInput(String emailText, char[] passwordText) {
        rejected = false;
        String normalized = emailText.strip().toLowerCase(Locale.ROOT);
        String emailError = null;
        if (normalized.isEmpty()) {
            emailError = "Enter your email address.";
        } else if (normalized.length() > 254 || !EMAIL.matcher(normalized).matches()) {
            emailError = "Enter a valid email address.";
        }
        boolean missingPassword = CharBuffer.wrap(passwordText).chars().allMatch(Character::isWhitespace);
        address.error(emailError);
        secret.error(missingPassword ? "Enter your password." : null);
        if (emailError != null || missingPassword) {
            (emailError != null ? email : password).requestFocusInWindow();
            return false;
        }
        return true;
    }

    void setBusy(boolean busy) {
        if (busy) {
            setPasswordVisible(false);
            password.setText("");
        }
        email.setEditable(!busy);
        password.setEditable(!busy);
        visibility.setEnabled(!busy);
    }

    void showFailure(Throwable failure) {
        // The service uses AccessDenied for both throttling and rejected credentials.
        // Only the known retry notice may pass through from an authentication failure.
        if (failure instanceof AccessDenied && RETRY.equals(failure.getMessage())) {
            secret.notice(RETRY);
        } else if (failure instanceof SecurityException) {
            rejected = true;
            address.mark(INCORRECT);
            secret.error(INCORRECT);
        } else {
            secret.notice("Could not sign in. Please try again.");
        }
        password.requestFocusInWindow();
    }

    private final class Field extends JPanel {
        private final JTextField input;
        private final JTextArea message;
        private final JLabel alert = new JLabel();
        private boolean invalid;
        private final JPanel control = new JPanel(new BorderLayout()) {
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

        Field(String title, JTextField input, JTextArea message) {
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

        private void edited() {
            if (rejected) {
                rejected = false;
                address.error(null);
                secret.error(null);
            } else if (invalid || alert.getIcon() != null) {
                error(null);
            }
        }

        private void error(String text) {
            mark(text);
            notice(text);
        }

        private void mark(String text) {
            invalid = text != null;
            input.getAccessibleContext().setAccessibleDescription(text);
            control.repaint();
        }

        private void notice(String text) {
            alert.setIcon(text == null ? null : ALERT);
            alert.getAccessibleContext().setAccessibleName(text == null ? null : "Error");
            message.setForeground(AdminForms.ERROR);
            message.setText(text);
            input.getAccessibleContext().setAccessibleDescription(text);
        }
    }
}
