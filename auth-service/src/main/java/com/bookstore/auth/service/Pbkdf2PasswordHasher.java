package com.bookstore.auth.service;

import com.bookstore.auth.model.PasswordHash;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public final class Pbkdf2PasswordHasher implements PasswordHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 600_000;
    private static final int KEY_LENGTH = 256;
    private static final int SALT_BYTES = 16;

    private final SecureRandom random = new SecureRandom();

    @Override
    public PasswordHash hash(char[] password) {
        requirePassword(password);
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        byte[] hash = derive(password, salt, ALGORITHM, ITERATIONS, KEY_LENGTH);
        return new PasswordHash(ALGORITHM, ITERATIONS, KEY_LENGTH,
                Base64.getEncoder().encodeToString(salt),
                Base64.getEncoder().encodeToString(hash));
    }

    @Override
    public boolean verify(char[] password, PasswordHash stored) {
        requirePassword(password);
        if (stored == null) {
            throw new IllegalArgumentException("Stored password hash is required");
        }
        byte[] salt = Base64.getDecoder().decode(stored.salt());
        byte[] expected = Base64.getDecoder().decode(stored.hash());
        byte[] actual = derive(password, salt, stored.algorithm(),
                stored.iterations(), stored.keyLength());
        return MessageDigest.isEqual(expected, actual);
    }

    private static byte[] derive(char[] password, byte[] salt, String algorithm,
                                 int iterations, int keyLength) {
        PBEKeySpec specification = new PBEKeySpec(password, salt, iterations, keyLength);
        try {
            return SecretKeyFactory.getInstance(algorithm)
                    .generateSecret(specification).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not derive password hash", exception);
        } finally {
            specification.clearPassword();
        }
    }

    private static void requirePassword(char[] password) {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("Password must not be empty");
        }
    }
}
