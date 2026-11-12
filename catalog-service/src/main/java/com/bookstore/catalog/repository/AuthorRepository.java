package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Author;

public interface AuthorRepository {

    /** Returns the author with this ID, or null if the ID is unknown. */
    Author findById(long id);

   
    void add(Author author);
     /**
     * Stores a new author.
     *
     * @throws IllegalStateException if the author ID already exists
     */
}