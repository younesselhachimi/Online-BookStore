package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Book;

import java.util.List;

public interface BookRepository {

    /** Returns the book with this ID, or null if the ID is unknown. */
    Book findById(long id);

    /**
     * Matches titles by case-insensitive substring.
     * A null or blank title skips the title filter.
     * A null authorId or categoryId skips that filter.
     * A book must match every supplied filter.
     * Returns all books if no filters are supplied.
     * Returns an empty list if no books match.
     */
    List<Book> search(String title, Long authorId, Long categoryId);

   
    void add(Book book);
     /**
     * Stores a new book.
     *
     * @throws IllegalStateException if the book ID already exists
     */

   
    void update(Book book);
     /**
     * Updates the stored book with the same ID as the supplied book.
     *
     * @throws java.util.NoSuchElementException if the book ID is unknown
     */
}