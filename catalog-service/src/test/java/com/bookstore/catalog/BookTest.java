package com.bookstore.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.model.Category;

import static org.junit.jupiter.api.Assertions.*;

class BookTest {

    private final Author author = new Author.Builder().id(1).name("Robert C. Martin").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build();
    private final Category category = new Category(1, "Computer Science");

    @Test
    void buildsBookWithTheSuppliedValues() {
        Book book = validBuilder()
                .coverReference("covers/clean-code.jpg")
                .build();

        assertEquals(42L, book.getId());
        assertEquals("Clean Code", book.getTitle());
        assertSame(author, book.getAuthor());
        assertSame(category, book.getCategory());
        assertEquals(8990L, book.getPriceInCentimes());
        assertEquals("covers/clean-code.jpg", book.getCoverReference());
    }

    @Test
    void allowsAnOmittedCover() {
        assertNull(validBuilder().build().getCoverReference());
    }

    @Test
    void acceptsAnExplicitPriceOfZero() {
        Book book = validBuilder().priceInCentimes(0).build();

        assertEquals(0L, book.getPriceInCentimes());
    }

    @Test
    void rejectsAnOmittedPrice() {
        Book.Builder builder = new Book.Builder()
                .id(42)
                .title("Clean Code")
                .author(author)
                .category(category);

        assertThrows(IllegalStateException.class, builder::build);
    }

    @Test
    void rejectsANegativePrice() {
        Book.Builder builder = validBuilder().priceInCentimes(-1);

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsAnOmittedId() {
        Book.Builder builder = new Book.Builder()
                .title("Clean Code")
                .author(author)
                .category(category)
                .priceInCentimes(8990);

        assertThrows(IllegalStateException.class, builder::build);
    }

    @ParameterizedTest
    @ValueSource(strings = {"   ", "\u00A0", " \u00A0 "})
    void rejectsABlankTitle(String title) {
        Book.Builder builder = validBuilder().title(title);

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsAMissingTitle() {
        Book.Builder builder = validBuilder().title(null);

        assertThrows(IllegalStateException.class, builder::build);
    }

    @Test
    void rejectsAMissingAuthor() {
        Book.Builder builder = validBuilder().author(null);

        assertThrows(IllegalStateException.class, builder::build);
    }

    @Test
    void rejectsAMissingCategory() {
        Book.Builder builder = validBuilder().category(null);

        assertThrows(IllegalStateException.class, builder::build);
    }

    private Book.Builder validBuilder() {
        return new Book.Builder()
                .id(42)
                .title("Clean Code")
                .author(author)
                .category(category)
                .priceInCentimes(8990);
    }
}
