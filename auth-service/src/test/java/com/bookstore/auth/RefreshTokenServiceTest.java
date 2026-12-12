package com.bookstore.auth;

import com.bookstore.auth.exception.AuthenticationException;
import com.bookstore.auth.model.*;
import com.bookstore.auth.service.TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenServiceTest {
    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private final AuthTestRepositories.Users users = new AuthTestRepositories.Users();
    private final AuthTestRepositories.Tokens sessions = new AuthTestRepositories.Tokens();
    private final User user = users.add("customer@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);

    private TokenService at(Instant time) {
        return new TokenService(users, sessions, Clock.fixed(time, ZoneOffset.UTC), Duration.ofMinutes(30));
    }

    @Test
    void renewsExpiredAccessWithoutExtendingTheLoginDeadline() {
        var original = at(NOW).issueSession(user.id());
        var later = at(NOW.plusSeconds(1800));
        assertThrows(AuthenticationException.class, () -> later.validateToken(original.token()));
        var renewed = later.refreshToken(original.refreshToken());
        assertNotEquals(original.token(), renewed.token());
        assertNotEquals(original.refreshToken(), renewed.refreshToken());
        assertEquals(original.refreshExpiresAt(), renewed.refreshExpiresAt());
        assertEquals(NOW.plusSeconds(3600), renewed.expiresAt());
        assertEquals(user.id(), later.validateToken(renewed.token()).userId());
        assertFalse(sessions.refreshRows.containsKey(original.refreshToken()));
        assertFalse(renewed.toString().contains(renewed.refreshToken()));
    }

    @Test
    void reuseRevokesTheLoginButNotAnotherLogin() {
        var service = at(NOW);
        var first = service.issueSession(user.id());
        var independent = service.issueSession(user.id());
        var renewed = service.refreshToken(first.refreshToken());
        assertThrows(AuthenticationException.class, () -> service.refreshToken(first.refreshToken()));
        assertThrows(AuthenticationException.class, () -> service.validateToken(renewed.token()));
        assertThrows(AuthenticationException.class, () -> service.refreshToken(renewed.refreshToken()));
        assertEquals(user.id(), service.validateToken(independent.token()).userId());
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void checksRefreshExpirationBoundaries(long offset) {
        var original = at(NOW).issueSession(user.id());
        var service = at(original.refreshExpiresAt().plusSeconds(offset));
        if (offset < 0) {
            var renewed = service.refreshToken(original.refreshToken());
            assertEquals(original.refreshExpiresAt(), renewed.expiresAt());
        } else assertThrows(AuthenticationException.class, () -> service.refreshToken(original.refreshToken()));
    }

    @Test
    void logoutRevokesAccessAndRefreshAndIsIdempotent() {
        var service = at(NOW);
        var pair = service.issueSession(user.id());
        service.logout(pair.refreshToken());
        service.logout(pair.refreshToken());
        assertThrows(AuthenticationException.class, () -> service.validateToken(pair.token()));
        assertThrows(AuthenticationException.class, () -> service.refreshToken(pair.refreshToken()));
    }

    @Test
    void rejectsWrongTokenTypeMissingTokensAndDeletedUsers() {
        var service = at(NOW);
        var pair = service.issueSession(user.id());
        for (String invalid : new String[]{null, "", "bad", "A".repeat(43), pair.token()}) {
            assertThrows(AuthenticationException.class, () -> service.refreshToken(invalid));
        }
        assertThrows(AuthenticationException.class, () -> service.validateToken(pair.refreshToken()));
        users.rows.remove(user.id());
        assertThrows(AuthenticationException.class, () -> service.refreshToken(pair.refreshToken()));
    }

    @Test
    void failedSaveLeavesTheOldRefreshTokenUsableAndReturnsCurrentRole() {
        var service = at(NOW);
        var pair = service.issueSession(user.id());
        sessions.failSave = true;
        assertThrows(IllegalStateException.class, () -> service.refreshToken(pair.refreshToken()));
        sessions.failSave = false;
        users.rows.put(user.id(), new User(user.id(), user.email(), user.passwordHash(), Role.ADMIN));
        assertEquals(Role.ADMIN, service.refreshToken(pair.refreshToken()).role());
    }
}
