package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Author;

import java.util.List;

public interface AuthorRepository {

    /** Returns the author with this ID, or null if the ID is unknown. */
    Author findById(long id);

    /** Returns all authors, or an empty list if there are none. */
    List<Author> findAll();

    /**
     * Stores a new author.
     *
     * @throws IllegalStateException if the author ID already exists
     */
    void add(Author author);
}