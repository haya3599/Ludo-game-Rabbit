package Model;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;

/** Local passwords get fresh salts. The shared educational demo ships with a precomputed hash. */
record PasswordHash(byte[] salt, byte[] hash, int iterations) {
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final int MAX_LENGTH = 128;
    private static final SecureRandom RANDOM = new SecureRandom();
    static final PasswordHash DUMMY = new PasswordHash(new byte[SALT_BYTES], new byte[HASH_BYTES], ITERATIONS);

    static PasswordHash fromHex(String salt, String hash, int iterations) {
        var hex = HexFormat.of();
        if (salt.length() != 2 * SALT_BYTES || hash.length() != 2 * HASH_BYTES || iterations != ITERATIONS) {
            throw new IllegalArgumentException("Invalid PBKDF2 parameters.");
        }
        return new PasswordHash(hex.parseHex(salt), hex.parseHex(hash), iterations);
    }

    static PasswordHash create(char[] password) {
        if (!validInput(password) || Character.codePointCount(password, 0, password.length) < 12
                || blank(password)) {
            throw new IllegalArgumentException("Use a password of 12 to 128 characters.");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return new PasswordHash(salt, derive(password, salt, ITERATIONS), ITERATIONS);
    }

    private static boolean blank(char[] password) {
        for (char character : password) {
            if (!Character.isWhitespace(character)) {
                return false;
            }
        }
        return true;
    }

    static boolean validInput(char[] password) {
        return password != null && password.length > 0 && password.length <= 2 * MAX_LENGTH
                && Character.codePointCount(password, 0, password.length) <= MAX_LENGTH;
    }

    boolean matches(char[] password) {
        byte[] candidate = derive(password, salt, iterations);
        try {
            return MessageDigest.isEqual(hash, candidate);
        } finally {
            Arrays.fill(candidate, (byte) 0);
        }
    }

    private static byte[] derive(char[] password, byte[] salt, int iterations) {
        var specification = new PBEKeySpec(password, salt, iterations, HASH_BYTES * Byte.SIZE);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(specification).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Password hashing is unavailable.", exception);
        } finally {
            specification.clearPassword();
        }
    }
}
