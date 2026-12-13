package com.bookstore.auth;

import com.bookstore.auth.exception.*;
import com.bookstore.auth.model.*;
import com.bookstore.auth.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.time.*;

import static org.junit.jupiter.api.Assertions.*;

class AuthServiceTest {
    private static final char[] PASSWORD = "  my bookstore password  ".toCharArray();
    private final AuthTestRepositories.Users users = new AuthTestRepositories.Users();
    private final AuthTestRepositories.Tokens sessions = new AuthTestRepositories.Tokens();
    private final Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();
    private final TokenService tokens = new TokenService(users, sessions,
            Clock.fixed(Instant.parse("2030-01-01T12:00:00Z"), ZoneOffset.UTC), Duration.ofMinutes(30));
    private final AuthService auth = new AuthService(users, hasher, tokens);

    @Test
    void registersANormalizedCustomerWithARealPasswordHash() {
        User user = auth.register("  Customer@Example.com  ", PASSWORD);
        assertTrue(user.id() > 0);
        assertEquals("customer@example.com", user.email());
        assertEquals(Role.CUSTOMER, user.role());
        assertSame(user, users.findById(user.id()));
        assertTrue(hasher.verify(PASSWORD, user.passwordHash()));
        assertNotEquals(new String(PASSWORD), user.passwordHash().hash());
        assertTrue(sessions.rows.isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "invalid", "a@", "@example.com", "a@exam ple.com"})
    void rejectsInvalidEmailWithoutSaving(String email) {
        assertThrows(IllegalArgumentException.class, () -> auth.register(email, PASSWORD));
        assertTrue(users.rows.isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "short", "               "})
    void rejectsInvalidPasswordWithoutSaving(String password) {
        assertThrows(IllegalArgumentException.class, () -> auth.register("a@example.com",
                password == null ? null : password.toCharArray()));
        assertTrue(users.rows.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {15, 128})
    void acceptsPasswordLengthBoundaries(int length) {
        assertEquals(Role.CUSTOMER, auth.register("a@example.com", "x".repeat(length).toCharArray()).role());
    }

    @Test
    void rejectsTooLongPasswordsAndDuplicateEmailsWithoutChangingUsers() {
        assertThrows(IllegalArgumentException.class,
                () -> auth.register("a@example.com", "x".repeat(129).toCharArray()));
        User existing = users.add("customer@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        assertThrows(EmailAlreadyUsedException.class,
                () -> auth.register(" CUSTOMER@EXAMPLE.COM ", PASSWORD));
        assertEquals(1, users.rows.size());
        assertSame(existing, users.findById(existing.id()));
    }

    @Test
    void propagatesDuplicateRejectionDuringInsertion() {
        users.rejectInsert = true;
        assertThrows(EmailAlreadyUsedException.class, () -> auth.register("a@example.com", PASSWORD));
        assertTrue(users.rows.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CUSTOMER", "ADMIN"})
    void logsInWithNormalizedEmailAndReturnsTheStoredRole(String role) {
        User user = users.add("customer@example.com", AuthTestRepositories.HASH, Role.valueOf(role));
        SessionResult result = auth.login(" CUSTOMER@Example.com ", "password".toCharArray());
        assertEquals(user.id(), result.userId());
        assertEquals(user.role(), result.role());
        assertEquals(new AuthenticatedUser(user.id(), user.role()), tokens.validateToken(result.token()));
        assertEquals(1, sessions.rows.size());
        assertFalse(sessions.rows.containsKey(result.token()));
    }

    @ParameterizedTest
    @CsvSource(value = {"missing@example.com,password", "customer@example.com,incorrect",
            "NULL,password", "customer@example.com,NULL", "invalid,password"}, nullValues = "NULL")
    void rejectsInvalidCredentialsWithoutIssuingTokens(String email, String password) {
        users.add("customer@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        AuthenticationException error = assertThrows(AuthenticationException.class,
                () -> auth.login(email, password == null ? null : password.toCharArray()));
        assertEquals("Invalid email or password", error.getMessage());
        assertTrue(sessions.rows.isEmpty());
        assertEquals(1, users.rows.size());
    }

    @Test
    void doesNotReturnALoginTokenWhenSessionStorageFails() {
        users.add("customer@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        sessions.failSave = true;
        assertThrows(IllegalStateException.class,
                () -> auth.login("customer@example.com", "password".toCharArray()));
        assertTrue(sessions.rows.isEmpty());
    }
}
