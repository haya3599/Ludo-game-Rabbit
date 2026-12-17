package Model;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Properties;
import java.util.function.Function;

/** Shared educational account. The bundled verifier is public and unsuitable for production. */
final class DemoAdministrator {
    private static final String EMAIL_VARIABLE = "LUDO_DEMO_ADMIN_EMAIL";
    private static final String PASSWORD_VARIABLE = "LUDO_DEMO_ADMIN_PASSWORD";

    private DemoAdministrator() {}

    static void seed(Connection connection, Function<String, String> environment, boolean fresh) throws SQLException {
        var config = new Properties();
        try (var input = DemoAdministrator.class.getResourceAsStream("/demo-admin.properties")) {
            if (input == null) {
                throw new LudoDatabase.StorageException("The bundled demo administrator is missing.", null);
            }
            config.load(input);
            var password = PasswordHash.fromHex(config.getProperty("salt", ""), config.getProperty("hash", ""),
                    Integer.parseInt(config.getProperty("iterations")));
            AdminService.ensureDemoSuperAdmin(connection, config.getProperty("email"), password);
        } catch (IOException | IllegalArgumentException exception) {
            throw new LudoDatabase.StorageException("Invalid bundled demo administrator settings.", exception);
        }
        if (fresh) {
            seedConfiguredOwner(connection, environment, config.getProperty("email"));
        }
    }

    private static void seedConfiguredOwner(Connection connection, Function<String, String> environment, String demoEmail)
            throws SQLException {
        String email = environment.apply(EMAIL_VARIABLE);
        // A legacy first-install setting may add a different owner, but cannot replace the team login.
        if (email != null && email.strip().equalsIgnoreCase(demoEmail)) {
            return;
        }
        String password = environment.apply(PASSWORD_VARIABLE);
        if (email == null && password == null) {
            return;
        }
        if (email == null || password == null || email.isBlank() || password.isBlank()) {
            throw new LudoDatabase.StorageException(
                    "Set both " + EMAIL_VARIABLE + " and " + PASSWORD_VARIABLE + ", or leave both unset.", null);
        }
        char[] secret = password.toCharArray();
        try {
            AdminService.insertInitialSuperAdmin(connection, "Demo Administrator", email, secret);
        } catch (IllegalArgumentException exception) {
            throw new LudoDatabase.StorageException("Invalid demo administrator settings. " + exception.getMessage(),
                    exception);
        } finally {
            Arrays.fill(secret, '\0');
        }
    }
}
