package com.bookstore.auth.model;

public record SessionResult(String token, long userId, Role role, String refreshToken,
                            java.time.Instant expiresAt, java.time.Instant refreshExpiresAt) {

    public SessionResult {
        if (token == null || token.isBlank() || userId <= 0 || role == null
                || refreshToken == null || refreshToken.isBlank() || token.equals(refreshToken)
                || expiresAt == null || refreshExpiresAt == null || expiresAt.isAfter(refreshExpiresAt)) {
            throw new IllegalArgumentException("Login result requires tokens, expiration times and identity");
        }
    }

    @Override
    public String toString() {
        return "SessionResult[userId=" + userId + ", role=" + role + ", token=REDACTED]";
    }
}
