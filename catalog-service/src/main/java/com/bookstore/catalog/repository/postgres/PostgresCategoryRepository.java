package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.CategoryRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class PostgresCategoryRepository implements CategoryRepository {

    private final DatabaseConnection databaseConnection;

    public PostgresCategoryRepository(
            DatabaseConnection databaseConnection) {

        this.databaseConnection = databaseConnection;
    }

    @Override
    public Category findById(long id) {
        String sql = """
                SELECT id, name
                FROM categories
                WHERE id = ? 
                """;

        try (Connection connection = databaseConnection.getConnection();
        // calls DriverManager.getConnection(url, username, password)
        // Prepare the SQL command
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id); // here where we will apply WHERE id = ?

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return new Category(
                            result.getLong("id"),
                            result.getString("name")
                    );
                }

                return null;
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not find category by ID",
                    e
            );
        }
    }

    @Override
    public Category findByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }

        String sql = """
                SELECT id, name
                FROM categories
                WHERE LOWER(BTRIM(name)) = LOWER(BTRIM(?))
                """;

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, name.trim());

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return new Category(
                            result.getLong("id"),
                            result.getString("name")
                    );
                }

                return null;
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not find category by name",
                    e
            );
        }
    }

    @Override
    public List<Category> findAll() {
        String sql = """
                SELECT id, name
                FROM categories
                ORDER BY id
                """;

        List<Category> categories = new ArrayList<>();

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                Category category = new Category(
                        result.getLong("id"),
                        result.getString("name")
                );

                categories.add(category);
            }

            return categories;

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not list categories",
                    e
            );
        }
    }

    @Override
    public Category add(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Category name must not be blank"
            );
        }

        String normalizedName = name.trim();

        String sql = """
                INSERT INTO categories (name)
                VALUES (?)
                ON CONFLICT DO NOTHING
                RETURNING id, name
                """;

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, normalizedName);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return new Category(
                            result.getLong("id"),
                            result.getString("name")
                    );
                }

                throw new IllegalArgumentException(
                        "Category name already exists"
                );
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not add category",
                    e
            );
        }
    }
}