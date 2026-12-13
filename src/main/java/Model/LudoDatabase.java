package Model;

import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.function.Function;

/** Opens short-lived connections and installs the schema and initial data in one transaction. */
public final class LudoDatabase {
    private static final int SCHEMA_VERSION = 2;
    private static LudoDatabase local;
    private final Path file;

    private LudoDatabase(Path file) {
        this.file = file.toAbsolutePath().normalize();
    }

    public static LudoDatabase local() {
        return local(false);
    }

    public static synchronized LudoDatabase local(boolean manualSetup) {
        if (local == null) {
            String path = System.getProperty("ludo.database");
            Path file;
            if (path == null) {
                Path directory = Path.of(System.getProperty("user.home"), ".ludo-royal");
                if (directory.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                    try {
                        Files.createDirectories(directory,
                                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
                    } catch (IOException exception) {
                        throw new StorageException("Could not create the Ludo data directory.", exception);
                    }
                }
                file = directory.resolve("ludo.sqlite3");
            } else {
                file = Path.of(path);
            }
            local = manualSetup ? openWithoutDemo(file) : open(file);
        }
        return local;
    }

    public static LudoDatabase open(Path path) {
        return openWithDemo(path, System::getenv);
    }

    static LudoDatabase openWithDemo(Path path, Function<String, String> environment) {
        return initialize(path, environment);
    }

    static LudoDatabase openWithoutDemo(Path path) {
        return initialize(path, null);
    }

    private static LudoDatabase initialize(Path path, Function<String, String> demoEnvironment) {
        LudoDatabase database = new LudoDatabase(path);
        if (database.file.getParent() == null) {
            throw new StorageException("Choose a file path for the Ludo database.", null);
        }
        try {
            Files.createDirectories(database.file.getParent());
        } catch (IOException exception) {
            throw new StorageException("Could not create the Ludo data directory.", exception);
        }
        database.write(connection -> {
            try (var statement = connection.createStatement()) {
                int version;
                try (var row = statement.executeQuery("PRAGMA user_version")) {
                    row.next();
                    version = row.getInt(1);
                }
                if (version < 0 || version > SCHEMA_VERSION) {
                    throw new StorageException("This Ludo database uses a different schema version.", null);
                }
                if (version == 0) {
                    install(connection);
                }
                if (version < SCHEMA_VERSION) {
                    QuestionBank.importSeed(connection, version);
                    statement.executeUpdate("PRAGMA user_version = " + SCHEMA_VERSION);
                }
                if (demoEnvironment != null) {
                    DemoAdministrator.seed(connection, demoEnvironment, version == 0);
                }
            }
            return null;
        });
        return database;
    }

    Path file() {
        return file;
    }

    <T> T read(SqlWork<T> work) {
        return transaction(SQLiteConfig.TransactionMode.DEFERRED, work);
    }

    <T> T write(SqlWork<T> work) {
        return transaction(SQLiteConfig.TransactionMode.IMMEDIATE, work);
    }

    private <T> T transaction(SQLiteConfig.TransactionMode mode, SqlWork<T> work) {
        var config = new SQLiteConfig();
        config.setBusyTimeout(5000);
        config.setTransactionMode(mode);
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toUri(), config.toProperties())) {
            connection.setAutoCommit(false);
            T result;
            try {
                result = work.run(connection);
            } catch (SQLException | RuntimeException exception) {
                try (var rollback = connection.createStatement()) {
                    rollback.execute("ROLLBACK");
                } catch (SQLException rollbackFailure) {
                    exception.addSuppressed(rollbackFailure);
                }
                throw exception;
            }
            // SQLite JDBC's commit() starts another transaction. Finish this one without taking a new lock.
            connection.setAutoCommit(true);
            return result;
        } catch (SQLException exception) {
            throw new StorageException("Could not complete the operation in the Ludo database.", exception);
        }
    }

    private static void install(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE questions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        difficulty TEXT NOT NULL CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
                        prompt TEXT NOT NULL CHECK (trim(prompt) <> ''),
                        choice_a TEXT NOT NULL CHECK (trim(choice_a) <> ''),
                        choice_b TEXT NOT NULL CHECK (trim(choice_b) <> ''),
                        choice_c TEXT NOT NULL CHECK (trim(choice_c) <> ''),
                        choice_d TEXT NOT NULL CHECK (trim(choice_d) <> ''),
                        correct_choice INTEGER NOT NULL CHECK (correct_choice BETWEEN 0 AND 3)
                    )
                    """);
            statement.executeUpdate("CREATE INDEX questions_difficulty ON questions(difficulty)");
            statement.executeUpdate("""
                    CREATE TABLE administrators (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL CHECK (trim(name) <> ''),
                        email TEXT NOT NULL COLLATE NOCASE UNIQUE,
                        role TEXT NOT NULL CHECK (role IN ('ADMIN', 'SUPER_ADMIN')),
                        active INTEGER NOT NULL CHECK (active IN (0, 1)),
                        must_change_password INTEGER NOT NULL CHECK (must_change_password IN (0, 1)),
                        password_salt BLOB NOT NULL CHECK (length(password_salt) = 16),
                        password_hash BLOB NOT NULL CHECK (length(password_hash) = 32),
                        password_iterations INTEGER NOT NULL CHECK (password_iterations >= 600000),
                        credential_version INTEGER NOT NULL DEFAULT 0
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TRIGGER keep_active_super_admin_on_update
                    BEFORE UPDATE OF active, role ON administrators
                    WHEN OLD.role = 'SUPER_ADMIN' AND OLD.active = 1
                         AND (NEW.active = 0 OR NEW.role <> 'SUPER_ADMIN')
                         AND NOT EXISTS (SELECT 1 FROM administrators
                                         WHERE role = 'SUPER_ADMIN' AND active = 1 AND id <> OLD.id)
                    BEGIN
                        SELECT RAISE(ABORT, 'The last active Super Admin must remain active.');
                    END
                    """);
            statement.executeUpdate("""
                    CREATE TRIGGER keep_active_super_admin_on_delete
                    BEFORE DELETE ON administrators
                    WHEN OLD.role = 'SUPER_ADMIN' AND OLD.active = 1
                         AND NOT EXISTS (SELECT 1 FROM administrators
                                         WHERE role = 'SUPER_ADMIN' AND active = 1 AND id <> OLD.id)
                    BEGIN
                        SELECT RAISE(ABORT, 'The last active Super Admin must remain active.');
                    END
                    """);
        }
    }

    @FunctionalInterface
    interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    public static final class StorageException extends RuntimeException {
        StorageException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
