package com.gym.util;

import com.gym.exception.ValidationException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Password hashing for administrator accounts (PBKDF2WithHmacSHA256).
 *
 * <p>Work factor follows the OWASP Password Storage Cheat Sheet's current recommendation
 * (600,000 iterations for PBKDF2-HMAC-SHA256; HMAC-SHA-256 is the NIST-recommended PRF).
 * Source: https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html
 *
 * <p>Stored format is self-describing and versioned:
 * {@code pbkdf2$<iterations>$<base64 salt>$<base64 hash>}. Rows written before hashing was
 * introduced hold the raw password instead; {@link #isHashed(String)} distinguishes the two
 * so sign-in can verify legacy rows and upgrade them transparently. Hashing is one-way: an
 * upgraded row can never be turned back into the original password, and app versions without
 * this class cannot sign an upgraded account in.
 */
public final class Passwords {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String FORMAT_PREFIX = "pbkdf2";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int KEY_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Passwords() {
    }

    /** Shortest password the app accepts for a staff account (rule 16). */
    public static final int MIN_LENGTH = 4;

    /**
     * Enforces the one password rule at the point where a plaintext password becomes a stored
     * credential. It cannot live in the DAO, which only ever sees the hash, so every entry point
     * that creates or resets a staff password calls this before {@link #hash(char[])}: the staff
     * screen and the console's staff menu.
     *
     * @throws ValidationException when the password is missing or shorter than {@link #MIN_LENGTH}
     */
    public static void requireAcceptable(char[] password) throws ValidationException {
        if (password == null || password.length < MIN_LENGTH) {
            throw new ValidationException("Password must be at least " + MIN_LENGTH + " characters");
        }
    }

    /** True when the stored value is a versioned PBKDF2 record rather than a legacy raw password. */
    public static boolean isHashed(String stored) {
        return stored != null && stored.startsWith(FORMAT_PREFIX + "$");
    }

    /** Hashes a password into the versioned storage format. */
    public static String hash(char[] password) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] key = derive(password, salt, ITERATIONS);
        return FORMAT_PREFIX + "$" + ITERATIONS + "$"
                + Base64.getEncoder().encodeToString(salt) + "$"
                + Base64.getEncoder().encodeToString(key);
    }

    /**
     * Verifies a password against a stored record (any iteration count the record names, so a
     * future work-factor bump still reads old rows). Strict parsing: a malformed record never
     * authenticates.
     */
    public static boolean verify(char[] password, String stored) {
        if (password == null || stored == null) {
            return false;
        }
        String[] parts = stored.split("\\$");
        if (parts.length != 4 || !FORMAT_PREFIX.equals(parts[0])) {
            return false;
        }
        final int iterations;
        final byte[] salt;
        final byte[] expected;
        try {
            iterations = Integer.parseInt(parts[1]);
            if (iterations <= 0) {
                return false;
            }
            salt = Base64.getDecoder().decode(parts[2]);
            expected = Base64.getDecoder().decode(parts[3]);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (salt.length == 0 || expected.length == 0) {
            return false;
        }
        byte[] actual = derive(password, salt, iterations);
        return MessageDigest.isEqual(expected, actual);
    }

    private static byte[] derive(char[] password, byte[] salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_BITS);
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 is not available on this JVM", e);
        }
    }
}
