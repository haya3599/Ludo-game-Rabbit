package View;

import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.GridLayout;
import java.nio.CharBuffer;
import java.util.Arrays;

/** Feedback for both voluntary and required password changes. The service verifies the current password. */
final class PasswordFields extends JPanel {
    final JPasswordField current = new JPasswordField(25);
    final JPasswordField replacement = new JPasswordField(25);
    final JPasswordField confirmation = new JPasswordField(25);
    private final AdminInput oldInput;
    private final AdminInput newInput;
    private final AdminInput confirmInput;
    private final boolean temporary;
    private boolean mismatch;

    PasswordFields(boolean temporary, JTextArea status) {
        super(new GridLayout(3, 1, 0, 6));
        setOpaque(false);
        this.temporary = temporary;
        status.setRows(1);
        oldInput = new AdminInput(temporary ? "Temporary password" : "Current password", current,
                AdminForms.note("", AdminForms.ERROR, 1, 36));
        confirmInput = new AdminInput("Confirm new password", confirmation, status);
        newInput = new AdminInput("New password", replacement, AdminForms.note("", AdminForms.ERROR, 1, 36)) {
            @Override void edited() {
                super.edited();
                if (mismatch) {
                    confirmInput.error(null);
                    mismatch = false;
                }
            }
        };
        add(oldInput);
        add(newInput);
        add(confirmInput);
    }

    @Override public void addNotify() {
        super.addNotify();
        SwingUtilities.invokeLater(current::requestFocusInWindow);
    }

    boolean validateInput(char[] old, char[] secret) {
        String oldError = old.length == 0
                ? (temporary ? "Enter your temporary password." : "Enter your current password.") : null;
        int length = Character.codePointCount(secret, 0, secret.length);
        String newError = null;
        if (CharBuffer.wrap(secret).chars().allMatch(Character::isWhitespace)) {
            newError = "Enter a new password.";
        } else if (length < 12 || length > 128) {
            newError = "Use a password of 12 to 128 characters.";
        }
        char[] copy = confirmation.getPassword();
        boolean missing = copy.length == 0;
        try {
            mismatch = !missing && !Arrays.equals(secret, copy);
        } finally {
            Arrays.fill(copy, '\0');
        }
        String confirmError = missing ? "Confirm your new password." : mismatch ? "The passwords do not match." : null;
        oldInput.error(oldError);
        newInput.error(newError);
        confirmInput.error(confirmError);
        if (oldError != null || newError != null || confirmError != null) {
            (oldError != null ? current : newError != null ? replacement : confirmation).requestFocusInWindow();
            return false;
        }
        return true;
    }

    void showFailure(Throwable failure) {
        if (failure instanceof SecurityException && "The current password is incorrect.".equals(failure.getMessage())) {
            oldInput.error(temporary ? "The temporary password is incorrect." : failure.getMessage());
            current.requestFocusInWindow();
        } else if (failure instanceof IllegalArgumentException) {
            newInput.error(AdminForms.message(failure));
            replacement.requestFocusInWindow();
        } else {
            confirmInput.notice("Could not change the password. Please try again.");
            current.requestFocusInWindow();
        }
    }

    void setBusy(boolean busy) {
        current.setEditable(!busy);
        replacement.setEditable(!busy);
        confirmation.setEditable(!busy);
    }

    void clear() {
        current.setText("");
        replacement.setText("");
        confirmation.setText("");
    }
}
