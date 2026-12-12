package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.model.Category;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class PostgresBookRepositoryIT extends CatalogTestDatabase {

    private PostgresBookRepository repository;
    private Author firstAuthor;
    private Author selectedAuthor;
    private Category programming;
    private Category reference;

    @BeforeEach
    void setUp() throws SQLException {
        DatabaseConnection database = CatalogTestDatabase.reset();
        repository = new PostgresBookRepository(database);
        PostgresAuthorRepository authors = new PostgresAuthorRepository(database);
        PostgresCategoryRepository categories = new PostgresCategoryRepository(database);
        firstAuthor = authors.addIfNameAbsent("Ahmed Hassan", null, null).createdAuthor();
        selectedAuthor = authors.add("Ahmed Hassan", LocalDate.of(1980, 5, 10), null)
                .createdAuthor();
        programming = categories.add("Programming");
        reference = categories.add("Reference");
    }

    @Test
    void roundTripKeepsTheSelectedSameNameAuthor() {
        Book saved = repository.add("Java Basics", selectedAuthor, programming, 0L, null);
        Book loaded = repository.findById(saved.getId());

        assertTrue(saved.getId() > 0);
        assertEquals(saved.getId(), loaded.getId());
        assertEquals(selectedAuthor.getId(), loaded.getAuthor().getId());
        assertEquals(programming.getId(), loaded.getCategory().getId());
        assertNull(loaded.getCoverReference());
        assertTrue(repository.search("Java Basics", firstAuthor.getId(), null).isEmpty());
    }

    @Test
    void combinesFiltersAndMatchesTitleWildcardsLiterally() {
        Book saved = repository.add("Java 100%_!Guide", selectedAuthor, programming, 0L, null);
        repository.add("Java 100XX_!Guide", selectedAuthor, programming, 0L, null);
        repository.add("Java 100%X!Guide", selectedAuthor, programming, 0L, null);
        repository.add("Java 100%_!Guide", firstAuthor, programming, 0L, null);
        repository.add("Java 100%_!Guide", selectedAuthor, reference, 0L, null);

        List<Book> matches = repository.search("JAVA 100%_!", selectedAuthor.getId(), programming.getId());

        assertEquals(List.of(saved.getId()), matches.stream().map(Book::getId).toList());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void listsBooksWhenFiltersAreAbsent(String title) {
        assertTrue(repository.search(title, null, null).isEmpty());
        Book first = repository.add("Java Basics", firstAuthor, programming, 0L, null);
        Book second = repository.add("Reference Guide", selectedAuthor, reference, 0L, null);

        List<Book> matches = repository.search(title, null, null);

        assertEquals(List.of(first.getId(), second.getId()), matches.stream().map(Book::getId).toList());
    }

    @Test
    void updatesTheStoredBook() {
        Book saved = repository.add("Java Basics", firstAuthor, programming, 0L, null);
        Book updated = revisedBook(saved.getId());

        repository.update(updated);
        Book loaded = repository.findById(saved.getId());

        assertEquals(updated.getTitle(), loaded.getTitle());
        assertEquals(updated.getAuthor().getId(), loaded.getAuthor().getId());
        assertEquals(updated.getCategory().getId(), loaded.getCategory().getId());
        assertEquals(updated.getPriceInCentimes(), loaded.getPriceInCentimes());
        assertEquals(updated.getCoverReference(), loaded.getCoverReference());
    }

    @Test
    void reportsUnknownBookIds() {
        long missingId = Long.MAX_VALUE;

        assertNull(repository.findById(missingId));
        assertThrows(NoSuchElementException.class, () -> repository.update(revisedBook(missingId)));
    }

    private Book revisedBook(long id) {
        return new Book.Builder()
                .id(id)
                .title("Revised Java")
                .author(selectedAuthor)
                .category(reference)
                .priceInCentimes(15900L)
                .coverReference("revised.jpg")
                .build();
    }
}
