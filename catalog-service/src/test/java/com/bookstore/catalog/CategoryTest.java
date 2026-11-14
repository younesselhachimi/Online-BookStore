package com.bookstore.catalog;

import org.junit.jupiter.api.Test;

import com.bookstore.catalog.model.Category;

import static org.junit.jupiter.api.Assertions.*;


class CategoryTest {

    @Test
    void renamesCategoryAndKeepsItsId() {
        Category category = new Category(1, "Computing");

        category.rename("Computer Science");

        assertEquals(1L, category.getId());
        assertEquals("Computer Science", category.getName());
    }

    @Test
    void rejectsInvalidNamesAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new Category(1, null));
        assertThrows(IllegalArgumentException.class, () -> new Category(1, ""));
        assertThrows(IllegalArgumentException.class, () -> new Category(1, "   "));
    }

    @Test
    void keepsThePreviousNameWhenRenameFails() {
        Category category = new Category(1, "Computing");

        assertThrows(IllegalArgumentException.class, () -> category.rename("   "));
        assertEquals("Computing", category.getName());
    }

    @Test
    void keepsTheLastNameAfterSeveralRenames() {
        Category category = new Category(2, "Architecture");

        category.rename("Biology");
        category.rename("Astronomy");

        assertEquals("Astronomy", category.getName());
    }
}