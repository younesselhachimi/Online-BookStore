package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.AuthorRepository.AddResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PostgresAuthorRepositoryIT extends CatalogTestDatabase {

    private static final String NAME = "Ahmed Hassan";
    private static final String NATIONALITY = "Moroccan";
    private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 5, 10);

    private DatabaseConnection database;
    private PostgresAuthorRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        database = CatalogTestDatabase.reset();
        repository = new PostgresAuthorRepository(database);
    }

    @ParameterizedTest
    @CsvSource(value = {"1980-05-10, Moroccan", "NULL, NULL"}, nullValues = "NULL")
    void createsAndReadsBackAnAuthor(LocalDate birthDate, String nationality) {
        Author created = assertCreated(repository.addIfNameAbsent(NAME, birthDate, nationality));
        Author saved = repository.findById(created.getId());

        assertTrue(created.getId() > 0);
        assertDetails(created, birthDate, nationality);
        assertNotNull(saved);
        assertEquals(created.getId(), saved.getId());
        assertDetails(saved, birthDate, nationality);
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void findsAnOlderNameIgnoringCaseAndExtraSpaces() throws SQLException {
        Author author = createAuthor();
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement("UPDATE authors SET name = ? WHERE id = ?")) {
            statement.setString(1, "  Ahmed    Hassan  ");
            statement.setLong(2, author.getId());
            statement.executeUpdate();
        }

        assertEquals(List.of(author.getId()), ids(repository.findByName("ahmed hassan")));
    }

    @ParameterizedTest
    @CsvSource(value = {"1980-05-10, Moroccan, moroccan", "NULL, NULL, NULL"}, nullValues = "NULL")
    void reusesABooklessAuthorWithMatchingDetails(
            LocalDate birthDate, String storedNationality, String submittedNationality) {
        Author existing = repository.addIfNameAbsent(NAME, birthDate, storedNationality).createdAuthor();

        AddResult result = repository.addIfNameAbsent(NAME, birthDate, submittedNationality);

        assertReused(existing, result);
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void reusesAnAuthorOnceAnotherConnectionCommits() throws SQLException {
        List<Author> beforeCommit;
        try (Connection writer = database.getConnection();
             PreparedStatement insert = writer.prepareStatement("INSERT INTO authors (name) VALUES (?)")) {
            writer.setAutoCommit(false);
            insert.setString(1, NAME);
            insert.executeUpdate();

            beforeCommit = repository.findByName(NAME);
            writer.commit();
        }

        List<Author> afterCommit = repository.findByName(NAME);

        assertTrue(beforeCommit.isEmpty());
        assertEquals(1, afterCommit.size());
        assertReused(afterCommit.get(0), repository.addIfNameAbsent(NAME, null, null));
        assertEquals(1, repository.findAll().size());
    }

    @ParameterizedTest
    @CsvSource({"1981-05-10, Moroccan", "1980-05-10, Egyptian"})
    void returnsACandidateWhenEitherDetailDiffers(LocalDate birthDate, String nationality) {
        Author existing = createAuthor();

        assertCandidates(repository.addIfNameAbsent(NAME, birthDate, nationality), existing.getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void returnsAnAuthorWithUnknownDetailsWithoutOverwritingThem() {
        Author existing = repository.addIfNameAbsent(NAME, null, null).createdAuthor();

        assertCandidates(repository.addIfNameAbsent(NAME, BIRTH_DATE, NATIONALITY), existing.getId());

        Author saved = repository.findById(existing.getId());
        assertNull(saved.getBirthDate());
        assertNull(saved.getNationality());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void returnsAMatchingAuthorWithABookAsACandidate() throws SQLException {
        Author existing = createAuthor();
        addBook(existing.getId());

        assertCandidates(repository.addIfNameAbsent(NAME, BIRTH_DATE, NATIONALITY), existing.getId());
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void confirmedRequestCreatesAnotherAuthorWhenTheExistingAuthorHasABook() throws SQLException {
        Author existing = createAuthor();
        addBook(existing.getId());

        Author created = assertCreated(repository.add(NAME, BIRTH_DATE, NATIONALITY));

        assertNotEquals(existing.getId(), created.getId());
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void reusesOnlyTheBooklessAuthorAmongSameNameMatches() throws SQLException {
        Author authorWithBook = createAuthor();
        addBook(authorWithBook.getId());
        Author booklessAuthor = assertCreated(repository.add(NAME, BIRTH_DATE, NATIONALITY));

        assertReused(booklessAuthor, repository.addIfNameAbsent(NAME, BIRTH_DATE, NATIONALITY));
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void confirmedRequestCreatesAnotherAuthorWithDifferentDetails() {
        Author existing = createAuthor();

        Author created = assertCreated(repository.add(NAME, BIRTH_DATE, "Egyptian"));

        assertNotEquals(existing.getId(), created.getId());
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void confirmedRequestStillReusesTheOnlyEligibleAuthor() {
        Author existing = createAuthor();

        assertReused(existing, repository.add(NAME, BIRTH_DATE, NATIONALITY));
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void firstRequestReturnsBothEligibleAuthors() throws SQLException {
        insertAmbiguousAuthors();

        assertCandidates(repository.addIfNameAbsent(NAME, null, null), 12L, 27L);
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void confirmedRequestStillReturnsBothEligibleAuthors() throws SQLException {
        insertAmbiguousAuthors();

        assertCandidates(repository.add(NAME, null, null), 12L, 27L);
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void returnsSameNameAuthorsInIdOrder() throws SQLException {
        Author first = createAuthor();
        addBook(first.getId());
        Author second = repository.add(NAME, BIRTH_DATE, NATIONALITY).createdAuthor();

        assertEquals(List.of(first.getId(), second.getId()), ids(repository.findByName(NAME)));
    }

    @Test
    void returnsNullForAnUnknownId() {
        assertNull(repository.findById(999L));
    }

    @Test
    void returnsEmptyListsWhenStorageIsEmpty() {
        assertTrue(repository.findAll().isEmpty());
        assertTrue(repository.findByName("Unknown").isEmpty());
    }

    @Test
    void leavesExistingRowsWhenAnInsertFails() {
        Author existing = createAuthor();

        assertThrows(IllegalStateException.class, () -> repository.add(" ", null, null));

        assertEquals(List.of(existing.getId()), ids(repository.findAll()));
    }

    private Author createAuthor() {
        return repository.addIfNameAbsent(NAME, BIRTH_DATE, NATIONALITY).createdAuthor();
    }

    private void addBook(long authorId) throws SQLException {
        Category category = new PostgresCategoryRepository(database).add("Science");
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO books (title, author_id, category_id, price_in_centimes)
                     VALUES ('Test Book', ?, ?, 12000)
                     """)) {
            statement.setLong(1, authorId);
            statement.setLong(2, category.getId());
            statement.executeUpdate();
        }
    }

    private void insertAmbiguousAuthors() throws SQLException {
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO authors (id, name) OVERRIDING SYSTEM VALUE
                     VALUES (27, ?), (12, ?)
                     """)) {
            statement.setString(1, NAME);
            statement.setString(2, NAME);
            statement.executeUpdate();
        }
    }

    private static Author assertCreated(AddResult result) {
        assertNotNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertTrue(result.matches().isEmpty());
        return result.createdAuthor();
    }

    private static void assertReused(Author expected, AddResult result) {
        assertNull(result.createdAuthor());
        assertNotNull(result.reusedAuthor());
        assertEquals(expected.getId(), result.reusedAuthor().getId());
        assertTrue(result.matches().isEmpty());
    }

    private static void assertCandidates(AddResult result, Long... expectedIds) {
        assertNull(result.createdAuthor());
        assertNull(result.reusedAuthor());
        assertEquals(List.of(expectedIds), ids(result.matches()));
    }

    private static void assertDetails(Author author, LocalDate birthDate, String nationality) {
        assertEquals(NAME, author.getName());
        assertEquals(birthDate, author.getBirthDate());
        assertEquals(nationality, author.getNationality());
    }

    private static List<Long> ids(List<Author> authors) {
        return authors.stream().map(Author::getId).toList();
    }
}
