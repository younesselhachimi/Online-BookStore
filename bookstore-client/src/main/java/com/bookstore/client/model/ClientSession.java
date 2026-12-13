package com.bookstore.client.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * In-memory session shared by the JavaFX thread and background request threads.
 * Each sign-in or sign-out starts a new generation; a token refresh keeps it.
 */
public final class ClientSession {
    private LoginResponse current;
    private long generation;

    public synchronized void setSession(LoginResponse login) {
        current = Objects.requireNonNull(login);
        generation++;
    }

    public synchronized void clear() {
        current = null;
        generation++;
    }

    /** The current login and its generation, or null when signed out. */
    public synchronized Snapshot snapshot() {
        return current == null ? null : new Snapshot(generation, current);
    }

    public synchronized long generation() { return generation; }

    /** Stores renewed tokens only if the same login is still active. */
    public synchronized boolean replace(long expectedGeneration, LoginResponse fresh) {
        if (current == null || generation != expectedGeneration) return false;
        current = Objects.requireNonNull(fresh);
        return true;
    }

    /** Ends the session only if it is still the given login. */
    public synchronized boolean clearIf(long expectedGeneration) {
        if (current == null || generation != expectedGeneration) return false;
        clear();
        return true;
    }

    /** True while nobody has signed in since the sign-out that produced this generation. */
    public synchronized boolean isSignedOutAt(long expectedGeneration) {
        return current == null && generation == expectedGeneration;
    }

    /** True if the given login was the last one and it has ended, with no login since. */
    public synchronized boolean endedLogin(long loginGeneration) {
        return isSignedOutAt(loginGeneration + 1);
    }

    public synchronized String getToken() { return current == null ? null : current.token(); }
    public synchronized String getRefreshToken() { return current == null ? null : current.refreshToken(); }
    public synchronized boolean isAdmin() { return current != null && "ADMIN".equals(current.role()); }

    public record Snapshot(long generation, LoginResponse login) { }

    public record LoginResponse(String token, long userId, String role, String refreshToken,
                                String expiresAt, String refreshExpiresAt) {
        public LoginResponse {
            if (token == null || !token.matches("[A-Za-z0-9_-]{43}")
                    || refreshToken == null || !refreshToken.matches("[A-Za-z0-9_-]{43}")
                    || token.equals(refreshToken) || userId <= 0 || role == null
                    || !Set.of("CUSTOMER", "ADMIN").contains(role)
                    || expiresAt == null || refreshExpiresAt == null) {
                throw new IllegalArgumentException("Incomplete login response");
            }
            if (Instant.parse(expiresAt).isAfter(Instant.parse(refreshExpiresAt))) {
                throw new IllegalArgumentException("Invalid login expiration times");
            }
        }

        public Instant accessExpiresAt() { return Instant.parse(expiresAt); }

        @Override public String toString() { return "LoginResponse[userId=" + userId + ", role=" + role + "]"; }
    }
}
