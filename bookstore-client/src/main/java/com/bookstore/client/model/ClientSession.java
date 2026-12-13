package com.bookstore.client.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/** In-memory session, currently accessed only on the JavaFX application thread. */
public final class ClientSession {
    private LoginResponse current;

    public void setSession(LoginResponse login) { current = Objects.requireNonNull(login); }
    public void clear() { current = null; }
    public String getToken() { return current == null ? null : current.token(); }
    public String getRefreshToken() { return current == null ? null : current.refreshToken(); }
    public boolean isAdmin() { return current != null && "ADMIN".equals(current.role()); }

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

        @Override public String toString() { return "LoginResponse[userId=" + userId + ", role=" + role + "]"; }
    }
}
