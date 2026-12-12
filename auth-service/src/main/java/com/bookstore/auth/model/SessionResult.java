package com.bookstore.auth.model;

public record SessionResult(String token, long userId, Role role) {

    public SessionResult {
        if (token == null || token.isBlank() || userId <= 0 || role == null) {
            throw new IllegalArgumentException("Login result requires a token, positive user ID and role");
        }
    }

    @Override
    public String toString() {
        return "SessionResult[userId=" + userId + ", role=" + role + ", token=REDACTED]";
    }
}
