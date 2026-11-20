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
     * Name is required. Birth date and nationality may be null only when
     * no author with the same name exists. Otherwise both are required.
     * Rejects a matching name, birth date, and nationality when both optional
     * fields are known. Name and nationality comparisons ignore case and
     * surrounding spaces. Implementations must enforce this atomically.
     *
     * @return the saved author, including its generated ID
     * @throws IllegalArgumentException if the name is null or blank,
     *         identifying details are missing for an existing name,
     *         or all three identifying fields match an existing author
     * @throws IllegalStateException if a database operation fails
     */
    Author add(String name, LocalDate birthDate, String nationality);
}
