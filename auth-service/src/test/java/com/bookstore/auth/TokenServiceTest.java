package com.bookstore.auth;

import com.bookstore.auth.exception.AuthenticationException;
import com.bookstore.auth.model.*;
import com.bookstore.auth.service.TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class TokenServiceTest {
    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private static final Duration LIFETIME = Duration.ofMinutes(30);
    private final AuthTestRepositories.Users users = new AuthTestRepositories.Users();
    private final AuthTestRepositories.Tokens sessions = new AuthTestRepositories.Tokens();
    private final User user = users.add("customer@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
    private final TokenService tokens = serviceAt(NOW);

    private TokenService serviceAt(Instant now) {
        return new TokenService(users, sessions, Clock.fixed(now, ZoneOffset.UTC), LIFETIME);
    }

    @Test
    void issuesDifferentRandomTokensAndStoresOnlyTheirHashes() throws Exception {
        String first = tokens.issueToken(user.id());
        String second = tokens.issueToken(user.id());
        assertNotEquals(first, second);
        assertEquals(32, Base64.getUrlDecoder().decode(first).length);
        String hash = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(first.getBytes(StandardCharsets.US_ASCII)));
        Session stored = sessions.findByTokenHash(hash);
        assertNotNull(stored);
        assertEquals(user.id(), stored.userId());
        assertEquals(NOW.plus(LIFETIME), stored.expiresAt());
        assertNull(sessions.findByTokenHash(first));
        assertEquals(2, sessions.rows.size());
        assertEquals(new AuthenticatedUser(user.id(), Role.CUSTOMER), tokens.validateToken(first));
        assertEquals(new AuthenticatedUser(user.id(), Role.CUSTOMER), tokens.validateToken(second));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void checksExpirationBeforeAtAndAfterTheDeadline(long seconds) {
        String raw = tokens.issueToken(user.id());
        TokenService atBoundary = serviceAt(NOW.plus(LIFETIME).plusSeconds(seconds));
        if (seconds < 0) {
            assertEquals(user.id(), atBoundary.validateToken(raw).userId());
        } else {
            assertThrows(AuthenticationException.class, () -> atBoundary.validateToken(raw));
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "bad-token", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void rejectsMissingMalformedAndUnknownTokens(String raw) {
        assertEquals("Invalid or expired token",
                assertThrows(AuthenticationException.class, () -> tokens.validateToken(raw)).getMessage());
    }

    @Test
    void rejectsTokensWhoseUserWasDeleted() {
        String raw = tokens.issueToken(user.id());
        users.rows.remove(user.id());
        assertThrows(AuthenticationException.class, () -> tokens.validateToken(raw));
    }

    @Test
    void returnsTheUsersCurrentRole() {
        String raw = tokens.issueToken(user.id());
        users.rows.put(user.id(), new User(user.id(), user.email(), user.passwordHash(), Role.ADMIN));
        assertEquals(Role.ADMIN, tokens.validateToken(raw).role());
    }

    @Test
    void refusesToIssueTokensForUnknownUsers() {
        assertThrows(IllegalArgumentException.class, () -> tokens.issueToken(999));
        assertTrue(sessions.rows.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rejectsNonpositiveLifetimes(long seconds) {
        assertThrows(IllegalArgumentException.class, () -> new TokenService(users, sessions,
                Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofSeconds(seconds)));
    }
}
