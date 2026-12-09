package Model;

import Model.AdminService.AccessDenied;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DemoAdministratorTest {
    private static final String DEMO_EMAIL = "demo.admin@ludo.example";
    private static final String DEMO_PASSWORD = "LudoRoyal-Demo-Only!";
    private static final String CONFIGURED_EMAIL = "course-admin@example.test";

    @TempDir Path directory;

    @Test
    void freshDatabaseHasOneDemoSuperAdminAndTheBundledQuestions() {
        var administrators = new AdminService(LudoDatabase.openWithDemo(directory.resolve("fresh.sqlite3"),
                name -> null), false);

        assertFalse(administrators.needsInitialSetup());
        var session = administrators.login(DEMO_EMAIL, DEMO_PASSWORD.toCharArray());
        var account = administrators.requireRole(session, Role.SUPER_ADMIN);
        assertTrue(account.active());
        assertFalse(account.mustChangePassword());
        assertEquals(List.of(account), administrators.listAdministrators(session));
        assertEquals(30, new QuestionService(administrators).catalog(session, "", null).questions().size());
    }

    @Test
    void configuredDemoPairWorksOnTwoFreshDatabasesWithIndependentSalts() {
        String password = UUID.randomUUID().toString();
        var environment = Map.of("LUDO_DEMO_ADMIN_EMAIL", CONFIGURED_EMAIL.toUpperCase(java.util.Locale.ROOT),
                "LUDO_DEMO_ADMIN_PASSWORD", password);
        LudoDatabase first = LudoDatabase.openWithDemo(directory.resolve("first.sqlite3"), environment::get);
        LudoDatabase second = LudoDatabase.openWithDemo(directory.resolve("second.sqlite3"), environment::get);
        for (LudoDatabase database : List.of(first, second)) {
            var administrators = new AdminService(database, false);
            var session = administrators.login(CONFIGURED_EMAIL, password.toCharArray());
            assertEquals(CONFIGURED_EMAIL, administrators.requireRole(session, Role.SUPER_ADMIN).email());
            assertThrows(AccessDenied.class, () -> administrators.login(DEMO_EMAIL, DEMO_PASSWORD.toCharArray()));
        }
        PasswordHash firstHash = storedHash(first);
        PasswordHash secondHash = storedHash(second);
        assertEquals(16, firstHash.salt().length);
        assertEquals(32, firstHash.hash().length);
        assertTrue(firstHash.iterations() >= 600_000);
        assertFalse(Arrays.equals(firstHash.salt(), secondHash.salt()));
        assertFalse(Arrays.equals(firstHash.hash(), secondHash.hash()));
    }

    @Test
    void reopeningPreservesChangedPasswordAdditionalAdminAndQuestionEdits() {
        Path file = directory.resolve("existing.sqlite3");
        var original = new AdminService(LudoDatabase.openWithDemo(file, name -> null), false);
        var demo = original.login(DEMO_EMAIL, DEMO_PASSWORD.toCharArray());
        long demoId = original.currentAccount(demo).id();
        String changedPassword = UUID.randomUUID().toString();
        var updated = original.changePassword(demo, DEMO_PASSWORD.toCharArray(), changedPassword.toCharArray());
        long editorId = original.addAdministrator(updated, "Course editor", "editor@example.test", Role.ADMIN,
                UUID.randomUUID().toString().toCharArray());
        var questions = new QuestionService(original);
        long questionId = questions.add(updated, question("A custom question"));
        questions.update(updated, questionId, question("An edited custom question"));
        long deletedId = questions.catalog(updated, "", null).questions().get(0).id();
        questions.delete(updated, deletedId);

        var reopened = new AdminService(LudoDatabase.openWithDemo(file, name -> {
            fail("Existing databases must ignore demo configuration");
            return null;
        }), false);
        assertThrows(AccessDenied.class, () -> reopened.login(DEMO_EMAIL, DEMO_PASSWORD.toCharArray()));
        var session = reopened.login(DEMO_EMAIL, changedPassword.toCharArray());
        assertEquals(demoId, reopened.currentAccount(session).id());
        assertEquals(List.of(demoId, editorId), reopened.listAdministrators(session).stream()
                .map(AdminService.Account::id).sorted().toList());
        var catalog = new QuestionService(reopened).catalog(session, "", null);
        assertEquals(30, catalog.questions().size());
        assertTrue(catalog.questions().stream().noneMatch(entry -> entry.id() == deletedId));
        assertEquals(List.of(questionId), new QuestionService(reopened)
                .catalog(session, "edited custom question", Difficulty.EASY).questions().stream()
                .map(QuestionService.Entry::id).toList());
    }

    @Test
    void preExistingUnclaimedDatabaseCanStillUseManualSetup() {
        Path file = directory.resolve("legacy.sqlite3");
        LudoDatabase.openWithoutDemo(file);
        var legacy = new AdminService(LudoDatabase.openWithDemo(file, name -> null), true);

        assertTrue(legacy.needsInitialSetup());
        var session = legacy.createInitialSuperAdmin("Course owner", CONFIGURED_EMAIL,
                UUID.randomUUID().toString().toCharArray());
        assertEquals(List.of(legacy.currentAccount(session)), legacy.listAdministrators(session));
        assertEquals(30, new QuestionService(legacy).catalog(session, "", null).questions().size());
    }

    @Test
    void invalidOverridesRollBackInitializationAndCanBeCorrected() {
        Path file = directory.resolve("retry.sqlite3");
        assertThrows(LudoDatabase.StorageException.class, () -> LudoDatabase.openWithDemo(file,
                Map.of("LUDO_DEMO_ADMIN_EMAIL", CONFIGURED_EMAIL)::get));
        assertThrows(LudoDatabase.StorageException.class, () -> LudoDatabase.openWithDemo(file,
                Map.of("LUDO_DEMO_ADMIN_EMAIL", CONFIGURED_EMAIL, "LUDO_DEMO_ADMIN_PASSWORD", "short")::get));

        String password = UUID.randomUUID().toString();
        var recovered = new AdminService(LudoDatabase.openWithDemo(file,
                Map.of("LUDO_DEMO_ADMIN_EMAIL", CONFIGURED_EMAIL, "LUDO_DEMO_ADMIN_PASSWORD", password)::get), false);
        var session = recovered.login(CONFIGURED_EMAIL, password.toCharArray());
        assertEquals(1, recovered.listAdministrators(session).size());
        assertEquals(30, new QuestionService(recovered).catalog(session, "", null).questions().size());
    }

    private static PasswordHash storedHash(LudoDatabase database) {
        return database.read(connection -> {
            try (var statement = connection.createStatement();
                 var row = statement.executeQuery("SELECT password_salt, password_hash, password_iterations "
                         + "FROM administrators")) {
                assertTrue(row.next());
                return new PasswordHash(row.getBytes(1), row.getBytes(2), row.getInt(3));
            }
        });
    }

    private static Question question(String prompt) {
        return new Question(Difficulty.EASY, prompt, List.of("One", "Two", "Three", "Four"), 0);
    }
}
