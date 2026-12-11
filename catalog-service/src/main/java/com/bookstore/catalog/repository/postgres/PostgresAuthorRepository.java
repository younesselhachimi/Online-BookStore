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
import java.util.Objects;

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
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? readAuthor(result) : null;
            }

        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not find author by ID", exception);
        }
    }

    @Override
    public List<Author> findByName(String name) {
        try (Connection connection = databaseConnection.getConnection()) {
            return findMatches(connection, name);

        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not find authors by name", exception);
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
             PreparedStatement statement =
                     connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                authors.add(readAuthor(result));
            }

            return authors;

        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not list authors", exception);
        }
    }

    @Override
    public AddResult addIfNameAbsent(
            String name,
            LocalDate birthDate,
            String nationality) {

        // First attempt: matching authors may require a user decision.
        return resolveAuthor(name, birthDate, nationality, false);
    }

    @Override
    public AddResult add(
            String name,
            LocalDate birthDate,
            String nationality) {

        // After confirmation: allow creation unless the reuse rule applies.
        return resolveAuthor(name, birthDate, nationality, true);
    }

    private AddResult resolveAuthor(
            String name,
            LocalDate birthDate,
            String nationality,
            boolean differentPersonConfirmed) {

        try (Connection connection = databaseConnection.getConnection()) {
            connection.setTransactionIsolation(
                    Connection.TRANSACTION_READ_COMMITTED);

            // Perform the checks and insertion in one transaction.
            connection.setAutoCommit(false);

            try {
                lockTables(connection);

                List<Author> matches = findMatches(connection, name);

                List<Author> reusable = findReusableAuthors(
                        connection, matches, birthDate, nationality);

                AddResult result;

                if (reusable.size() == 1) {
                    result = new AddResult(
                            null, reusable.get(0), List.of());

                } else if (reusable.size() > 1) {
                    result = new AddResult(
                            null, null, List.copyOf(reusable));

                } else if (!matches.isEmpty()
                        && !differentPersonConfirmed) {

                    result = new AddResult(
                            null, null, List.copyOf(matches));

                } else {
                    Author created = insertAuthor(
                            connection, name, birthDate, nationality);

                    result = new AddResult(
                            created, null, List.of());
                }

                connection.commit();
                return result;

            } catch (SQLException | RuntimeException exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }

                throw exception;
            }

        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not resolve author", exception);
        }
    }

    private void lockTables(Connection connection) throws SQLException {
        // Prevent concurrent writes from changing the decision before commit.
        try (PreparedStatement statement = connection.prepareStatement(
                "LOCK TABLE authors IN SHARE ROW EXCLUSIVE MODE")) {

            statement.execute();
        }

        try (PreparedStatement statement = connection.prepareStatement(
                "LOCK TABLE books IN SHARE MODE")) {

            statement.execute();
        }
    }

    private List<Author> findMatches(
            Connection connection,
            String name) throws SQLException {

        // Compare names ignoring case and whitespace differences.
        String sql = """
                SELECT id, name, birth_date, nationality
                FROM authors
                WHERE LOWER(
                    BTRIM(
                        REGEXP_REPLACE(name, '[[:space:]]+', ' ', 'g')
                    )
                ) = LOWER(?)
                ORDER BY id
                """;

        List<Author> matches = new ArrayList<>();

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, name);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    matches.add(readAuthor(result));
                }
            }
        }

        return matches;
    }

    private List<Author> findReusableAuthors(
            Connection connection,
            List<Author> matches,
            LocalDate birthDate,
            String nationality) throws SQLException {

        List<Author> reusable = new ArrayList<>();

        for (Author existing : matches) {
            boolean sameDetails =
                    Objects.equals(existing.getBirthDate(), birthDate)
                    && sameNationality(
                            existing.getNationality(), nationality);

            if (sameDetails && !hasBooks(connection, existing.getId())) {
                reusable.add(existing);
            }
        }

        return reusable;
    }

    private boolean sameNationality(String first, String second) {
        String normalizedFirst = optionalText(first);
        String normalizedSecond = optionalText(second);

        if (normalizedFirst == null || normalizedSecond == null) {
            return normalizedFirst == normalizedSecond;
        }

        return normalizedFirst.equalsIgnoreCase(normalizedSecond);
    }

    private static String optionalText(String value) {
        return value == null || value.isBlank()
                ? null
                : value.strip();
    }

    private boolean hasBooks(
            Connection connection,
            long authorId) throws SQLException {

        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM books
                    WHERE author_id = ?
                )
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setLong(1, authorId);

            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        }
    }

    private Author insertAuthor(
            Connection connection,
            String name,
            LocalDate birthDate,
            String nationality) throws SQLException {

        // RETURNING provides the saved author, including its generated ID.
        String sql = """
                INSERT INTO authors (name, birth_date, nationality)
                VALUES (?, ?, ?)
                RETURNING id, name, birth_date, nationality
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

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
                if (!result.next()) {
                    throw new IllegalStateException(
                            "Author insertion returned no record");
                }

                return readAuthor(result);
            }
        }
    }

    private Author readAuthor(ResultSet result) throws SQLException {
        return new Author.Builder()
                .id(result.getLong("id"))
                .name(result.getString("name"))
                .birthDate(
                        result.getObject("birth_date", LocalDate.class))
                .nationality(result.getString("nationality"))
                .build();
    }
}
