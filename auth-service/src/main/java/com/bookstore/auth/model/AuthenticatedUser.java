package com.bookstore.auth.model;

public record AuthenticatedUser(long userId, Role role) {
    public AuthenticatedUser {
        if (userId <= 0 || role == null) {
            throw new IllegalArgumentException("Verified identity requires a positive user ID and role");
        }
    }
}
