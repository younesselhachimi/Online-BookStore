package com.bookstore.auth;

import com.bookstore.auth.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class AuthModelTest {

    private final PasswordHash hash = new PasswordHash("PBKDF2WithHmacSHA256", 2, 128,
            "c2FsdA==", "rk0Mla9rRtMtCt/5KPBt0A==");

    @Test
    void normalizesEmailAndRedactsSensitiveValuesInToString() {
        User user = new User(1, "  CUSTOMER@Example.com  ", hash, Role.CUSTOMER);
        assertEquals("customer@example.com", user.email());
        assertFalse(user.toString().contains(hash.hash()));
        assertFalse(new SessionResult("raw-token", 1, Role.CUSTOMER, "refresh-token", Instant.EPOCH, Instant.EPOCH)
                .toString().contains("raw-token"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void rejectsMissingEmail(String email) {
        assertThrows(IllegalArgumentException.class,
                () -> new User(1, email, hash, Role.CUSTOMER));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rejectsInvalidUserIds(long id) {
        assertThrows(IllegalArgumentException.class,
                () -> new User(id, "a@example.com", hash, Role.CUSTOMER));
        assertThrows(IllegalArgumentException.class,
                () -> new Session("token-hash", id, Instant.EPOCH));
        assertThrows(IllegalArgumentException.class,
                () -> new SessionResult("raw-token", id, Role.CUSTOMER, "refresh-token", Instant.EPOCH, Instant.EPOCH));
    }

    @Test
    void checksExpiryBeforeAtAndAfterTheBoundary() {
        Instant expiry = Instant.parse("2030-01-01T12:00:00Z");
        Session session = new Session("token-hash", 1, expiry);
        assertFalse(session.isExpired(expiry.minusSeconds(1)));
        assertTrue(session.isExpired(expiry));
        assertTrue(session.isExpired(expiry.plusSeconds(1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "!", "YWJj"})
    void rejectsMalformedStoredHashes(String value) {
        assertThrows(IllegalArgumentException.class,
                () -> new PasswordHash("PBKDF2WithHmacSHA256", 2, 128, "c2FsdA==", value));
    }

    @ParameterizedTest
    @CsvSource({"OTHER, 2, 128", "PBKDF2WithHmacSHA256, 0, 128",
            "PBKDF2WithHmacSHA256, 2, 0", "PBKDF2WithHmacSHA256, 2, 127"})
    void rejectsInvalidHashParameters(String algorithm, int iterations, int keyLength) {
        assertThrows(IllegalArgumentException.class,
                () -> new PasswordHash(algorithm, iterations, keyLength, hash.salt(), hash.hash()));
    }
}
