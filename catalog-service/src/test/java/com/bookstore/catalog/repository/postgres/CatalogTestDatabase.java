package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CatalogTestDatabase {

    private static final String DATABASE_NAME = "catalog_test";

    private CatalogTestDatabase() {
    }

    static DatabaseConnection reset() throws SQLException {
        String password = System.getenv("TEST_DB_PASSWORD");
        assertNotNull(password, "Set TEST_DB_PASSWORD before running repository tests");
        DatabaseConnection database = new DatabaseConnection(
                "jdbc:postgresql://localhost:5432/" + DATABASE_NAME, "postgres", password);

        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement()) {
            try (ResultSet result = statement.executeQuery("SELECT current_database()")) {
                assertTrue(result.next());
                assertEquals(DATABASE_NAME, result.getString(1));
            }
            statement.executeUpdate("TRUNCATE TABLE books, categories, authors RESTART IDENTITY");
        }

        return database;
    }
}
