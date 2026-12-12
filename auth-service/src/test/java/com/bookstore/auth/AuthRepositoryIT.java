package com.bookstore.auth;

import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.auth.exception.EmailAlreadyUsedException;
import com.bookstore.auth.model.*;
import com.bookstore.auth.repository.*;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

import java.sql.*;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class AuthRepositoryIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18")
            .withDatabaseName("auth_test").withInitScript("db/schema.sql");
    private DatabaseConnection database;
    private PostgresUserRepository users;
    private PostgresTokenRepository sessions;

    @BeforeEach
    void reset() throws SQLException {
        database = new DatabaseConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE refresh_sessions, session_families, sessions, users RESTART IDENTITY");
        }
        users = new PostgresUserRepository(database);
        sessions = new PostgresTokenRepository(database);
    }

    @Test
    void savesFindsAndRejectsDuplicateNormalizedEmails() {
        User saved = users.add(" CUSTOMER@Example.com ", AuthTestRepositories.HASH, Role.CUSTOMER);
        assertTrue(saved.id() > 0);
        assertEquals(saved, users.findById(saved.id()));
        assertEquals(saved, users.findByEmail(" customer@EXAMPLE.COM "));
        assertEquals(AuthTestRepositories.HASH, users.findById(saved.id()).passwordHash());
        assertNull(users.findById(999));
        assertNull(users.findByEmail("missing@example.com"));
        assertThrows(EmailAlreadyUsedException.class,
                () -> users.add("CUSTOMER@example.com", AuthTestRepositories.HASH, Role.ADMIN));
        assertEquals(saved, users.findById(saved.id()));
    }

    @Test
    void preservesExpiryRejectsDuplicateSessionsAndEnforcesForeignKeys() {
        User user = users.add("a@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        Session session = new Session("A".repeat(43), user.id(), Instant.parse("2030-01-01T12:00:00.123456Z"));
        sessions.save(session);
        assertEquals(session, sessions.findByTokenHash(session.tokenHash()));
        assertNull(sessions.findByTokenHash("B".repeat(43)));
        assertThrows(IllegalStateException.class, () -> sessions.save(session));
        IllegalStateException missingUser = assertThrows(IllegalStateException.class,
                () -> sessions.save(new Session("B".repeat(43), 999, session.expiresAt())));
        assertEquals("23503", ((SQLException) missingUser.getCause()).getSQLState());
        assertEquals(session, sessions.findByTokenHash(session.tokenHash()));
    }

    @Test
    void rejectsInvalidRolesAtDatabaseLevel() throws SQLException {
        User user = users.add("a@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            assertEquals("23514", assertThrows(SQLException.class,
                    () -> statement.executeUpdate("UPDATE users SET role = 'OWNER' WHERE id = " + user.id())).getSQLState());
        }
        assertEquals(Role.CUSTOMER, users.findById(user.id()).role());
    }

    @Test
    void refreshRotationRollsBackOnFailureAndReplayRevokesEveryAccessToken() {
        User user = users.add("a@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        var repository = new PostgresRefreshTokenRepository(database);
        Instant now = Instant.parse("2030-01-01T12:00:00Z");
        UUID family = UUID.randomUUID();
        var original = new RefreshSession("R".repeat(43), family, user.id(), now.plusSeconds(7200), false, false);
        var access = new Session("A".repeat(43), user.id(), now.plusSeconds(1800));
        repository.create(access, original);
        assertEquals(original, repository.findRefresh(original.tokenHash()));
        var next = new RefreshSession("S".repeat(43), family, user.id(), original.expiresAt(), false, false);
        var nextAccess = new Session("B".repeat(43), user.id(), access.expiresAt());
        // A conflicting refresh hash fails after the access INSERT; both writes must roll back.
        assertThrows(IllegalStateException.class,
                () -> repository.rotate(original.tokenHash(), nextAccess, original, now));
        assertNull(sessions.findByTokenHash(nextAccess.tokenHash()));
        assertFalse(repository.findRefresh(original.tokenHash()).used());
        assertTrue(repository.rotate(original.tokenHash(), nextAccess, next, now));
        assertNotNull(sessions.findByTokenHash(nextAccess.tokenHash()));
        assertFalse(repository.rotate(original.tokenHash(), nextAccess, next, now));
        assertNull(sessions.findByTokenHash(access.tokenHash()));
        assertNull(sessions.findByTokenHash(nextAccess.tokenHash()));
        assertTrue(repository.findRefresh(next.tokenHash()).revoked());
    }

    @Test
    void creatingAPairIsAtomicAndRejectsMissingUsers() throws SQLException {
        var repository = new PostgresRefreshTokenRepository(database);
        var expiry = Instant.parse("2030-01-01T12:00:00Z");
        var refresh = new RefreshSession("R".repeat(43), UUID.randomUUID(), 999, expiry, false, false);
        assertThrows(IllegalStateException.class,
                () -> repository.create(new Session("A".repeat(43), 999, expiry), refresh));
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM session_families")) {
            assertTrue(result.next());
            assertEquals(0, result.getInt(1));
        }
    }

    @Test
    void rotationWaitsForTheLoginLockAndDoesNotConsumeTheTokenOnTimeout() throws SQLException {
        User user = users.add("a@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        Instant now = Instant.parse("2030-01-01T12:00:00Z");
        UUID family = UUID.randomUUID();
        var original = new RefreshSession("R".repeat(43), family, user.id(), now.plusSeconds(7200), false, false);
        var access = new Session("A".repeat(43), user.id(), now.plusSeconds(1800));
        var next = new RefreshSession("S".repeat(43), family, user.id(), original.expiresAt(), false, false);
        var nextAccess = new Session("B".repeat(43), user.id(), access.expiresAt());
        var repository = new PostgresRefreshTokenRepository(database);
        repository.create(access, original);
        DatabaseConnection impatient = new DatabaseConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()) {
            @Override public Connection getConnection() throws SQLException {
                Connection connection = super.getConnection();
                try (Statement statement = connection.createStatement()) {
                    statement.execute("SET lock_timeout = '100ms'");
                }
                return connection;
            }
        };
        try (Connection connection = database.getConnection();
             PreparedStatement lock = connection.prepareStatement("SELECT id FROM session_families WHERE id = ? FOR UPDATE")) {
            connection.setAutoCommit(false);
            lock.setObject(1, family);
            try (ResultSet ignored = lock.executeQuery()) {
                assertThrows(IllegalStateException.class,
                        () -> new PostgresRefreshTokenRepository(impatient).rotate(original.tokenHash(), nextAccess, next, now));
            }
            connection.rollback();
        }
        assertFalse(repository.findRefresh(original.tokenHash()).used());
        assertTrue(repository.rotate(original.tokenHash(), nextAccess, next, now));
    }

    @Test
    void migrationPreservesExistingUsersAndAccessSessions() throws Exception {
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA auth_migration_test");
            try {
                statement.execute("SET search_path TO auth_migration_test");
                statement.execute("CREATE TABLE users(id BIGINT PRIMARY KEY)");
                statement.execute("CREATE TABLE sessions(token_hash TEXT PRIMARY KEY, user_id BIGINT REFERENCES users(id), expires_at TIMESTAMPTZ)");
                statement.execute("INSERT INTO users VALUES (1)");
                statement.execute("INSERT INTO sessions VALUES ('existing-token', 1, '2030-01-01T00:00:00Z')");
                try (var resource = getClass().getResourceAsStream("/db/refresh-tokens.sql")) {
                    assertNotNull(resource);
                    statement.execute(new String(resource.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                }
                try (ResultSet result = statement.executeQuery("SELECT user_id FROM sessions WHERE token_hash = 'existing-token'")) {
                    assertTrue(result.next());
                    assertEquals(1, result.getLong(1));
                }
                statement.execute("SELECT * FROM refresh_sessions");
            } finally {
                statement.execute("SET search_path TO public");
                statement.execute("DROP SCHEMA auth_migration_test CASCADE");
            }
        }
    }
}
