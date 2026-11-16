package com.bookstore.catalog;

import org.junit.jupiter.api.Test;
import com.bookstore.catalog.model.Author;


import static org.junit.jupiter.api.Assertions.*;

 
class AuthorTest {

    @Test
    void keepsTheSuppliedIdAndName() {
        Author author = new Author(1, "Robert C. Martin");

        assertEquals(1L, author.getId());
        assertEquals("Robert C. Martin", author.getName());
    }

    @Test
    void rejectsInvalidNamesAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new Author(1, null));
        assertThrows(IllegalArgumentException.class, () -> new Author(1, ""));
        assertThrows(IllegalArgumentException.class, () -> new Author(1, "   "));
    }
}