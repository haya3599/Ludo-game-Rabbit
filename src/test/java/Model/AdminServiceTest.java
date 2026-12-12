package Model;

import Model.AdminService.AccessDenied;
import Model.AdminService.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AdminServiceTest {
    private static final String OWNER_EMAIL = "owner@example.test";
    private static final String OWNER_PASSWORD = "A long owner passphrase";
    private static final String TEMPORARY = "A temporary passphrase";
    private static final String NEW_PASSWORD = "A different long passphrase";

    @TempDir Path directory;
    private LudoDatabase database;
    private AdminService service;

    @BeforeEach
    void openDatabase() {
        database = LudoDatabase.openWithoutDemo(directory.resolve("accounts.sqlite3"));
        service = new AdminService(database, true);
    }

    @Test
    void setupNeedsExplicitModeAndCanOnlyRunOnce() {
        AdminService ordinaryLaunch = new AdminService(database, false);
        assertTrue(ordinaryLaunch.needsInitialSetup());
        assertThrows(AccessDenied.class, () -> ordinaryLaunch.createInitialSuperAdmin("Owner", OWNER_EMAIL,
                OWNER_PASSWORD.toCharArray()));
        assertThrows(IllegalArgumentException.class,
                () -> service.createInitialSuperAdmin("Owner", OWNER_EMAIL, "too short".toCharArray()));
        Session owner = owner();
        assertFalse(service.needsInitialSetup());
        assertEquals(Role.SUPER_ADMIN, service.currentAccount(owner).role());
        assertThrows(AccessDenied.class,
                () -> service.createInitialSuperAdmin("Other", "other@example.test", OWNER_PASSWORD.toCharArray()));
        assertThrows(AccessDenied.class, () -> ordinaryLaunch.currentAccount(owner));

        AdminService reopened = new AdminService(LudoDatabase.open(database.file()), false);
        assertFalse(reopened.needsInitialSetup());
        Session signedIn = reopened.login(" OWNER@EXAMPLE.TEST ", OWNER_PASSWORD.toCharArray());
        assertEquals(OWNER_EMAIL, reopened.currentAccount(signedIn).email());
        assertThrows(AccessDenied.class, () -> reopened.login(OWNER_EMAIL, "wrong password".toCharArray()));
        reopened.logout(signedIn);
        assertThrows(AccessDenied.class, () -> reopened.listAdministrators(signedIn));
    }

    @Test
    void protectsManagementAndRequiresChangingTemporaryPassword() {
        Session owner = owner();
        QuestionService questions = new QuestionService(service);
        assertFalse(Role.PLAYER.permits(Role.ADMIN));
        assertThrows(AccessDenied.class, () -> questions.catalog(null, "", null));
        assertThrows(AccessDenied.class, () -> service.listAdministrators(null));
        long id = service.addAdministrator(owner, "Course Editor", " editor@example.test ", Role.ADMIN,
                TEMPORARY.toCharArray());
        assertEquals(2, service.listAdministrators(owner).size());
        Session temporary = service.login("EDITOR@example.test", TEMPORARY.toCharArray());
        assertEquals(id, service.currentAccount(temporary).id());
        assertTrue(service.currentAccount(temporary).mustChangePassword());
        assertThrows(AccessDenied.class, () -> questions.catalog(temporary, "", null));
        assertThrows(AccessDenied.class, () -> service.changePassword(temporary, "wrong".toCharArray(),
                NEW_PASSWORD.toCharArray()));
        assertThrows(IllegalArgumentException.class, () -> service.changePassword(temporary, TEMPORARY.toCharArray(),
                TEMPORARY.toCharArray()));

        Session editor = service.changePassword(temporary, TEMPORARY.toCharArray(), NEW_PASSWORD.toCharArray());
        assertFalse(service.currentAccount(editor).mustChangePassword());
        assertThrows(AccessDenied.class, () -> service.currentAccount(temporary));
        assertEquals(30, questions.catalog(editor, "", null).questions().size());
        assertThrows(AccessDenied.class, () -> service.listAdministrators(editor));
        assertThrows(AccessDenied.class, () -> service.setActive(editor, id, false));
        assertThrows(AccessDenied.class, () -> service.addAdministrator(editor, "Other", "other@example.test",
                Role.ADMIN, TEMPORARY.toCharArray()));
        assertThrows(AccessDenied.class, () -> service.resetPassword(editor, id, TEMPORARY.toCharArray()));
        assertThrows(AccessDenied.class, () -> service.login("editor@example.test", TEMPORARY.toCharArray()));
    }

    @Test
    void deactivationReactivationAndResetRevokeSessionsAcrossInstances() {
        Session owner = owner();
        long id = service.addAdministrator(owner, "Editor", "editor@example.test", Role.ADMIN, TEMPORARY.toCharArray());
        AdminService otherProcess = new AdminService(LudoDatabase.open(database.file()), false);
        Session temporary = otherProcess.login("editor@example.test", TEMPORARY.toCharArray());
        Session signedIn = otherProcess.changePassword(temporary, TEMPORARY.toCharArray(), NEW_PASSWORD.toCharArray());

        service.setActive(owner, id, false);
        assertThrows(AccessDenied.class, () -> otherProcess.currentAccount(signedIn));
        assertThrows(AccessDenied.class, () -> otherProcess.login("editor@example.test", NEW_PASSWORD.toCharArray()));
        service.setActive(owner, id, true);
        assertThrows(AccessDenied.class, () -> otherProcess.currentAccount(signedIn));
        Session reactivated = otherProcess.login("editor@example.test", NEW_PASSWORD.toCharArray());

        service.resetPassword(owner, id, TEMPORARY.toCharArray());
        assertThrows(AccessDenied.class, () -> otherProcess.currentAccount(reactivated));
        assertThrows(AccessDenied.class, () -> otherProcess.login("editor@example.test", NEW_PASSWORD.toCharArray()));
        Session reset = otherProcess.login("editor@example.test", TEMPORARY.toCharArray());
        assertTrue(otherProcess.currentAccount(reset).mustChangePassword());
    }

    @Test
    void rejectsDuplicateEmailsAndKeepsTheLastActiveSuperAdmin() {
        Session owner = owner();
        long ownerId = service.currentAccount(owner).id();
        assertThrows(IllegalArgumentException.class, () -> service.setActive(owner, ownerId, false));
        assertThrows(LudoDatabase.StorageException.class, () -> database.write(connection -> {
            try (var statement = connection.createStatement()) {
                return statement.executeUpdate("DELETE FROM administrators");
            }
        }));

        long duplicate = service.addAdministrator(owner, "Editor", "editor@example.test", Role.ADMIN,
                TEMPORARY.toCharArray());
        service.setActive(owner, duplicate, false);
        assertThrows(IllegalArgumentException.class, () -> service.addAdministrator(owner, "Other",
                " EDITOR@EXAMPLE.TEST ", Role.ADMIN, TEMPORARY.toCharArray()));
        assertThrows(IllegalArgumentException.class, () -> service.addAdministrator(owner, "Other", "bad address",
                Role.ADMIN, TEMPORARY.toCharArray()));
        assertThrows(IllegalArgumentException.class, () -> service.addAdministrator(owner, "Other", "other@example.test",
                Role.PLAYER, TEMPORARY.toCharArray()));

        long secondId = service.addAdministrator(owner, "Second", "second@example.test", Role.SUPER_ADMIN,
                TEMPORARY.toCharArray());
        Session initial = service.login("second@example.test", TEMPORARY.toCharArray());
        Session second = service.changePassword(initial, TEMPORARY.toCharArray(), NEW_PASSWORD.toCharArray());
        service.setActive(second, ownerId, false);
        assertThrows(AccessDenied.class, () -> service.currentAccount(owner));
        assertThrows(IllegalArgumentException.class, () -> service.setActive(second, secondId, false));
    }

    @Test
    void samePasswordProducesDistinctSaltAndHash() {
        Session owner = owner();
        service.addAdministrator(owner, "Second", "second@example.test", Role.ADMIN, OWNER_PASSWORD.toCharArray());
        database.read(connection -> {
            try (var query = connection.createStatement();
                 var rows = query.executeQuery("SELECT password_salt, password_hash, password_iterations "
                         + "FROM administrators ORDER BY id")) {
                assertTrue(rows.next());
                byte[] firstSalt = rows.getBytes(1);
                byte[] firstHash = rows.getBytes(2);
                assertEquals(16, firstSalt.length);
                assertEquals(32, firstHash.length);
                assertTrue(rows.getInt(3) >= 600_000);
                assertTrue(rows.next());
                assertFalse(Arrays.equals(firstSalt, rows.getBytes(1)));
                assertFalse(Arrays.equals(firstHash, rows.getBytes(2)));
            }
            return null;
        });
    }

    @Test
    void loginThrottlesRepeatedFailuresWithoutRevealingWhetherEmailExists() {
        owner();
        var clock = new TestClock();
        var login = new AdminService(database, false, clock);
        for (int count = 0; count < 5; count++) {
            String email = count % 2 == 0 ? OWNER_EMAIL : "missing@example.test";
            assertEquals("The email or password is incorrect.",
                    assertThrows(AccessDenied.class, () -> login.login(email, "wrong".toCharArray())).getMessage());
        }
        assertThrows(AccessDenied.class, () -> login.login(OWNER_EMAIL, OWNER_PASSWORD.toCharArray()));
        clock.now = clock.now.plusSeconds(6);
        assertNotNull(login.login(OWNER_EMAIL, OWNER_PASSWORD.toCharArray()));
    }

    @Test
    void concurrentSetupImportsOnceAndCreatesOnlyOneInitialAccount() throws Exception {
        Path path = directory.resolve("concurrent.sqlite3");
        CountDownLatch go = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var first = workers.submit(claim(path, go, OWNER_EMAIL));
            var second = workers.submit(claim(path, go, "second@example.test"));
            go.countDown();
            assertNotEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        } finally {
            workers.shutdownNow();
        }
        LudoDatabase.openWithoutDemo(path).read(connection -> {
            try (var statement = connection.createStatement();
                 var row = statement.executeQuery("SELECT (SELECT COUNT(*) FROM questions), "
                         + "(SELECT COUNT(*) FROM administrators)")) {
                assertTrue(row.next());
                assertEquals(30, row.getInt(1));
                assertEquals(1, row.getInt(2));
            }
            return null;
        });
    }

    private Session owner() {
        return service.createInitialSuperAdmin("Owner", OWNER_EMAIL, OWNER_PASSWORD.toCharArray());
    }

    private static Callable<Boolean> claim(Path path, CountDownLatch go, String email) {
        return () -> {
            go.await();
            AdminService candidate = new AdminService(LudoDatabase.openWithoutDemo(path), true);
            try {
                candidate.createInitialSuperAdmin("Owner", email, OWNER_PASSWORD.toCharArray());
                return true;
            } catch (AccessDenied denied) {
                return false;
            }
        };
    }

    private static final class TestClock extends Clock {
        private Instant now = Instant.EPOCH;

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }
}
