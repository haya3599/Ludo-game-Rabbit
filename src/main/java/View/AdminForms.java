package View;

import Model.Difficulty;
import Model.LudoDatabase.StorageException;
import Model.Question;
import Model.Role;

import javax.swing.BorderFactory;
import javax.swing.JButton;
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
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Swing forms collect input while the controller owns operations and navigation. */
public final class AdminForms {
    static final Color ERROR = new Color(255, 170, 177);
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
        if (!setup) {
            return signIn(action, signedIn, home);
        }
        Form form = new Form();
        JTextField name = new JTextField(25);
        JTextField email = new JTextField(25);
        JPasswordField password = new JPasswordField(25);
        JPasswordField confirmation = new JPasswordField(25);
        form.add("Name", name);
        form.add("Email", email);
        form.add("Password", password);
        form.add("Confirm password", confirmation);
        form.actions("Create Super Admin", "Back to Home", () -> {
            String displayName = name.getText();
            String address = email.getText();
            char[] secret = take(password);
            char[] copy = take(confirmation);
            form.work(() -> {
                try {
                    confirmPassword(secret, copy);
                    return action.submit(displayName, address, secret);
                } finally {
                    wipe(secret, copy);
                }
            }, signedIn);
        }, home);
        form.enterFrom(confirmation);
        return formPage("Admin Login", "First-time setup",
                "Create the initial Super Admin for this local installation.", PASSWORD_HINT, form);
    }

    private static <T> JPanel signIn(Login<T> action, Consumer<T> signedIn, Runnable home) {
        Form form = new Form();
        LoginFields fields = new LoginFields(form.status);
        form.cancel = QuestionUi.button("Back to Home", null, QuestionUi.Tone.SECONDARY, home);
        form.submit = QuestionUi.button("Sign In", null, QuestionUi.Tone.GOLD, () -> {
            String address = fields.email.getText();
            char[] secret = fields.password.getPassword();
            if (!fields.validateInput(address, secret)) {
                wipe(secret);
                return;
            }
            fields.setBusy(true);
            form.work(() -> {
                try {
                    return action.submit("", address, secret);
                } finally {
                    wipe(secret);
                }
            }, result -> {
                fields.setBusy(false);
                signedIn.accept(result);
            }, failure -> {
                fields.setBusy(false);
                fields.showFailure(failure);
            });
        });
        form.enterFrom(fields.email);
        form.enterFrom(fields.password);

        JPanel buttons = QuestionUi.transparent(new GridLayout(1, 2, 12, 0));
        buttons.add(form.cancel);
        buttons.add(form.submit);
        form.panel.setLayout(new BorderLayout(0, 14));
        form.panel.add(fields, BorderLayout.CENTER);
        form.panel.add(buttons, BorderLayout.SOUTH);
        JPanel card = QuestionUi.rounded(new BorderLayout(0, 20), new Color(60, 32, 85),
                AdminViews.PANEL, AdminViews.OUTLINE, 24, true);
        card.setBorder(BorderFactory.createEmptyBorder(26, 30, 32, 30));
        card.add(AdminViews.title("Sign in as an administrator", 22), BorderLayout.NORTH);
        card.add(form.panel, BorderLayout.CENTER);
        return cardPage("Admin Login", "Question Management", card);
    }

    public static <T> JPanel changePassword(boolean temporary, ChangePassword<T> action, Consumer<T> changed,
                                           Runnable back) {
        Form form = new Form();
        PasswordFields fields = new PasswordFields(temporary, form.status);
        form.cancel = QuestionUi.button(temporary ? "Log Out" : "Back to Dashboard",
                temporary ? QuestionUi.Symbol.LOG_OUT : QuestionUi.Symbol.DASHBOARD, QuestionUi.Tone.SECONDARY, () -> {
                    fields.clear();
                    back.run();
                });
        form.submit = QuestionUi.button("Change Password", QuestionUi.Symbol.LOCK, QuestionUi.Tone.GOLD, () -> {
            char[] old = fields.current.getPassword();
            char[] secret = fields.replacement.getPassword();
            if (!fields.validateInput(old, secret)) {
                wipe(old, secret);
                return;
            }
            fields.clear();
            fields.setBusy(true);
            form.work(() -> {
                try {
                    return action.submit(old, secret);
                } finally {
                    wipe(old, secret);
                }
            }, result -> {
                fields.setBusy(false);
                changed.accept(result);
            }, failure -> {
                fields.setBusy(false);
                form.status.setText("");
                fields.showFailure(failure);
            });
        });
        form.enterFrom(fields.current);
        form.enterFrom(fields.replacement);
        form.enterFrom(fields.confirmation);
        JPanel controls = QuestionUi.transparent(new GridLayout(1, 2, 12, 0));
        controls.add(form.cancel);
        controls.add(form.submit);
        form.panel.setLayout(new BorderLayout(0, 12));
        form.panel.add(fields);
        form.panel.add(controls, BorderLayout.SOUTH);

        JPanel card = QuestionUi.rounded(new BorderLayout(0, 16), new Color(60, 36, 88),
                QuestionUi.SURFACE, AdminViews.OUTLINE, 26, true);
        card.setBorder(BorderFactory.createEmptyBorder(22, 30, 27, 30));
        JPanel heading = QuestionUi.transparent(new BorderLayout(0, 6));
        JLabel title = AdminViews.title("Change Password", 25);
        title.setIcon(QuestionUi.icon(QuestionUi.Symbol.LOCK, 26, AdminViews.GOLD));
        title.setIconTextGap(10);
        heading.add(title, BorderLayout.NORTH);
        heading.add(AdminViews.label(temporary ? "Choose a permanent password of 12 to 128 characters."
                : PASSWORD_HINT, AdminViews.MUTED));
        card.add(heading, BorderLayout.NORTH);
        card.add(form.panel);
        JPanel screen = new JPanel(new GridBagLayout()) {
            @Override protected void paintComponent(java.awt.Graphics graphics) {
                QuestionUi.paintBackdrop(graphics, getWidth(), getHeight());
            }
        };
        screen.add(card);
        return screen;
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
        JPanel card = new JPanel(new BorderLayout(0, 16));
        AdminViews.panelStyle(card);
        if (intro != null) {
            card.add(AdminViews.label(intro, AdminViews.CREAM), BorderLayout.NORTH);
        }
        card.add(form.panel, BorderLayout.CENTER);
        if (hint != null) {
            card.add(AdminViews.label(hint, AdminViews.MUTED), BorderLayout.SOUTH);
        }
        return cardPage(title, summary, card);
    }

    private static JPanel cardPage(String title, String summary, JPanel card) {
        JPanel screen = AdminViews.page(title, summary, AdminViews.flow(FlowLayout.RIGHT));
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

    static JTextArea note(String text, Color color, int rows, int columns) {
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

        private void actions(String action, String cancelText, Runnable run, Runnable close) {
            submit = AdminViews.button(action, true, run);
            cancel = AdminViews.button(cancelText, false, close);
            JPanel buttons = AdminViews.flow(FlowLayout.RIGHT);
            buttons.add(cancel);
            buttons.add(submit);
            wide(buttons);
            wide(status);
        }

        private void enterFrom(JTextField field) {
            field.addActionListener(event -> submit.doClick());
        }

        private void error(Throwable failure) {
            status.setForeground(ERROR);
            status.setText(message(failure));
        }

        private <T> void work(Callable<T> operation, Consumer<T> success) {
            work(operation, success, this::error);
        }

        private <T> void work(Callable<T> operation, Consumer<T> success, Consumer<Throwable> failure) {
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
                        failure.accept(exception.getCause());
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        failure.accept(exception);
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
