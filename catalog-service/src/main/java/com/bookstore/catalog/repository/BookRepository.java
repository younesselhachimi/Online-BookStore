package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.model.Category;

import java.util.List;

public interface BookRepository {

    /**
     * Returns the book with this ID,
     * or null if the ID is unknown.
     */
    Book findById(long id);

    /**
     * Matches titles by case-insensitive substring.
     *
     * A null or blank title skips the title filter.
     * A null authorId or categoryId skips that filter.
     * A book must match every supplied filter.
     *
     * Returns all books if no filters are supplied.
     * Returns an empty list if no books match.
     */
    List<Book> search(String title,
                      Long authorId,
                      Long categoryId);

    /**
     * Adds a book with a generated ID.
     *
     * @return the saved book, including its generated ID
     * @throws IllegalStateException if a database operation fails
     */
    Book add(String title,
                Author author,
                Category category,
                long priceInCentimes,
                String coverReference);

    /**
     * Updates the stored book with the supplied ID.
     *
     * @throws java.util.NoSuchElementException
     *         if the book ID is unknown
     */
    void update(Book book);
}
