package com.bookstore.catalog;

import com.bookstore.catalog.model.Author;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class AuthorTest {

    @Test
    void keepsTheSuppliedAuthorDetails() {
        LocalDate birthDate = LocalDate.of(1952, 12, 5);
        Author author = new Author.Builder()
                .id(1)
                .name("Robert C. Martin")
                .birthDate(birthDate)
                .nationality("American")
                .build();

        assertEquals(1L, author.getId());
        assertEquals("Robert C. Martin", author.getName());
        assertEquals(birthDate, author.getBirthDate());
        assertEquals("American", author.getNationality());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void rejectsInvalidNamesAtConstruction(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> new Author.Builder().id(1).name(name).build());
    }

    @Test
    void rejectsAnOmittedName() {
        assertThrows(IllegalStateException.class,
                () -> new Author.Builder().id(1).build());
    }

    @Test
    void rejectsAnOmittedId() {
        assertThrows(IllegalStateException.class,
                () -> new Author.Builder().name("Ahmed Hassan").build());
    }

    @Test
    void validatesCreationDataBeforeAnIdIsAssigned() {
        Author.Builder builder = new Author.Builder().name("Ahmed Hassan");

        assertDoesNotThrow(builder::validate);
        assertThrows(IllegalStateException.class, builder::build);
    }

    @Test
    void allowsUnknownOptionalDetails() {
        Author author = new Author.Builder().id(1).name("Ahmed Hassan").build();

        assertNull(author.getBirthDate());
        assertNull(author.getNationality());
    }
}
