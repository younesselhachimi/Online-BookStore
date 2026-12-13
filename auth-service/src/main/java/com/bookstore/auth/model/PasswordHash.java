package com.bookstore.auth.model;

import java.util.Base64;

public record PasswordHash(String algorithm, int iterations, int keyLength,
                           String salt, String hash) {

    public PasswordHash {
        if (!"PBKDF2WithHmacSHA256".equals(algorithm)
                || iterations <= 0 || keyLength <= 0 || keyLength % 8 != 0) {
            throw new IllegalArgumentException("Invalid password hash parameters");
        }
        if (salt == null || hash == null) {
            throw new IllegalArgumentException("Salt and hash are required");
        }
        byte[] saltBytes = Base64.getDecoder().decode(salt);
        byte[] hashBytes = Base64.getDecoder().decode(hash);
        if (saltBytes.length == 0 || hashBytes.length != keyLength / 8) {
            throw new IllegalArgumentException("Invalid salt or hash length");
        }
    }

    @Override
    public String toString() {
        return "PasswordHash[REDACTED]";
    }
}
