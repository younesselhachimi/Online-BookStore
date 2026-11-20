package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Category;

import java.util.List;

public interface CategoryRepository {

    /** Returns the category, or null if the ID is unknown. */
    Category findById(long id);

    /**
     * Finds a category by name, ignoring case and surrounding spaces.
     * Returns null if no matching category exists.
     */
    Category findByName(String name);

    List<Category> findAll();

    /**
     * Creates a category with a generated ID.
     * Stores the name without surrounding spaces.
     *
     * @return the saved category, including its generated ID
     * @throws IllegalArgumentException if the name is null, blank,
     *         or already exists ignoring case
     * @throws IllegalStateException if a database operation fails
     */
    Category add(String name);
}