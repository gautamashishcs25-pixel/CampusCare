package com.campuscare.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import java.util.Objects;

/**
 * Utility for securely hashing and verifying user passwords using PBKDF2-HMAC-SHA256.
 * Encodes hashes as {@code pbkdf2_sha256$<iterations>$<saltBase64>$<hashBase64>},
 * fitting comfortably within the {@code users.password_hash VARCHAR(255)} column.
 */
public final class PasswordHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String PREFIX = "pbkdf2_sha256";
    private static final int ITERATIONS = 65536;
    private static final int SALT_BYTES = 16;
    private static final int KEY_LENGTH_BITS = 256;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private PasswordHasher() {
        throw new UnsupportedOperationException("PasswordHasher is a utility class and cannot be instantiated.");
    }

    /**
     * Hashes a plaintext password using a random 128-bit salt and PBKDF2-HMAC-SHA256.
     *
     * @param rawPassword the plaintext password (must not be {@code null} or blank)
     * @return the formatted password hash string
     */
    public static String hash(String rawPassword) {
        Objects.requireNonNull(rawPassword, "Password must not be null");
        if (rawPassword.isBlank()) {
            throw new IllegalArgumentException("Password must not be blank.");
        }

        byte[] salt = new byte[SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        byte[] derived = pbkdf2(rawPassword.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS);

        Base64.Encoder encoder = Base64.getEncoder();
        return PREFIX
                + "$" + ITERATIONS
                + "$" + encoder.encodeToString(salt)
                + "$" + encoder.encodeToString(derived);
    }

    /**
     * Verifies a plaintext password against a stored PBKDF2 hash string using
     * constant-time byte comparison.
     *
     * @param rawPassword the candidate plaintext password
     * @param storedHash  the stored hash string from the database
     * @return {@code true} if the password matches the stored hash, {@code false} otherwise
     */
    public static boolean verify(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || storedHash.isBlank()) {
            return false;
        }

        String[] parts = storedHash.split("\\$");
        if (parts.length != 4 || !PREFIX.equals(parts[0])) {
            return false;
        }

        try {
            int iterations = Integer.parseInt(parts[1]);
            if (iterations <= 0) {
                return false;
            }
            Base64.Decoder decoder = Base64.getDecoder();
            byte[] salt = decoder.decode(parts[2]);
            byte[] expectedHash = decoder.decode(parts[3]);
            byte[] actualHash = pbkdf2(rawPassword.toCharArray(), salt, iterations, expectedHash.length * 8);
            return MessageDigest.isEqual(expectedHash, actualHash);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyLengthBits) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException ex) {
            throw new IllegalStateException("PBKDF2 password hashing algorithm is unavailable.", ex);
        } finally {
            spec.clearPassword();
        }
    }
}
