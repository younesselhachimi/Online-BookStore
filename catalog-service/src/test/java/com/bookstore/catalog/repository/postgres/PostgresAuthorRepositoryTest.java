package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PostgresAuthorRepositoryTest {

    private static final LocalDate BIRTH_DATE =
            LocalDate.of(1980, 5, 10);

    private DatabaseConnection databaseConnection;
    private PostgresAuthorRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        // Read the password from the terminal environment.
        String password = System.getenv("TEST_DB_PASSWORD");

        if (password == null) {
            throw new IllegalStateException(
                    "Set TEST_DB_PASSWORD before running the tests");
        }

        databaseConnection = new DatabaseConnection(
                "jdbc:postgresql://localhost:5432/catalog_test",
                "postgres",
                password);

        repository = new PostgresAuthorRepository(
                databaseConnection);

        try (Connection connection =
                     databaseConnection.getConnection()) {

            // Check the database before deleting test data.
            try (PreparedStatement statement =
                         connection.prepareStatement(
                                 "SELECT current_database()");
                 ResultSet result = statement.executeQuery()) {

                result.next();
                assertEquals("catalog_test", result.getString(1));
            }

            // Give each test an empty database.
            try (PreparedStatement statement =
                         connection.prepareStatement("""
                                 TRUNCATE TABLE books, categories, authors
                                 RESTART IDENTITY
                                 """)) {

                statement.execute();
            }
        }
    }

    @Test
    void createsAuthorWhenNameDoesNotExist() {
        // A new name should create an author with a generated ID.
        AuthorRepository.AddResult result =
                repository.addIfNameAbsent(
                        "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        Author created = result.createdAuthor();

        assertAll(
                () -> assertNotNull(created),
                () -> assertNull(result.reusedAuthor()),
                () -> assertTrue(result.matches().isEmpty()));

        assertAll(
                () -> assertTrue(created.getId() > 0),
                () -> assertEquals(
                        "Ahmed Hassan", created.getName()),
                () -> assertEquals(
                        BIRTH_DATE, created.getBirthDate()),
                () -> assertEquals(
                        "Moroccan", created.getNationality()));

        // Read it again to check that the transaction was committed.
        Author saved = repository.findById(created.getId());

        assertNotNull(saved);

        assertAll(
                () -> assertEquals(created.getId(), saved.getId()),
                () -> assertEquals(
                        created.getName(), saved.getName()),
                () -> assertEquals(
                        created.getBirthDate(), saved.getBirthDate()),
                () -> assertEquals(
                        created.getNationality(), saved.getNationality()));

        assertEquals(1, repository.findAll().size());
    }

    @Test
    void savesAuthorWithoutOptionalDetails() {
        // Missing optional details should be stored as SQL NULL.
        Author created = repository.addIfNameAbsent(
                "Ahmed Hassan", null, null).createdAuthor();

        Author saved = repository.findById(created.getId());

        assertNotNull(saved);
        assertNull(saved.getBirthDate());
        assertNull(saved.getNationality());
    }

    @Test
    void findsNameIgnoringCaseAndWhitespace() throws SQLException {
        Author created = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        // Simulate an older record containing repeated spaces.
        try (Connection connection =
                     databaseConnection.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(
                             "UPDATE authors SET name = ? WHERE id = ?")) {

            statement.setString(1, "  Ahmed    Hassan  ");
            statement.setLong(2, created.getId());
            statement.executeUpdate();
        }

        // The service supplies an already normalized search name.
        List<Author> matches =
                repository.findByName("ahmed hassan");

        assertEquals(1, matches.size());
        assertEquals(created.getId(), matches.get(0).getId());
    }

    @Test
    void reusesMatchingAuthorWithoutBooks() {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        // Nationality comparison should ignore capitalization.
        AuthorRepository.AddResult result =
                repository.addIfNameAbsent(
                        "Ahmed Hassan", BIRTH_DATE, "moroccan");

        assertNull(result.createdAuthor());
        assertNotNull(result.reusedAuthor());
        assertTrue(result.matches().isEmpty());

        // Reuse keeps the original ID and does not insert another row.
        assertEquals(first.getId(), result.reusedAuthor().getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void reusesAuthorWhenOptionalDetailsAreMissing() {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", null, null).createdAuthor();

        // Two missing dates and nationalities count as matching.
        AuthorRepository.AddResult result =
                repository.addIfNameAbsent(
                        "Ahmed Hassan", null, null);

        assertNull(result.createdAuthor());
        assertNotNull(result.reusedAuthor());
        assertTrue(result.matches().isEmpty());

        assertEquals(first.getId(), result.reusedAuthor().getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void returnsMatchesWhenBirthDateDiffers() {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        // Different details prevent automatic reuse, even without books.
        AuthorRepository.AddResult result =
                repository.addIfNameAbsent(
                        "Ahmed Hassan",
                        BIRTH_DATE.plusYears(1),
                        "Moroccan");

        assertNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertEquals(1, result.matches().size());

        assertEquals(first.getId(), result.matches().get(0).getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void returnsMatchesWhenNationalityDiffers() {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        // A different nationality also prevents automatic reuse.
        AuthorRepository.AddResult result =
                repository.addIfNameAbsent(
                        "Ahmed Hassan", BIRTH_DATE, "Egyptian");

        assertNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertEquals(1, result.matches().size());

        assertEquals(first.getId(), result.matches().get(0).getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void returnsMatchesWhenExistingDetailsAreUnknown() {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", null, null).createdAuthor();

        // Known input details do not match missing stored details.
        AuthorRepository.AddResult result =
                repository.addIfNameAbsent(
                        "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        assertNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertEquals(1, result.matches().size());
        assertEquals(first.getId(), result.matches().get(0).getId());

        // The existing record must remain unchanged.
        Author saved = repository.findById(first.getId());

        assertNull(saved.getBirthDate());
        assertNull(saved.getNationality());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void returnsMatchesWhenAuthorHasOneBook() throws SQLException {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        addBook(first.getId());

        // One book is enough to prevent automatic reuse.
        AuthorRepository.AddResult result =
                repository.addIfNameAbsent(
                        "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        assertNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertEquals(1, result.matches().size());

        assertEquals(first.getId(), result.matches().get(0).getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void confirmedCreationCreatesDifferentPerson()
            throws SQLException {

        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        addBook(first.getId());

        // Confirmation allows another author with identical details.
        AuthorRepository.AddResult result = repository.add(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        assertNotNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertTrue(result.matches().isEmpty());

        assertNotEquals(
                first.getId(), result.createdAuthor().getId());

        assertEquals(2, repository.findAll().size());
    }

    @Test
    void confirmedCreationAllowsDifferentDetailsWithoutBooks() {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        // Different details prevent reuse, so confirmation creates a row.
        AuthorRepository.AddResult result = repository.add(
                "Ahmed Hassan", BIRTH_DATE, "Egyptian");

        assertNotNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertTrue(result.matches().isEmpty());

        assertNotEquals(
                first.getId(), result.createdAuthor().getId());

        assertEquals(2, repository.findAll().size());
    }

    @Test
    void confirmedCreationStillAppliesReuseRule() {
        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        // Matching details and no books still cause reuse after confirmation.
        AuthorRepository.AddResult result = repository.add(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        assertNull(result.createdAuthor());
        assertNotNull(result.reusedAuthor());
        assertTrue(result.matches().isEmpty());

        assertEquals(first.getId(), result.reusedAuthor().getId());
        assertEquals(1, repository.findAll().size());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void returnsBothAuthorsWhenNeitherHasBooks(boolean confirmed)
            throws SQLException {

        try (Connection connection = databaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO authors (id, name) OVERRIDING SYSTEM VALUE
                     VALUES (27, 'Ahmed Hassan'), (12, 'Ahmed Hassan')
                     """)) {
            statement.executeUpdate();
        }

        AuthorRepository.AddResult result = confirmed
                ? repository.add("Ahmed Hassan", null, null)
                : repository.addIfNameAbsent("Ahmed Hassan", null, null);

        assertNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertEquals(List.of(12L, 27L),
                result.matches().stream().map(Author::getId).toList());
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void returnsAllMatchingAuthorsOrderedById()
            throws SQLException {

        Author first = repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        addBook(first.getId());

        Author second = repository.add(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan")
                .createdAuthor();

        // Searching returns both records, ordered by ID.
        List<Author> matches =
                repository.findByName("Ahmed Hassan");

        assertEquals(2, matches.size());
        assertEquals(first.getId(), matches.get(0).getId());
        assertEquals(second.getId(), matches.get(1).getId());
    }

    @Test
    void returnsNullForUnknownId() {
        // Missing records are represented by null at repository level.
        assertNull(repository.findById(999L));
    }

    @Test
    void returnsEmptyListsWhenDatabaseIsEmpty() {
        // An empty database should produce empty lists.
        assertTrue(repository.findAll().isEmpty());
        assertTrue(repository.findByName("Unknown").isEmpty());
    }

    private void addBook(long authorId) throws SQLException {
        // Create the category required by the book's foreign key.
        try (Connection connection =
                     databaseConnection.getConnection()) {

            long categoryId;

            try (PreparedStatement statement =
                         connection.prepareStatement("""
                                 INSERT INTO categories (name)
                                 VALUES (?)
                                 RETURNING id
                                 """)) {

                statement.setString(1, "Science");

                try (ResultSet result = statement.executeQuery()) {
                    result.next();
                    categoryId = result.getLong("id");
                }
            }

            // Associate one book with the author being tested.
            try (PreparedStatement statement =
                         connection.prepareStatement("""
                                 INSERT INTO books (
                                     title,
                                     author_id,
                                     category_id,
                                     price_in_centimes
                                 )
                                 VALUES (?, ?, ?, ?)
                                 """)) {

                statement.setString(1, "Test Book");
                statement.setLong(2, authorId);
                statement.setLong(3, categoryId);
                statement.setLong(4, 12000L);

                statement.executeUpdate();
            }
        }
    }
}
