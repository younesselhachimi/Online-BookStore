package com.bookstore.auth.repository;

import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.auth.exception.EmailAlreadyUsedException;
import com.bookstore.auth.model.*;
import org.postgresql.util.PSQLException;

import java.sql.*;

public final class PostgresUserRepository implements UserRepository {
    private final DatabaseConnection database;

    public PostgresUserRepository(DatabaseConnection database) {
        this.database = database;
    }

    @Override
    public User findByEmail(String email) {
        return find("SELECT * FROM users WHERE email = ?", User.normalizeEmail(email));
    }

    @Override
    public User findById(long id) {
        return find("SELECT * FROM users WHERE id = ?", id);
    }

    private User find(String sql, Object value) {
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, value);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? readUser(result) : null;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not read Auth user", exception);
        }
    }

    @Override
    public User add(String email, PasswordHash hash, Role role) {
        String normalized = User.normalizeEmail(email);
        String sql = """
                INSERT INTO users(email, hash_algorithm, hash_iterations, hash_key_length,
                                  password_salt, password_hash, role)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """;
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, normalized);
            statement.setString(2, hash.algorithm());
            statement.setInt(3, hash.iterations());
            statement.setInt(4, hash.keyLength());
            statement.setString(5, hash.salt());
            statement.setString(6, hash.hash());
            statement.setString(7, role.name());
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new IllegalStateException("User insertion returned no ID");
                return new User(result.getLong("id"), normalized, hash, role);
            }
        } catch (SQLException exception) {
            if ("23505".equals(exception.getSQLState()) && exception instanceof PSQLException pg
                    && pg.getServerErrorMessage() != null
                    && "users_email_unique".equals(pg.getServerErrorMessage().getConstraint())) {
                throw new EmailAlreadyUsedException();
            }
            throw new IllegalStateException("Could not save Auth user", exception);
        }
    }

    private static User readUser(ResultSet result) throws SQLException {
        try {
            PasswordHash hash = new PasswordHash(result.getString("hash_algorithm"),
                    result.getInt("hash_iterations"), result.getInt("hash_key_length"),
                    result.getString("password_salt"), result.getString("password_hash"));
            return new User(result.getLong("id"), result.getString("email"), hash,
                    Role.valueOf(result.getString("role")));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Invalid stored Auth user", exception);
        }
    }
}
