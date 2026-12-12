package Model;

import Model.AdminService.AccessDenied;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DemoAdministratorTest {
    private static final String DEMO_EMAIL = "rabbit@gmail.com";
    private static final String CONFIGURED_EMAIL = "course-admin@example.test";

    @TempDir Path directory;

    @Test
    void normalLaunchSeedsTheSameDemoOnFreshAndUnclaimedDatabases() throws IOException {
        Path unclaimed = directory.resolve("unclaimed.sqlite3");
        LudoDatabase.openWithoutDemo(unclaimed);
        for (Path path : List.of(directory.resolve("fresh.sqlite3"), unclaimed)) {
            var database = LudoDatabase.openWithDemo(path, name -> null);
            var administrators = new AdminService(database, false);
            assertFalse(administrators.needsInitialSetup());
            assertThrows(AccessDenied.class, () -> administrators.login(DEMO_EMAIL, "wrong".toCharArray()));
            assertBundledDemo(database);
            database.read(connection -> {
                try (var query = connection.createStatement();
                     var row = query.executeQuery("SELECT (SELECT COUNT(*) FROM administrators), "
                             + "(SELECT COUNT(*) FROM questions)")) {
                    assertTrue(row.next());
                    assertEquals(1, row.getInt(1));
                    assertEquals(30, row.getInt(2));
                }
                return null;
            });
        }
    }

    @Test
    void legacyEnvironmentCannotReplaceTheTeamPasswordOnFreshInstall() throws IOException {
        String otherPassword = UUID.randomUUID().toString();
        var environment = Map.of("LUDO_DEMO_ADMIN_EMAIL", " RABBIT@GMAIL.COM ",
                "LUDO_DEMO_ADMIN_PASSWORD", otherPassword);
        var database = LudoDatabase.openWithDemo(directory.resolve("same-email.sqlite3"), environment::get);
        assertBundledDemo(database);
        var service = new AdminService(database, false);
        assertThrows(AccessDenied.class, () -> service.login(DEMO_EMAIL, otherPassword.toCharArray()));
    }

    @Test
    void encodedDemoHashUsesStandardPasswordVerificationAndRejectsInvalidParameters() {
        char[] password = UUID.randomUUID().toString().toCharArray();
        var original = PasswordHash.create(password);
        String salt = HexFormat.of().formatHex(original.salt());
        String hash = HexFormat.of().formatHex(original.hash());
        var decoded = PasswordHash.fromHex(salt, hash, original.iterations());
        assertTrue(decoded.matches(password));
        assertThrows(IllegalArgumentException.class, () -> PasswordHash.fromHex("", hash, original.iterations()));
        assertThrows(IllegalArgumentException.class, () -> PasswordHash.fromHex(salt, hash, 1));
        assertThrows(IllegalArgumentException.class, () -> PasswordHash.fromHex(salt, "x".repeat(64), 600_000));
    }

    @Test
    void configuredDemoPairWorksOnTwoFreshDatabasesWithIndependentSalts() throws IOException {
        String password = UUID.randomUUID().toString();
        var environment = Map.of("LUDO_DEMO_ADMIN_EMAIL", CONFIGURED_EMAIL.toUpperCase(java.util.Locale.ROOT),
                "LUDO_DEMO_ADMIN_PASSWORD", password);
        LudoDatabase first = LudoDatabase.openWithDemo(directory.resolve("first.sqlite3"), environment::get);
        LudoDatabase second = LudoDatabase.openWithDemo(directory.resolve("second.sqlite3"), environment::get);
        for (LudoDatabase database : List.of(first, second)) {
            var administrators = new AdminService(database, false);
            var session = administrators.login(CONFIGURED_EMAIL, password.toCharArray());
            assertEquals(CONFIGURED_EMAIL, administrators.requireRole(session, Role.SUPER_ADMIN).email());
            assertEquals(2, administrators.listAdministrators(session).size());
            assertBundledDemo(database);
        }
        PasswordHash firstHash = storedHash(first, CONFIGURED_EMAIL);
        PasswordHash secondHash = storedHash(second, CONFIGURED_EMAIL);
        assertEquals(16, firstHash.salt().length);
        assertEquals(32, firstHash.hash().length);
        assertTrue(firstHash.iterations() >= 600_000);
        assertFalse(Arrays.equals(firstHash.salt(), secondHash.salt()));
        assertFalse(Arrays.equals(firstHash.hash(), secondHash.hash()));
    }

    @Test
    void reopeningPreservesChangedPasswordAdditionalAdminAndQuestionEdits() {
        Path file = directory.resolve("existing.sqlite3");
        var original = new AdminService(LudoDatabase.openWithoutDemo(file), true);
        char[] password = UUID.randomUUID().toString().toCharArray();
        var demo = original.createInitialSuperAdmin("Original owner", DEMO_EMAIL, password);
        long demoId = original.currentAccount(demo).id();
        String changedPassword = UUID.randomUUID().toString();
        var updated = original.changePassword(demo, password, changedPassword.toCharArray());
        long editorId = original.addAdministrator(updated, "Course editor", "editor@example.test", Role.ADMIN,
                UUID.randomUUID().toString().toCharArray());
        var questions = new QuestionService(original);
        long questionId = questions.add(updated, question("A custom question"));
        questions.update(updated, questionId, question("An edited custom question"));
        long deletedId = questions.catalog(updated, "", null).questions().get(0).id();
        questions.delete(updated, deletedId);

        var reopened = new AdminService(LudoDatabase.openWithDemo(file, name -> {
            fail("Existing databases must ignore first-install environment settings");
            return null;
        }), false);
        assertThrows(AccessDenied.class, () -> reopened.login(DEMO_EMAIL, password));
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
        var legacy = new AdminService(LudoDatabase.openWithoutDemo(file), true);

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
        assertEquals(2, recovered.listAdministrators(session).size());
        assertEquals(30, new QuestionService(recovered).catalog(session, "", null).questions().size());
    }

    @Test
    void upgradeAddsMissingDemoOnceWithoutReplacingLegacyData() throws IOException {
        Path path = directory.resolve("upgrade.sqlite3");
        var original = new AdminService(LudoDatabase.openWithoutDemo(path), true);
        char[] password = UUID.randomUUID().toString().toCharArray();
        String legacyEmail = "demo.admin@ludo.example";
        var owner = original.createInitialSuperAdmin("Legacy owner", legacyEmail, password);
        var questions = new QuestionService(original);
        questions.update(owner, 1, question("Edited before upgrade"));
        questions.delete(owner, 2);
        var before = questions.catalog(owner, "", null);
        var oldAccount = original.currentAccount(owner);

        for (int launch = 0; launch < 2; launch++) {
            var database = LudoDatabase.openWithDemo(path, name -> null);
            assertBundledDemo(database);
            var service = new AdminService(database, false);
            var session = service.login(legacyEmail, password);
            assertEquals(oldAccount, service.currentAccount(session));
            assertEquals(2, service.listAdministrators(session).size());
            assertEquals(before.questions().stream().map(QuestionService.Entry::id).toList(),
                    new QuestionService(service).catalog(session, "", null).questions().stream()
                            .map(QuestionService.Entry::id).toList());
            assertEquals(1, new QuestionService(service).catalog(session, "Edited before upgrade", null)
                    .questions().size());
        }
    }

    @Test
    void matchingEmailKeepsDisabledTemporaryAdminAcrossLaunchesRegardlessOfCase() {
        Path path = directory.resolve("disabled.sqlite3");
        var database = LudoDatabase.openWithoutDemo(path);
        var original = new AdminService(database, true);
        var owner = original.createInitialSuperAdmin("Owner", CONFIGURED_EMAIL,
                UUID.randomUUID().toString().toCharArray());
        char[] temporary = UUID.randomUUID().toString().toCharArray();
        long id = original.addAdministrator(owner, "Existing editor", DEMO_EMAIL, Role.ADMIN, temporary);
        original.setActive(owner, id, false);
        database.write(connection -> {
            try (var query = connection.prepareStatement("UPDATE administrators SET email = upper(email) WHERE id = ?")) {
                query.setLong(1, id);
                return query.executeUpdate();
            }
        });
        var before = original.listAdministrators(owner);
        var reopened = new AdminService(LudoDatabase.openWithDemo(path, name -> null), false);
        assertEquals(before, original.listAdministrators(owner));
        assertThrows(AccessDenied.class, () -> reopened.login(DEMO_EMAIL, temporary));
        original.setActive(owner, id, true);
        var editor = reopened.login(DEMO_EMAIL, temporary);
        assertTrue(reopened.currentAccount(editor).mustChangePassword());
        assertEquals(Role.ADMIN, reopened.currentAccount(editor).role());
        assertThrows(AccessDenied.class, () -> new QuestionService(reopened).catalog(editor, "", null));
    }

    private static void assertBundledDemo(LudoDatabase database) throws IOException {
        var config = new Properties();
        try (var input = DemoAdministratorTest.class.getResourceAsStream("/demo-admin.properties")) {
            assertNotNull(input);
            config.load(input);
        }
        assertEquals(DEMO_EMAIL, config.getProperty("email"));
        assertEquals(Set.of("email", "salt", "hash", "iterations"), config.stringPropertyNames());
        var password = storedHash(database, DEMO_EMAIL);
        assertEquals(600_000, password.iterations());
        assertEquals(config.getProperty("salt"), HexFormat.of().formatHex(password.salt()));
        assertEquals(config.getProperty("hash"), HexFormat.of().formatHex(password.hash()));
        database.read(connection -> {
            try (var query = connection.prepareStatement("SELECT * FROM administrators WHERE email = ?")) {
                query.setString(1, DEMO_EMAIL);
                try (var row = query.executeQuery()) {
                    assertTrue(row.next());
                    assertEquals("SUPER_ADMIN", row.getString("role"));
                    assertTrue(row.getBoolean("active"));
                    assertFalse(row.getBoolean("must_change_password"));
                    assertEquals(0, row.getLong("credential_version"));
                    assertFalse(row.next());
                }
            }
            return null;
        });
    }

    private static PasswordHash storedHash(LudoDatabase database, String email) {
        return database.read(connection -> {
            try (var statement = connection.prepareStatement("SELECT password_salt, password_hash, password_iterations "
                    + "FROM administrators WHERE email = ?")) {
                statement.setString(1, email);
                try (var row = statement.executeQuery()) {
                    assertTrue(row.next());
                    return new PasswordHash(row.getBytes(1), row.getBytes(2), row.getInt(3));
                }
            }
        });
    }

    private static Question question(String prompt) {
        return new Question(Difficulty.EASY, prompt, List.of("One", "Two", "Three", "Four"), 0);
    }
}
