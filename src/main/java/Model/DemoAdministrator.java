package Model;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.function.Function;

/** Seeds a public demo account or a pair supplied by the installation owner. */
final class DemoAdministrator {
    private static final String EMAIL_VARIABLE = "LUDO_DEMO_ADMIN_EMAIL";
    private static final String PASSWORD_VARIABLE = "LUDO_DEMO_ADMIN_PASSWORD";
    // These values are public demo credentials documented in README.md.
    private static final String PUBLIC_EMAIL = "demo.admin@ludo.example";
    private static final String PUBLIC_PASSWORD = "LudoRoyal-Demo-Only!";

    private DemoAdministrator() {}

    static Void seed(Connection connection, Function<String, String> environment) throws SQLException {
        String email = environment.apply(EMAIL_VARIABLE);
        String password = environment.apply(PASSWORD_VARIABLE);
        if (email == null && password == null) {
            email = PUBLIC_EMAIL;
            password = PUBLIC_PASSWORD;
        } else if (email == null || password == null || email.isBlank() || password.isBlank()) {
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
        return null;
    }
}
