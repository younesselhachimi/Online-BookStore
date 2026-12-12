package com.bookstore.auth.api;

import com.bookstore.auth.model.Role;

public final class AuthMessages {
    private AuthMessages() { }

    public record CredentialsRequest(String email, String password) {
        @Override public String toString() { return "CredentialsRequest[REDACTED]"; }
    }
    public record TokenRequest(String token) {
        @Override public String toString() { return "TokenRequest[REDACTED]"; }
    }
    public record RegisterResponse(long userId) { }
    public record LoginResponse(String token, long userId, Role role, String refreshToken,
                                String expiresAt, String refreshExpiresAt) {
        public static LoginResponse from(com.bookstore.auth.model.SessionResult result) {
            return new LoginResponse(result.token(), result.userId(), result.role(), result.refreshToken(),
                    result.expiresAt().toString(), result.refreshExpiresAt().toString());
        }
        @Override public String toString() { return "LoginResponse[REDACTED]"; }
    }
    public record IdentityResponse(long userId, Role role) { }
    public record ErrorResponse(String code, String message, String correlationId) { }
}
