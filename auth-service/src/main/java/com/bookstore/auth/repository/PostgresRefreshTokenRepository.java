package com.bookstore.auth.repository;

import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.auth.model.RefreshSession;
import com.bookstore.auth.model.Session;
import java.sql.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

public final class PostgresRefreshTokenRepository implements RefreshTokenRepository {
    private final DatabaseConnection database;

    public PostgresRefreshTokenRepository(DatabaseConnection database) { this.database = database; }

    @Override
    public void create(Session access, RefreshSession refresh) {
        requirePair(access, refresh);
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO session_families(id, user_id, expires_at) VALUES (?, ?, ?)")) {
                    statement.setObject(1, refresh.familyId());
                    statement.setLong(2, refresh.userId());
                    statement.setObject(3, refresh.expiresAt().atOffset(ZoneOffset.UTC));
                    statement.executeUpdate();
                }
                insertPair(connection, access, refresh);
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) { throw failure(exception); }
    }

    @Override
    public RefreshSession findRefresh(String hash) {
        try (Connection connection = database.getConnection()) {
            return read(connection, hash);
        } catch (SQLException exception) { throw failure(exception); }
    }

    @Override
    public boolean rotate(String oldHash, Session access, RefreshSession refresh, Instant now) {
        requirePair(access, refresh);
        try (Connection connection = database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                // All refreshes and revocations for this login serialize on this row.
                try (PreparedStatement lock = connection.prepareStatement(
                        "SELECT id FROM session_families WHERE id = "
                                + "(SELECT family_id FROM refresh_sessions WHERE token_hash = ?) FOR UPDATE")) {
                    lock.setString(1, oldHash);
                    try (ResultSet result = lock.executeQuery()) {
                        if (!result.next()) { connection.commit(); return false; }
                    }
                }
                // Read again after acquiring the lock: another request may have consumed the token.
                RefreshSession old = read(connection, oldHash);
                if (old.used()) {
                    revoke(connection, oldHash);
                    connection.commit(); // Keep the revocation even though authentication fails.
                    return false;
                }
                if (old.revoked() || !old.expiresAt().isAfter(now)) {
                    connection.commit();
                    return false;
                }
                if (!old.familyId().equals(refresh.familyId()) || old.userId() != refresh.userId()
                        || !old.expiresAt().equals(refresh.expiresAt())) {
                    throw new IllegalArgumentException("Refresh must preserve the login and its deadline");
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE refresh_sessions SET used = TRUE WHERE token_hash = ?")) {
                    statement.setString(1, oldHash);
                    statement.executeUpdate();
                }
                insertPair(connection, access, refresh);
                connection.commit();
                return true;
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) { throw failure(exception); }
    }

    @Override
    public void revoke(String hash) {
        try (Connection connection = database.getConnection()) {
            revoke(connection, hash);
        } catch (SQLException exception) { throw failure(exception); }
    }

    private static void revoke(Connection connection, String hash) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE session_families SET revoked = TRUE WHERE id = "
                        + "(SELECT family_id FROM refresh_sessions WHERE token_hash = ?)")) {
            statement.setString(1, hash);
            statement.executeUpdate();
        }
    }

    private static RefreshSession read(Connection connection, String hash) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT r.family_id, r.used, f.user_id, f.expires_at, f.revoked FROM refresh_sessions r "
                        + "JOIN session_families f ON f.id = r.family_id WHERE r.token_hash = ?")) {
            statement.setString(1, hash);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? new RefreshSession(hash, result.getObject("family_id", UUID.class),
                        result.getLong("user_id"), result.getObject("expires_at", OffsetDateTime.class).toInstant(),
                        result.getBoolean("used"), result.getBoolean("revoked")) : null;
            }
        }
    }

    private static void insertPair(Connection connection, Session access, RefreshSession refresh) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO sessions(token_hash, user_id, expires_at) VALUES (?, ?, ?)")) {
            statement.setString(1, access.tokenHash());
            statement.setLong(2, access.userId());
            statement.setObject(3, access.expiresAt().atOffset(ZoneOffset.UTC));
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO refresh_sessions(token_hash, family_id, access_token_hash) VALUES (?, ?, ?)")) {
            statement.setString(1, refresh.tokenHash());
            statement.setObject(2, refresh.familyId());
            statement.setString(3, access.tokenHash());
            statement.executeUpdate();
        }
    }

    private static void requirePair(Session access, RefreshSession refresh) {
        if (access.userId() != refresh.userId() || access.expiresAt().isAfter(refresh.expiresAt())
                || refresh.used() || refresh.revoked()) throw new IllegalArgumentException("Invalid token pair");
    }

    private static void rollback(Connection connection, Exception exception) {
        try { connection.rollback(); } catch (SQLException rollback) { exception.addSuppressed(rollback); }
    }

    private static IllegalStateException failure(SQLException exception) {
        return new IllegalStateException("Could not store or read refresh session", exception);
    }
}
