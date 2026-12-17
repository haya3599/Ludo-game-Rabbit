package View;

import Model.Difficulty;
import Model.LudoDatabase.StorageException;
import Model.Question;
import Model.Role;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Swing forms collect input while the controller owns operations and navigation. */
public final class AdminForms {
    private static final Color ERROR = new Color(255, 170, 177);
    private static final String PASSWORD_HINT = "Use a password of 12 to 128 characters.";

    private AdminForms() {}

    @FunctionalInterface
    public interface Login<T> {
        T submit(String name, String email, char[] password);
    }

    @FunctionalInterface
    public interface ChangePassword<T> {
        T submit(char[] current, char[] replacement);
    }

    @FunctionalInterface
    public interface AddAdministrator {
        void submit(String name, String email, Role role, char[] temporaryPassword);
    }

    public static JPanel setupRequired(Runnable home) {
        JPanel navigation = AdminViews.flow(FlowLayout.RIGHT);
        navigation.add(AdminViews.button("Back to Home", false, home));
        JPanel screen = AdminViews.page("Admin Login", "Question Management", navigation);
        JPanel card = new JPanel(new BorderLayout(0, 14));
        AdminViews.panelStyle(card);
        card.add(AdminViews.title("Administrator setup required", 24), BorderLayout.NORTH);
        card.add(note("The installation owner can launch Ludo with --setup-admin to create the first Super Admin.",
                AdminViews.CREAM, 2, 44), BorderLayout.CENTER);
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(card);
        screen.add(center, BorderLayout.CENTER);
        return screen;
    }

    public static <T> JPanel login(boolean setup, Login<T> action, Consumer<T> signedIn, Runnable home) {
        Form form = new Form();
        JTextField name = new JTextField(25);
        JTextField email = new JTextField(25);
        JPasswordField password = new JPasswordField(25);
        JPasswordField confirmation = new JPasswordField(25);
        JCheckBox showPassword = new JCheckBox("Show password");
        if (setup) {
            form.add("Name", name);
        }
        form.add("Email", email);
        form.add("Password", password);
        if (setup) {
            form.add("Confirm password", confirmation);
        } else {
            char mask = password.getEchoChar();
            showPassword.addItemListener(event -> password.setEchoChar(showPassword.isSelected() ? '\0' : mask));
            form.addOption(showPassword);
        }
        form.actions(setup ? "Create Super Admin" : "Sign In", "Back to Home", () -> {
            String displayName = name.getText();
            String address = email.getText();
            char[] secret = take(password);
            showPassword.setSelected(false);
            char[] copy = setup ? take(confirmation) : null;
            form.work(() -> {
                try {
                    if (setup) {
                        confirmPassword(secret, copy);
                    }
                    return action.submit(displayName, address, secret);
                } finally {
                    wipe(secret, copy);
                }
            }, signedIn);
        }, home);
        form.enterFrom(setup ? confirmation : password);
        return formPage("Admin Login", setup ? "First-time setup" : "Question Management",
                setup ? "Create the initial Super Admin for this local installation." : "Sign in as an administrator.",
                setup ? PASSWORD_HINT : null, form);
    }

    public static <T> JPanel changePassword(boolean temporary, ChangePassword<T> action, Consumer<T> changed,
                                           Runnable back) {
        Form form = new Form();
        JPasswordField current = new JPasswordField(25);
        JPasswordField replacement = new JPasswordField(25);
        JPasswordField confirmation = new JPasswordField(25);
        form.add(temporary ? "Temporary password" : "Current password", current);
        form.add("New password", replacement);
        form.add("Confirm new password", confirmation);
        form.actions("Change Password", temporary ? "Log Out" : "Back to Dashboard", () -> {
            char[] old = take(current);
            char[] secret = take(replacement);
            char[] copy = take(confirmation);
            form.work(() -> {
                try {
                    confirmPassword(secret, copy);
                    return action.submit(old, secret);
                } finally {
                    wipe(old, secret, copy);
                }
            }, changed);
        }, back);
        form.enterFrom(confirmation);
        return formPage("Change Password", temporary ? "Choose a permanent password to continue."
                : "Update the password for your administrator account.", null, PASSWORD_HINT, form);
    }

    public static void question(Component parent, Question existing, Difficulty defaultDifficulty,
                                Consumer<Question> save, Runnable saved) {
        QuestionDialogs.editor(parent, existing, defaultDifficulty, save, saved);
    }

    public static boolean confirmQuestionDelete(Component parent, Question question) {
        return QuestionDialogs.confirmDelete(parent, question);
    }

    public static void administrator(Component parent, AddAdministrator add, Runnable saved) {
        Form form = new Form();
        JTextField name = new JTextField(28);
        JTextField email = new JTextField(28);
        JPasswordField password = new JPasswordField(28);
        JComboBox<Role> role = new JComboBox<>(new Role[]{Role.ADMIN, Role.SUPER_ADMIN});
        form.add("Name", name);
        form.add("Email", email);
        form.add("Role", role);
        form.add("Temporary password", password);
        form.note(PASSWORD_HINT + " The account must change it on first sign-in.");
        JDialog dialog = dialog(parent, "Add Administrator", form.panel);
        form.actions("Create Administrator", "Cancel", () -> {
            String displayName = name.getText();
            String address = email.getText();
            Role selected = (Role) role.getSelectedItem();
            char[] secret = take(password);
            form.work(() -> {
                try {
                    add.submit(displayName, address, selected, secret);
                    return null;
                } finally {
                    wipe(secret);
                }
            }, ignored -> {
                dialog.dispose();
                saved.run();
            });
        }, dialog::dispose);
        show(dialog, form.submit);
    }

    public static void resetPassword(Component parent, String name, Consumer<char[]> reset, Runnable saved) {
        Form form = new Form();
        JPasswordField password = new JPasswordField(28);
        form.note("Set a temporary password for " + name + ".");
        form.add("Temporary password", password);
        form.note(PASSWORD_HINT + " Existing sessions for this account will end.");
        JDialog dialog = dialog(parent, "Reset Password", form.panel);
        form.actions("Reset Password", "Cancel", () -> {
            char[] secret = take(password);
            form.work(() -> {
                try {
                    reset.accept(secret);
                    return null;
                } finally {
                    wipe(secret);
                }
            }, ignored -> {
                dialog.dispose();
                saved.run();
            });
        }, dialog::dispose);
        show(dialog, form.submit);
    }

    public static boolean confirm(Component parent, String title, String message, String action) {
        boolean[] accepted = {false};
        JPanel body = new JPanel(new BorderLayout(0, 18));
        body.setOpaque(false);
        body.add(note(message, AdminViews.CREAM, 3, 42), BorderLayout.CENTER);
        JDialog dialog = dialog(parent, title, body);
        JPanel buttons = AdminViews.flow(FlowLayout.RIGHT);
        JButton cancel = AdminViews.button("Cancel", false, dialog::dispose);
        buttons.add(cancel);
        buttons.add(AdminViews.button(action, true, () -> {
            accepted[0] = true;
            dialog.dispose();
        }));
        body.add(buttons, BorderLayout.SOUTH);
        show(dialog, cancel);
        return accepted[0];
    }

    public static void attempt(Component parent, Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | SecurityException | StorageException | java.io.UncheckedIOException failure) {
            JOptionPane.showMessageDialog(parent, message(failure), "Ludo Royal Edition", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static JPanel formPage(String title, String summary, String intro, String hint, Form form) {
        JPanel screen = AdminViews.page(title, summary, AdminViews.flow(FlowLayout.RIGHT));
        JPanel card = new JPanel(new BorderLayout(0, 16));
        AdminViews.panelStyle(card);
        if (intro != null) {
            card.add(AdminViews.label(intro, AdminViews.CREAM), BorderLayout.NORTH);
        }
        card.add(form.panel, BorderLayout.CENTER);
        if (hint != null) {
            card.add(AdminViews.label(hint, AdminViews.MUTED), BorderLayout.SOUTH);
        }
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(card);
        screen.add(center, BorderLayout.CENTER);
        return screen;
    }

    private static JDialog dialog(Component parent, String title, JPanel body) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), title,
                Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel panel = new JPanel(new BorderLayout(0, 18));
        AdminViews.panelStyle(panel);
        panel.add(AdminViews.title(title, 25), BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);
        dialog.setContentPane(panel);
        return dialog;
    }

    private static void show(JDialog dialog, JButton defaultButton) {
        dialog.getRootPane().setDefaultButton(defaultButton);
        dialog.getRootPane().registerKeyboardAction(event -> {
            if (dialog.getDefaultCloseOperation() == WindowConstants.DISPOSE_ON_CLOSE) {
                dialog.dispose();
            }
        }, javax.swing.KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setLocationRelativeTo(dialog.getOwner());
        dialog.setVisible(true);
    }

    private static JTextArea note(String text, Color color, int rows, int columns) {
        JTextArea note = new JTextArea(text, rows, columns);
        note.setEditable(false);
        note.setFocusable(false);
        note.setOpaque(false);
        note.setFont(AdminViews.BODY);
        note.setForeground(color);
        note.setLineWrap(true);
        note.setWrapStyleWord(true);
        return note;
    }

    private static char[] take(JPasswordField field) {
        char[] value = field.getPassword();
        field.setText("");
        return value;
    }

    private static void confirmPassword(char[] password, char[] confirmation) {
        if (!Arrays.equals(password, confirmation)) {
            throw new IllegalArgumentException("The passwords do not match.");
        }
    }

    private static void wipe(char[]... secrets) {
        for (char[] secret : secrets) {
            if (secret != null) {
                Arrays.fill(secret, '\0');
            }
        }
    }

    static String message(Throwable failure) {
        String text = failure.getMessage();
        return text == null || text.isBlank() ? "The operation could not be completed." : text;
    }

    private static final class Form {
        private final JPanel panel = new JPanel(new GridBagLayout());
        private final JTextArea status = AdminForms.note("", ERROR, 2, 36);
        private int row;
        private JButton submit;
        private JButton cancel;

        private Form() {
            panel.setOpaque(false);
        }

        private void add(String title, JComponent field) {
            AdminViews.field(field);
            JLabel label = AdminViews.forField(title, field);
            panel.add(label, position(0));
            GridBagConstraints input = position(1);
            input.fill = GridBagConstraints.HORIZONTAL;
            input.weightx = 1;
            panel.add(field, input);
            row++;
        }

        private void note(String text) {
            wide(AdminForms.note(text, AdminViews.MUTED, 2, 36));
        }

        private void addOption(JCheckBox option) {
            option.setOpaque(false);
            option.setFont(AdminViews.BODY);
            option.setForeground(AdminViews.CREAM);
            panel.add(option, position(1));
            row++;
        }

        private void actions(String action, String cancelText, Runnable run, Runnable close) {
            submit = AdminViews.button(action, true, run);
            cancel = AdminViews.button(cancelText, false, close);
            JPanel buttons = AdminViews.flow(FlowLayout.RIGHT);
            buttons.add(cancel);
            buttons.add(submit);
            wide(buttons);
            wide(status);
        }

        private void enterFrom(JPasswordField password) {
            password.addActionListener(event -> submit.doClick());
        }

        private void error(Throwable failure) {
            status.setForeground(ERROR);
            status.setText(message(failure));
        }

        private <T> void work(Callable<T> operation, Consumer<T> success) {
            status.setForeground(AdminViews.MUTED);
            status.setText("Working…");
            submit.setEnabled(false);
            cancel.setEnabled(false);
            JDialog dialog = SwingUtilities.getWindowAncestor(panel) instanceof JDialog window ? window : null;
            if (dialog != null) {
                dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            }
            new SwingWorker<T, Void>() {
                @Override protected T doInBackground() throws Exception {
                    return operation.call();
                }

                @Override protected void done() {
                    submit.setEnabled(true);
                    cancel.setEnabled(true);
                    if (dialog != null) {
                        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
                    }
                    try {
                        T result = get();
                        if (panel.isDisplayable()) {
                            status.setText("");
                            success.accept(result);
                        }
                    } catch (ExecutionException exception) {
                        error(exception.getCause());
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        error(exception);
                    } catch (StorageException | SecurityException exception) {
                        error(exception);
                    }
                }
            }.execute();
        }

        private void wide(JComponent component) {
            GridBagConstraints constraints = position(0);
            constraints.gridwidth = 2;
            constraints.fill = GridBagConstraints.HORIZONTAL;
            panel.add(component, constraints);
            row++;
        }

        private GridBagConstraints position(int column) {
            GridBagConstraints constraints = new GridBagConstraints();
            constraints.gridx = column;
            constraints.gridy = row;
            constraints.anchor = GridBagConstraints.LINE_START;
            constraints.insets = new Insets(4, 0, 4, 12);
            return constraints;
        }
    }
}
