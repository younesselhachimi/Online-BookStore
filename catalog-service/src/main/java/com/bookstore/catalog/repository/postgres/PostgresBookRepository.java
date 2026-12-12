package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.BookRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

public class PostgresBookRepository implements BookRepository {

    private static final String SELECT_BOOKS = """
            SELECT b.id AS book_id, b.title, b.price_in_centimes, b.cover_reference,
                   a.id AS author_id, a.name AS author_name, a.birth_date, a.nationality,
                   c.id AS category_id, c.name AS category_name
            FROM books b
            JOIN authors a ON a.id = b.author_id
            JOIN categories c ON c.id = b.category_id
            """;

    private final DatabaseConnection databaseConnection;

    public PostgresBookRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = databaseConnection;
    }

    @Override
    public Book findById(long id) {
        String sql = SELECT_BOOKS + "WHERE b.id = ?";

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setLong(1, id);

            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? readBook(result) : null;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not find book by ID", exception);
        }
    }

    @Override
    public List<Book> search(String title, Long authorId, Long categoryId) {
        String sql = SELECT_BOOKS + """
                WHERE LOWER(b.title) LIKE LOWER(?) ESCAPE '!'
                  AND b.author_id = COALESCE(?, b.author_id)
                  AND b.category_id = COALESCE(?, b.category_id)
                ORDER BY b.id
                """;

        List<Book> books = new ArrayList<>();

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, titlePattern(title));
            statement.setObject(2, authorId, Types.BIGINT);
            statement.setObject(3, categoryId, Types.BIGINT);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    books.add(readBook(result));
                }
            }
            return books;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not search books", exception);
        }
    }

    @Override
    public Book add(String title, Author author, Category category,
                    long priceInCentimes, String coverReference) {
        Book.Builder builder = new Book.Builder()
                .title(title)
                .author(author)
                .category(category)
                .priceInCentimes(priceInCentimes)
                .coverReference(coverReference);
        builder.validate();

        String sql = """
                INSERT INTO books (title, author_id, category_id,
                                   price_in_centimes, cover_reference)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id
                """;

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            bindBookFields(statement, title, author, category,
                    priceInCentimes, coverReference);

            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalStateException("Book insertion returned no ID");
                }
                return builder.id(result.getLong("id")).build();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not add book", exception);
        }
    }

    @Override
    public void update(Book book) {
        String sql = """
                UPDATE books
                SET title = ?, author_id = ?, category_id = ?,
                    price_in_centimes = ?, cover_reference = ?
                WHERE id = ?
                """;

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            bindBookFields(statement, book.getTitle(), book.getAuthor(),
                    book.getCategory(), book.getPriceInCentimes(),
                    book.getCoverReference());
            statement.setLong(6, book.getId());

            if (statement.executeUpdate() == 0) {
                throw new NoSuchElementException("Book not found: " + book.getId());
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not update book", exception);
        }
    }

    private static void bindBookFields(PreparedStatement statement,
                                       String title, Author author, Category category,
                                       long priceInCentimes, String coverReference)
            throws SQLException {
        statement.setString(1, title);
        statement.setLong(2, author.getId());
        statement.setLong(3, category.getId());
        statement.setLong(4, priceInCentimes);
        statement.setString(5, coverReference);
    }

    private static Book readBook(ResultSet result) throws SQLException {
        Author author = new Author.Builder()
                .id(result.getLong("author_id"))
                .name(result.getString("author_name"))
                .birthDate(result.getObject("birth_date", LocalDate.class))
                .nationality(result.getString("nationality"))
                .build();

        Category category = new Category(
                result.getLong("category_id"),
                result.getString("category_name"));

        return new Book.Builder()
                .id(result.getLong("book_id"))
                .title(result.getString("title"))
                .author(author)
                .category(category)
                .priceInCentimes(result.getLong("price_in_centimes"))
                .coverReference(result.getString("cover_reference"))
                .build();
    }

    private static String titlePattern(String title) {
        if (title == null || title.isBlank()) {
            return "%";
        }

        // Escape LIKE wildcards so the input is treated as a literal substring.
        String escaped = title.replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }
}
