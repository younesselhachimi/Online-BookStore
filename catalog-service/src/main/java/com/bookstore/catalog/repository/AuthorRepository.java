package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Author;

import java.time.LocalDate;
import java.util.List;

public interface AuthorRepository {

    /** Returns the author with this ID, or null if the ID is unknown. */
    Author findById(long id);

    /**
     * Returns all authors with this name, ignoring case and surrounding spaces.
     * Returns an empty list if no matching authors exist.
     */
    List<Author> findByName(String name);

    /** Returns all authors, or an empty list if there are none. */
    List<Author> findAll();

    /**
     * Adds an author with a generated ID.
     * Name is required; birth date, nationality, and birthPlace may be null.
     * Different authors may share a name. AuthorService requires a birthplace
     * when creating another author with an existing name.
     *
     * @return the saved author, including its generated ID
     * @throws IllegalArgumentException if the name is null or blank
     * @throws IllegalStateException if a database operation fails
     */
    Author add(String name, LocalDate birthDate, String nationality, String birthPlace);
}
