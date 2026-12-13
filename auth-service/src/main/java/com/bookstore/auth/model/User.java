package com.bookstore.auth.model;

import java.util.Locale;

public record User(long id, String email, PasswordHash passwordHash, Role role) {

    public User {
        if (id <= 0 || passwordHash == null || role == null) {
            throw new IllegalArgumentException("User requires a positive ID, password hash and role");
        }
        email = normalizeEmail(email);
    }

    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank() || email.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Email is required and must not contain NUL");
        }
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
