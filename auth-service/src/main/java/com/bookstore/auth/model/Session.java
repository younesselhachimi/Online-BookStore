package com.bookstore.auth.model;

import java.time.Instant;
import java.util.Objects;

public record Session(String tokenHash, long userId, Instant expiresAt) {

    public Session {
        if (tokenHash == null || tokenHash.isBlank() || userId <= 0 || expiresAt == null) {
            throw new IllegalArgumentException("Session requires a token hash, positive user ID and expiry");
        }
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(Objects.requireNonNull(now));
    }
}
