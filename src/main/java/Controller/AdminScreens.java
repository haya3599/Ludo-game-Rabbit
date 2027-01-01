package Controller;

import Model.AdminService;
import Model.AdminService.AccessDenied;
import Model.AdminService.Account;
import Model.AdminService.Session;
import Model.Difficulty;
import Model.LudoDatabase;
import Model.QuestionService;
import Model.QuestionService.Catalog;
import Model.QuestionService.Entry;
import Model.Role;
import View.AdminForms;
import View.AdminViews;

import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Supplier;

/** Coordinates the protected pages. Services independently check each protected operation. */
final class AdminScreens {
    private final AppController app;
    private final boolean setupEnabled;
    private final AdminService administrators;
    private final QuestionService questions;
    private Session session;
    private String keyword = "";
    private Difficulty difficulty;

    AdminScreens(AppController app, boolean setupEnabled) {
        this.app = app;
        this.setupEnabled = setupEnabled;
        administrators = new AdminService(LudoDatabase.local(setupEnabled), setupEnabled);
        questions = new QuestionService(administrators);
    }

    void open() {
        if (session != null) {
            dashboard();
            return;
        }
        boolean setup = administrators.needsInitialSetup();
        if (setup && !setupEnabled) {
            show(AdminForms.setupRequired(() -> app.show(ScreenId.HOME)));
            return;
        }
        show(AdminForms.login(setup, (name, email, password) -> setup
                        ? administrators.createInitialSuperAdmin(name, email, password)
                        : administrators.login(email, password),
                token -> signedIn(token, false), () -> app.show(ScreenId.HOME)));
    }

    void clearSession() {
        administrators.logout(session);
        session = null;
        keyword = "";
        difficulty = null;
    }

    private void signedIn(Session signedIn, boolean passwordChanged) {
        administrators.logout(session);
        session = signedIn;
        dashboard(passwordChanged);
    }

    private void logOut() {
        clearSession();
        app.getFrame().removeScreen(ScreenId.ADMIN.name());
        attempt(this::open);
    }

    private void dashboard() {
        dashboard(false);
    }

    private void dashboard(boolean passwordChanged) {
        Session token = session;
        Account account = guarded(token, () -> administrators.currentAccount(token));
        if (account.mustChangePassword()) {
            changePassword(token, true);
            return;
        }
        Account actor = guarded(token, () -> administrators.requireRole(token, Role.ADMIN));
        // Leave the question bank's current search and difficulty selection intact.
        var counts = guarded(token, () -> questions.catalog(token, "", null).counts());
        boolean superAdmin = actor.role().permits(Role.SUPER_ADMIN);
        Long activeAdmins = superAdmin ? guarded(token, () -> administrators.listAdministrators(token)
                .stream().filter(Account::active).count()) : null;
        Runnable manage = superAdmin ? () -> attempt(this::administratorList) : null;
        show(AdminViews.dashboard(actor, counts, activeAdmins, passwordChanged, () -> attempt(this::questionList), manage,
                () -> attempt(() -> changePassword(token, false)), this::logOut));
    }

    private void changePassword(Session token, boolean temporary) {
        guarded(token, () -> administrators.currentAccount(token));
        show(AdminForms.changePassword(temporary, (current, replacement) ->
                        guarded(token, () -> administrators.changePassword(token, current, replacement)),
                updated -> signedIn(updated, true), temporary ? this::logOut : () -> attempt(this::dashboard)));
    }

    private void questionList() {
        Session token = session;
        Catalog catalog = catalog(token, keyword, difficulty);
        show(AdminViews.questions(catalog, keyword, difficulty, (search, filter) -> catalog(token, search, filter),
                () -> attempt(() -> editQuestion(token, null)), entry -> attempt(() -> editQuestion(token, entry)),
                entry -> attempt(() -> deleteQuestion(token, entry)), () -> attempt(() -> export(token)),
                () -> attempt(this::dashboard), this::logOut));
    }

    private Catalog catalog(Session token, String search, Difficulty filter) {
        Catalog catalog = protectedAction(token, Role.ADMIN, () -> questions.catalog(token, search, filter));
        keyword = search;
        difficulty = filter;
        return catalog;
    }

    private void editQuestion(Session token, Entry entry) {
        guarded(token, () -> administrators.requireRole(token, Role.ADMIN));
        AdminForms.question(app.getFrame().getRootPane(), entry == null ? null : entry.question(), difficulty,
                question -> protectedAction(token, Role.ADMIN, () -> {
                    if (entry == null) {
                        questions.add(token, question);
                    } else {
                        questions.update(token, entry.id(), question);
                    }
                    return null;
                }), () -> attempt(this::questionList));
    }

    private void deleteQuestion(Session token, Entry entry) {
        guarded(token, () -> administrators.requireRole(token, Role.ADMIN));
        if (AdminForms.confirmQuestionDelete(app.getFrame().getRootPane(), entry.question())) {
            protectedAction(token, Role.ADMIN, () -> {
                questions.delete(token, entry.id());
                return null;
            });
            questionList();
        }
    }

    private void export(Session token) {
        guarded(token, () -> administrators.requireRole(token, Role.ADMIN));
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export Question Bank");
        chooser.setFileFilter(new FileNameExtensionFilter("Tab-separated values (*.tsv)", "tsv"));
        chooser.setSelectedFile(new File("ludo-questions.tsv"));
        if (chooser.showSaveDialog(app.getFrame()) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path selected = chooser.getSelectedFile().toPath();
        Path destination = selected.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".tsv")
                ? selected : selected.resolveSibling(selected.getFileName() + ".tsv");
        boolean replace = Files.exists(destination);
        if (replace && !AdminForms.confirm(app.getFrame().getRootPane(), "Replace Export",
                "Replace the existing file " + destination.getFileName() + "?", "Replace File")) {
            return;
        }
        protectedAction(token, Role.ADMIN, () -> {
            try {
                questions.exportTsv(token, destination, replace);
            } catch (IOException exception) {
                throw new UncheckedIOException("Could not export the question bank. " + exception.getMessage(),
                        exception);
            }
            return null;
        });
        JOptionPane.showMessageDialog(app.getFrame(), "Question bank exported to " + destination,
                "Export Complete", JOptionPane.INFORMATION_MESSAGE);
    }

    private void administratorList() {
        Session token = session;
        Account actor = guarded(token, () -> administrators.requireRole(token, Role.SUPER_ADMIN));
        var accounts = guarded(token, () -> administrators.listAdministrators(token));
        show(AdminViews.administrators(actor, accounts, () -> attempt(() -> addAdministrator(token)),
                account -> attempt(() -> toggleAdministrator(token, account)),
                account -> attempt(() -> resetPassword(token, account)),
                () -> attempt(this::dashboard), this::logOut));
    }

    private void addAdministrator(Session token) {
        guarded(token, () -> administrators.requireRole(token, Role.SUPER_ADMIN));
        AdminForms.administrator(app.getFrame().getRootPane(), (name, email, role, password) ->
                        protectedAction(token, Role.SUPER_ADMIN,
                                () -> administrators.addAdministrator(token, name, email, role, password)),
                () -> attempt(this::administratorList));
    }

    private void toggleAdministrator(Session token, Account account) {
        Account actor = guarded(token, () -> administrators.requireRole(token, Role.SUPER_ADMIN));
        if (account.active() && !AdminForms.confirm(app.getFrame().getRootPane(), "Deactivate Administrator",
                "Deactivate " + account.name() + "? Their existing sessions will end.", "Deactivate")) {
            return;
        }
        protectedAction(token, Role.SUPER_ADMIN, () -> {
            administrators.setActive(token, account.id(), !account.active());
            return null;
        });
        if (actor.id() == account.id()) {
            logOut();
        } else {
            administratorList();
        }
    }

    private void resetPassword(Session token, Account account) {
        guarded(token, () -> administrators.requireRole(token, Role.SUPER_ADMIN));
        AdminForms.resetPassword(app.getFrame().getRootPane(), account.name(), password ->
                protectedAction(token, Role.SUPER_ADMIN, () -> {
                    administrators.resetPassword(token, account.id(), password);
                    return null;
                }), () -> attempt(this::administratorList));
    }

    private <T> T protectedAction(Session token, Role role, Supplier<T> action) {
        return guarded(token, () -> {
            administrators.requireRole(token, role);
            return action.get();
        });
    }

    private <T> T guarded(Session token, Supplier<T> action) {
        try {
            return action.get();
        } catch (AccessDenied denied) {
            SwingUtilities.invokeLater(() -> {
                if (session == token) {
                    try {
                        administrators.currentAccount(token);
                    } catch (AccessDenied ended) {
                        logOut();
                    } catch (LudoDatabase.StorageException storage) {
                        attempt(() -> { throw storage; });
                    }
                }
            });
            throw denied;
        }
    }

    private void attempt(Runnable action) {
        AdminForms.attempt(app.getFrame(), action);
    }

    private void show(JComponent screen) {
        app.register(ScreenId.ADMIN, screen);
        app.getFrame().showScreen(ScreenId.ADMIN.name());
    }
}
