package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Category;

import java.util.List;

public interface CategoryRepository {

    /** Returns the category with this ID, or null if the ID is unknown. */
    Category findById(long id);

    /** Returns all categories, or an empty list if there are none. */
    List<Category> findAll();

    
    void add(Category category);
    /**
     * Stores a new category.
     *
     * @throws IllegalStateException if the category ID already exists
     */
}