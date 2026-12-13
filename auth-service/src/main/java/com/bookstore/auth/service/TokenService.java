package com.bookstore.auth.service;

import com.bookstore.auth.exception.AuthenticationException;
import com.bookstore.auth.model.AuthenticatedUser;
import com.bookstore.auth.model.Session;
import com.bookstore.auth.model.User;
import com.bookstore.auth.model.RefreshSession;
import com.bookstore.auth.model.SessionResult;
import com.bookstore.auth.repository.RefreshTokenRepository;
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
import java.util.UUID;
import java.time.Instant;

public final class TokenService {

    private final UserRepository users;
    private final TokenRepository sessions;
    private final Clock clock;
    private final Duration lifetime;
    private final SecureRandom random = new SecureRandom();
    private final RefreshTokenRepository refreshSessions;
    private static final Duration REFRESH_LIFETIME = Duration.ofDays(7);

    public TokenService(UserRepository users, TokenRepository sessions,
                        Clock clock, Duration lifetime) {
        this(users, sessions, sessions instanceof RefreshTokenRepository refresh ? refresh : null, clock, lifetime);
    }

    public TokenService(UserRepository users, TokenRepository sessions, RefreshTokenRepository refreshSessions,
                        Clock clock, Duration lifetime) {
        this.users = Objects.requireNonNull(users);
        this.sessions = Objects.requireNonNull(sessions);
        this.clock = Objects.requireNonNull(clock);
        this.lifetime = Objects.requireNonNull(lifetime);
        this.refreshSessions = refreshSessions;
        if (lifetime.isZero() || lifetime.isNegative()) {
            throw new IllegalArgumentException("Token lifetime must be positive");
        }
    }

    public SessionResult issueSession(long userId) {
        User user = users.findById(userId);
        if (user == null) throw new IllegalArgumentException("Unknown user ID");
        Instant deadline = clock.instant().plus(REFRESH_LIFETIME);
        SessionResult pair = newPair(user, deadline);
        requireRefreshRepository().create(access(pair), refresh(pair, UUID.randomUUID()));
        return pair;
    }

    public SessionResult refreshToken(String rawToken) {
        requireToken(rawToken);
        String hash = hashToken(rawToken);
        RefreshSession stored = requireRefreshRepository().findRefresh(hash);
        if (stored == null || stored.revoked() || !stored.expiresAt().isAfter(clock.instant())) throw invalidToken();
        User user = users.findById(stored.userId());
        if (user == null) throw invalidToken();
        SessionResult pair = newPair(user, stored.expiresAt());
        if (!refreshSessions.rotate(hash, access(pair), refresh(pair, stored.familyId()), clock.instant())) {
            throw invalidToken();
        }
        return pair;
    }

    public void logout(String rawRefreshToken) {
        requireToken(rawRefreshToken);
        requireRefreshRepository().revoke(hashToken(rawRefreshToken));
    }

    private SessionResult newPair(User user, Instant deadline) {
        Instant accessDeadline = clock.instant().plus(lifetime);
        if (accessDeadline.isAfter(deadline)) accessDeadline = deadline;
        return new SessionResult(randomToken(), user.id(), user.role(), randomToken(), accessDeadline, deadline);
    }

    private static Session access(SessionResult pair) {
        return new Session(hashToken(pair.token()), pair.userId(), pair.expiresAt());
    }

    private static RefreshSession refresh(SessionResult pair, UUID family) {
        return new RefreshSession(hashToken(pair.refreshToken()), family, pair.userId(), pair.refreshExpiresAt(), false, false);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private RefreshTokenRepository requireRefreshRepository() {
        return Objects.requireNonNull(refreshSessions, "Refresh repository must be configured");
    }

    private static void requireToken(String raw) {
        if (raw == null || !raw.matches("[A-Za-z0-9_-]{43}")) throw invalidToken();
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
