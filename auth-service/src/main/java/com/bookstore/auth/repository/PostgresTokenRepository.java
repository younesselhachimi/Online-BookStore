package com.bookstore.auth.repository;

import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.auth.model.Session;

import java.sql.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public final class PostgresTokenRepository implements TokenRepository {
    private final DatabaseConnection database;

    public PostgresTokenRepository(DatabaseConnection database) {
        this.database = database;
    }

    @Override
    public void save(Session session) {
        String sql = "INSERT INTO sessions(token_hash, user_id, expires_at) VALUES (?, ?, ?)";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, session.tokenHash());
            statement.setLong(2, session.userId());
            statement.setObject(3, session.expiresAt().atOffset(ZoneOffset.UTC));
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save Auth session", exception);
        }
    }

    @Override
    public Session findByTokenHash(String hash) {
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT user_id, expires_at FROM sessions s WHERE token_hash = ? AND NOT EXISTS "
                             + "(SELECT 1 FROM refresh_sessions r JOIN session_families f ON f.id = r.family_id "
                             + "WHERE r.access_token_hash = s.token_hash AND f.revoked)")) {
            statement.setString(1, hash);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? new Session(hash, result.getLong("user_id"),
                        result.getObject("expires_at", OffsetDateTime.class).toInstant()) : null;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not read Auth session", exception);
        }
    }
}
