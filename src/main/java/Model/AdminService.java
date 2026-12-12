package Model;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Authentication, administrator accounts, and permission checks for management services. */
public final class AdminService {
    private static final String ACCOUNT_COLUMNS = "id, name, email, role, active, must_change_password";
    private static final String CREDENTIAL_COLUMNS = ACCOUNT_COLUMNS
            + ", password_salt, password_hash, password_iterations, credential_version";
    private static final Pattern EMAIL = Pattern.compile(
            "[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9](?:[a-z0-9-]*[a-z0-9])?"
                    + "(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+");

    private final LudoDatabase database;
    private final Clock clock;
    private final boolean setupEnabled;
    private int failedLogins;
    private long retryAfter;

    public AdminService(LudoDatabase database, boolean setupEnabled) {
        this(database, setupEnabled, Clock.systemUTC());
    }

    AdminService(LudoDatabase database, boolean setupEnabled, Clock clock) {
        this.database = database;
        this.setupEnabled = setupEnabled;
        this.clock = clock;
    }

    public boolean needsInitialSetup() {
        return database.read(AdminService::hasNoAccounts);
    }

    public Session createInitialSuperAdmin(String name, String email, char[] password) {
        if (!setupEnabled) {
            throw new AccessDenied("Launch Ludo with --setup-admin to create the initial Super Admin.");
        }
        if (!needsInitialSetup()) {
            throw new AccessDenied("The initial setup has already been completed.");
        }
        return database.write(connection -> {
            if (!hasNoAccounts(connection)) {
                throw new AccessDenied("The initial setup has already been completed.");
            }
            long id = insertInitialSuperAdmin(connection, name, email, password);
            return new Session(this, id, 0);
        });
    }

    static long insertInitialSuperAdmin(Connection connection, String name, String email, char[] password)
            throws SQLException {
        return insert(connection, name(name), email(email), Role.SUPER_ADMIN, PasswordHash.create(password), false);
    }

    static void ensureDemoSuperAdmin(Connection connection, String email, PasswordHash password) throws SQLException {
        String address = email(email);
        // Initialization holds an IMMEDIATE write transaction. Even a disabled account owns its email.
        if (byEmail(connection, address) == null) {
            insert(connection, "Demo Administrator", address, Role.SUPER_ADMIN, password, false);
        }
    }

    public synchronized Session login(String email, char[] password) {
        if (clock.millis() < retryAfter) {
            throw new AccessDenied("Too many unsuccessful attempts. Wait a moment and try again.");
        }
        String address = normalize(email);
        Credentials credentials = address.length() > 254 ? null
                : database.read(connection -> byEmail(connection, address));
        if (PasswordHash.validInput(password)) {
            boolean active = credentials != null && credentials.account().active();
            PasswordHash hash = active ? credentials.password() : PasswordHash.DUMMY;
            if (hash.matches(password) && active) {
                failedLogins = 0;
                retryAfter = 0;
                return new Session(this, credentials.account().id(), credentials.version());
            }
        }
        failedLogins = Math.min(10, failedLogins + 1);
        if (failedLogins >= 5) {
            retryAfter = clock.millis() + 5000L * (failedLogins - 4);
        }
        throw new AccessDenied("The email or password is incorrect.");
    }

    public void logout(Session session) {
        if (session != null && session.issuer == this) {
            session.revoked = true;
        }
    }

    /** Unauthenticated local players are represented by the absence of a session. */
    public Account currentAccount(Session session) {
        return database.read(connection -> authenticated(connection, session).account());
    }

    public Account requireRole(Session session, Role role) {
        return database.read(connection -> requireRole(connection, session, role));
    }

    Account requireRole(Connection connection, Session session, Role role) throws SQLException {
        Account account = authenticated(connection, session).account();
        if (!account.role().permits(role)) {
            throw new AccessDenied("This account does not have permission for that action.");
        }
        if (account.mustChangePassword()) {
            throw new AccessDenied("Change your temporary password to continue.");
        }
        return account;
    }

    public List<Account> listAdministrators(Session session) {
        return database.read(connection -> {
            requireRole(connection, session, Role.SUPER_ADMIN);
            try (var query = connection.prepareStatement(
                    "SELECT " + ACCOUNT_COLUMNS + " FROM administrators ORDER BY name COLLATE NOCASE, id");
                 var rows = query.executeQuery()) {
                List<Account> accounts = new ArrayList<>();
                while (rows.next()) {
                    accounts.add(account(rows));
                }
                return List.copyOf(accounts);
            }
        });
    }

    public long addAdministrator(Session session, String name, String email, Role role, char[] temporaryPassword) {
        requireRole(session, Role.SUPER_ADMIN);
        if (role != Role.ADMIN && role != Role.SUPER_ADMIN) {
            throw new IllegalArgumentException("Select Admin or Super Admin.");
        }
        String displayName = name(name);
        String address = email(email);
        PasswordHash hash = PasswordHash.create(temporaryPassword);
        return database.write(connection -> {
            requireRole(connection, session, Role.SUPER_ADMIN);
            if (byEmail(connection, address) != null) {
                throw new IllegalArgumentException("An administrator already uses that email address.");
            }
            return insert(connection, displayName, address, role, hash, true);
        });
    }

    public void setActive(Session session, long id, boolean active) {
        database.write(connection -> {
            requireRole(connection, session, Role.SUPER_ADMIN);
            Account target = existingAccount(connection, id);
            if (target.active() == active) {
                return null;
            }
            if (!active && target.role() == Role.SUPER_ADMIN && activeSuperAdmins(connection) <= 1) {
                throw new IllegalArgumentException("The last active Super Admin must remain active.");
            }
            try (var statement = connection.prepareStatement("""
                    UPDATE administrators SET active = ?, credential_version = credential_version + 1 WHERE id = ?
                    """)) {
                statement.setBoolean(1, active);
                statement.setLong(2, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public void resetPassword(Session session, long id, char[] temporaryPassword) {
        Account actor = requireRole(session, Role.SUPER_ADMIN);
        if (actor.id() == id) {
            throw new IllegalArgumentException("Use Change Password for your own account.");
        }
        PasswordHash hash = PasswordHash.create(temporaryPassword);
        database.write(connection -> {
            requireRole(connection, session, Role.SUPER_ADMIN);
            existingAccount(connection, id);
            updatePassword(connection, id, hash, true);
            return null;
        });
    }

    public Session changePassword(Session session, char[] currentPassword, char[] newPassword) {
        Session updated = database.write(connection -> {
            Credentials credentials = authenticated(connection, session);
            if (!PasswordHash.validInput(currentPassword) || !credentials.password().matches(currentPassword)) {
                throw new AccessDenied("The current password is incorrect.");
            }
            if (Arrays.equals(currentPassword, newPassword)) {
                throw new IllegalArgumentException("Choose a different password.");
            }
            long id = credentials.account().id();
            updatePassword(connection, id, PasswordHash.create(newPassword), false);
            return new Session(this, id, credentials.version() + 1);
        });
        logout(session);
        return updated;
    }

    LudoDatabase database() {
        return database;
    }

    private Credentials authenticated(Connection connection, Session session) throws SQLException {
        if (session == null || session.issuer != this || session.revoked) {
            throw new AccessDenied("Sign in with an administrator account to continue.");
        }
        Credentials credentials = byId(connection, session.id);
        if (credentials == null || !credentials.account().active() || credentials.version() != session.version) {
            logout(session);
            throw new AccessDenied("Your session has ended. Sign in again to continue.");
        }
        return credentials;
    }

    private static long insert(Connection connection, String name, String email, Role role, PasswordHash password,
                               boolean temporary) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO administrators
                    (name, email, role, active, must_change_password, password_salt, password_hash, password_iterations)
                VALUES (?, ?, ?, 1, ?, ?, ?, ?) RETURNING id
                """)) {
            statement.setString(1, name);
            statement.setString(2, email);
            statement.setString(3, role.name());
            statement.setBoolean(4, temporary);
            statement.setBytes(5, password.salt());
            statement.setBytes(6, password.hash());
            statement.setInt(7, password.iterations());
            try (var row = statement.executeQuery()) {
                row.next();
                return row.getLong(1);
            }
        }
    }

    private static void updatePassword(Connection connection, long id, PasswordHash password, boolean temporary)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE administrators
                SET password_salt = ?, password_hash = ?, password_iterations = ?, must_change_password = ?,
                    credential_version = credential_version + 1
                WHERE id = ?
                """)) {
            statement.setBytes(1, password.salt());
            statement.setBytes(2, password.hash());
            statement.setInt(3, password.iterations());
            statement.setBoolean(4, temporary);
            statement.setLong(5, id);
            statement.executeUpdate();
        }
    }

    private static boolean hasNoAccounts(Connection connection) throws SQLException {
        try (var query = connection.prepareStatement("SELECT 1 FROM administrators LIMIT 1");
             var rows = query.executeQuery()) {
            return !rows.next();
        }
    }

    private static int activeSuperAdmins(Connection connection) throws SQLException {
        try (var query = connection.prepareStatement(
                "SELECT COUNT(*) FROM administrators WHERE active = 1 AND role = 'SUPER_ADMIN'");
             var row = query.executeQuery()) {
            row.next();
            return row.getInt(1);
        }
    }

    private static Account existingAccount(Connection connection, long id) throws SQLException {
        try (var query = connection.prepareStatement("SELECT " + ACCOUNT_COLUMNS + " FROM administrators WHERE id = ?")) {
            query.setLong(1, id);
            try (var row = query.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("That administrator no longer exists.");
                }
                return account(row);
            }
        }
    }

    private static Credentials byEmail(Connection connection, String email) throws SQLException {
        try (var query = connection.prepareStatement(
                "SELECT " + CREDENTIAL_COLUMNS + " FROM administrators WHERE email = ?")) {
            query.setString(1, email);
            try (var row = query.executeQuery()) {
                return row.next() ? credentials(row) : null;
            }
        }
    }

    private static Credentials byId(Connection connection, long id) throws SQLException {
        try (var query = connection.prepareStatement(
                "SELECT " + CREDENTIAL_COLUMNS + " FROM administrators WHERE id = ?")) {
            query.setLong(1, id);
            try (var row = query.executeQuery()) {
                return row.next() ? credentials(row) : null;
            }
        }
    }

    private static Account account(ResultSet row) throws SQLException {
        return new Account(row.getLong("id"), row.getString("name"), row.getString("email"),
                Role.valueOf(row.getString("role")), row.getBoolean("active"), row.getBoolean("must_change_password"));
    }

    private static Credentials credentials(ResultSet row) throws SQLException {
        return new Credentials(account(row),
                new PasswordHash(row.getBytes("password_salt"), row.getBytes("password_hash"),
                        row.getInt("password_iterations")), row.getLong("credential_version"));
    }

    private static String normalize(String address) {
        return address == null ? "" : address.strip().toLowerCase(Locale.ROOT);
    }

    private static String email(String input) {
        String address = normalize(input);
        if (address.length() > 254 || !EMAIL.matcher(address).matches()) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        return address;
    }

    private static String name(String input) {
        String name = input == null ? "" : input.strip();
        if (name.isBlank() || name.length() > 100) {
            throw new IllegalArgumentException("Enter a name up to 100 characters.");
        }
        return name;
    }

    public record Account(long id, String name, String email, Role role, boolean active, boolean mustChangePassword) {}

    public static final class Session {
        private final AdminService issuer;
        private final long id;
        private final long version;
        private volatile boolean revoked;

        private Session(AdminService issuer, long id, long version) {
            this.issuer = issuer;
            this.id = id;
            this.version = version;
        }
    }

    private record Credentials(Account account, PasswordHash password, long version) {}

    public static final class AccessDenied extends SecurityException {
        AccessDenied(String message) {
            super(message);
        }
    }
}
