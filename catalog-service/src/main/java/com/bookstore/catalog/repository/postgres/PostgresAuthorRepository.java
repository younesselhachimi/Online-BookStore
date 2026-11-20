package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class PostgresAuthorRepository implements AuthorRepository {

    private final DatabaseConnection databaseConnection;

    public PostgresAuthorRepository(
            DatabaseConnection databaseConnection) {

        this.databaseConnection = databaseConnection;
    }

    @Override
    public Author findById(long id) {
        String sql = """
                SELECT id, name, birth_date, nationality
                FROM authors
                WHERE id = ?
                """;

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);
            //give the first ? in the SQL query the value stored in id, using Java’s long type.
            // 1 mean 	Position of the placeholder: the first ?

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return readAuthor(result);
                }

                return null;
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not find author by ID", e
            );
        }
    }

    @Override
    public List<Author> findByName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Author name must not be blank"
            );
        }

        String sql = """
                SELECT id, name, birth_date, nationality
                FROM authors
                WHERE LOWER(BTRIM(name)) = LOWER(BTRIM(?))
                
                ORDER BY id
                """;
                /*
                WHERE LOWER(BTRIM(name)) = LOWER(BTRIM(?))
                means: find authors whose name matches the supplied name, ignoring uppercase/lowercase and spaces at both ends.
                */

        List<Author> authors = new ArrayList<>();

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, name.strip());

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    authors.add(readAuthor(result));
                }
            }

            return authors;

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not find authors by name", e
            );
        }
    }

    @Override
    public List<Author> findAll() {
        String sql = """
                SELECT id, name, birth_date, nationality
                FROM authors
                ORDER BY id
                """;

        List<Author> authors = new ArrayList<>();

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                authors.add(readAuthor(result));
            }

            return authors;

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Could not list authors", e
            );
        }
    }

    @Override
    public Author add(String name,
                  LocalDate birthDate,
                  String nationality) {

        // A name is required: reject null, empty, or whitespace-only names.
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Author name must not be blank"
            );
        }

        // Remove whitespace at both ends; keep spaces inside the name.
        String validName = name.strip();

        // Nationality is optional:
        // null or blank becomes null; otherwise, remove surrounding whitespace.
        String validNationality =
                nationality == null || nationality.isBlank()
                        ? null
                        : nationality.strip();

        // Open a connection. Java automatically closes it when this block ends.
        try (Connection connection = databaseConnection.getConnection()) {

            // Each query sees changes committed before that query begins.
            // If request B waits for A's lock, B's later check can see
            // the author that A committed.
            connection.setTransactionIsolation(
                    Connection.TRANSACTION_READ_COMMITTED
            );

            // Group the lock, check, and insertion into one transaction.
            // Do not commit automatically after each SQL statement.
            // This keeps the lock held until commit() or rollback().
            connection.setAutoCommit(false);

            try {
                // Executes: LOCK TABLE authors IN SHARE ROW EXCLUSIVE MODE.
                //
                // Acquire the lock BEFORE checking whether the name exists.
                // If request A already holds this lock, request B waits here.
                // Ordinary SELECT queries can still read the table.
                lockAuthors(connection);

                // We now hold the lock, so another request following this
                // process cannot check and insert alongside us.
                if (nameExists(connection, validName)) {

                    // A shared name requires additional identifying details.
                    if (birthDate == null) {
                        throw new IllegalArgumentException(
                                "An author with this name already exists. "
                                        + "Enter the birth date."
                        );
                    }

                    if (validNationality == null) {
                        throw new IllegalArgumentException(
                                "An author with this name already exists. "
                                        + "Enter the nationality."
                        );
                    }
                }

                // Insert using the SAME connection and transaction.
                // The helper and database unique constraint must also
                // reject an exact duplicate: same name, date, and nationality.
                // The insertion is not permanent yet.
                Author author = insertAuthor(
                        connection,
                        validName,
                        birthDate,
                        validNationality
                );

                // Make the insertion permanent and release the table lock.
                // A waiting request can now obtain the lock and check again;
                // its check will see the author we just committed.
                connection.commit();

                // Return the saved author, including its generated ID.
                return author;

            } catch (SQLException | RuntimeException e) {
                // A query, validation, insertion, or commit failed.
                try {
                    // Undo this transaction's changes and release its locks.
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    // Preserve the original error while attaching the
                    // additional error that occurred during rollback.
                    e.addSuppressed(rollbackException);
                }

                // Rethrow the original error.
                throw e;
            }

        } catch (SQLException e) {
            // Wrap database errors in an unchecked exception.
            // IllegalArgumentException is not caught here and passes
            // directly to the caller.
            throw new IllegalStateException(
                    "Could not add author", e
            );
        }
    }

    private void lockAuthors(Connection connection) throws SQLException {
        String sql = """
                LOCK TABLE authors IN SHARE ROW EXCLUSIVE MODE
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.execute();
        }
    }

    private boolean nameExists(Connection connection,
                               String name) throws SQLException {

        String sql = """
                SELECT 1
                FROM authors
                WHERE LOWER(BTRIM(name)) = LOWER(BTRIM(?))
                LIMIT 1
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private Author insertAuthor(Connection connection,
                                String name,
                                LocalDate birthDate,
                                String nationality) throws SQLException {

        String sql = """
                INSERT INTO authors (name, birth_date, nationality)
                VALUES (?, ?, ?)
                ON CONFLICT DO NOTHING
                RETURNING id, name, birth_date, nationality
                """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);

            if (birthDate == null) {
                statement.setNull(2, Types.DATE);
            } else {
                statement.setObject(2, birthDate);
            }

            if (nationality == null) {
                statement.setNull(3, Types.VARCHAR);
            } else {
                statement.setString(3, nationality);
            }

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return readAuthor(result);
                }

                throw new IllegalArgumentException(
                        "An author with this name, birth date, "
                                + "and nationality already exists."
                );
            }
        }
    }

    private Author readAuthor(ResultSet result) throws SQLException {
        return new Author.Builder()
                .id(result.getLong("id"))
                .name(result.getString("name"))
                .birthDate(
                        result.getObject("birth_date", LocalDate.class)
                )
                .nationality(result.getString("nationality"))
                .build();
    }
}