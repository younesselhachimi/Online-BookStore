package com.bookstore.auth.service;

import com.bookstore.auth.exception.AuthenticationException;
import com.bookstore.auth.model.AuthenticatedUser;
import com.bookstore.auth.model.Session;
import com.bookstore.auth.model.User;
import com.bookstore.auth.repository.TokenRepository;
import com.bookstore.auth.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Objects;

public final class TokenService {

    private final UserRepository users;
    private final TokenRepository sessions;
    private final Clock clock;
    private final Duration lifetime;
    private final SecureRandom random = new SecureRandom();

    public TokenService(UserRepository users, TokenRepository sessions,
                        Clock clock, Duration lifetime) {
        this.users = Objects.requireNonNull(users);
        this.sessions = Objects.requireNonNull(sessions);
        this.clock = Objects.requireNonNull(clock);
        this.lifetime = Objects.requireNonNull(lifetime);
        if (lifetime.isZero() || lifetime.isNegative()) {
            throw new IllegalArgumentException("Token lifetime must be positive");
        }
    }

    public String issueToken(long userId) {
        if (userId <= 0 || users.findById(userId) == null) {
            throw new IllegalArgumentException("Unknown user ID");
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Session session = new Session(hashToken(rawToken), userId,
                clock.instant().plus(lifetime));
        sessions.save(session);
        return rawToken;
    }

    public AuthenticatedUser validateToken(String rawToken) {
        if (rawToken == null || !rawToken.matches("[A-Za-z0-9_-]{43}")) {
            throw invalidToken();
        }
        Session session = sessions.findByTokenHash(hashToken(rawToken));
        if (session == null || session.isExpired(clock.instant())) {
            throw invalidToken();
        }
        User user = users.findById(session.userId());
        if (user == null) throw invalidToken();
        return new AuthenticatedUser(user.id(), user.role());
    }

    private static String hashToken(String rawToken) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static AuthenticationException invalidToken() {
        return new AuthenticationException("Invalid or expired token");
    }
}
