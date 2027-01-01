package View;

import Model.AdminService.AccessDenied;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.nio.CharBuffer;
import java.util.Locale;
import java.util.regex.Pattern;

/** The two sign-in fields share a single error when the credentials are rejected. */
final class LoginFields extends JPanel {
    private static final String INCORRECT = "The email or password is incorrect.";
    private static final String RETRY = "Too many unsuccessful attempts. Wait a moment and try again.";
    // Match the address format accepted at account creation, without querying the account store.
    private static final String DOMAIN_LABEL = "[a-z0-9](?:[a-z0-9-]*[a-z0-9])?";
    private static final Pattern EMAIL = Pattern.compile(
            "[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@" + DOMAIN_LABEL + "(?:\\." + DOMAIN_LABEL + ")+");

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

    private final class Field extends AdminInput {
        Field(String title, JTextField input, JTextArea message) {
            super(title, input, message);
        }

        @Override void edited() {
            if (rejected) {
                rejected = false;
                address.error(null);
                secret.error(null);
            } else {
                super.edited();
            }
        }
    }
}
