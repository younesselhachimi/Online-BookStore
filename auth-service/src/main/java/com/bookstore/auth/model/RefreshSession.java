package com.bookstore.auth.model;

import java.time.Instant;
import java.util.UUID;

/** Contains hashes only; the raw refresh token is returned to the caller once. */
public record RefreshSession(String tokenHash, UUID familyId, long userId,
                             Instant expiresAt, boolean used, boolean revoked) {
    public RefreshSession {
        if (tokenHash == null || !tokenHash.matches("[A-Za-z0-9_-]{43}")
                || familyId == null || userId <= 0 || expiresAt == null) {
            throw new IllegalArgumentException("Invalid refresh session");
        }
    }
}
