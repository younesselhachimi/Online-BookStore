package com.bookstore.catalog.service;



import com.bookstore.catalog.exception.BookNotFoundException;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.AuthorRepository;
import com.bookstore.catalog.repository.BookRepository;
import com.bookstore.catalog.repository.CategoryRepository;

import java.util.List;
import java.util.NoSuchElementException;

/*
this file manages the actions related to books and checks the rules before asking a repository to save or retrieve data.
*/

public class BookService {

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final CategoryRepository categoryRepository;

    public BookService(BookRepository bookRepository,
                          AuthorRepository authorRepository,
                          CategoryRepository categoryRepository) {
        this.bookRepository = bookRepository;
        this.authorRepository = authorRepository;
        this.categoryRepository = categoryRepository;
    }

    public Book findBookById(long id) {
        Book book = bookRepository.findById(id);

        if (book == null) {
            throw new BookNotFoundException(id);
        }

        return book;
    }

    public List<Book> listBooks() {
        return bookRepository.search(null, null, null);
        // null means don’t filter by this field 
        // so this means ''return all books''
    }

    public List<Book> searchBooks(String title, Long authorId, Long categoryId) {
        return bookRepository.search(title, authorId, categoryId);
    }
/* 
    public List<Category> listCategories() {
        return categoryRepository.findAll();
    }
*/
    public Book addBook(String title, long authorId, long categoryId,
                        long priceInCentimes, String coverReference) {
        Author author = authorRepository.findById(authorId);
        if (author == null) {
            throw new IllegalArgumentException("Unknown author ID: " + authorId);
        }

        Category category = categoryRepository.findById(categoryId);
        if (category == null) {
            throw new IllegalArgumentException("Unknown category ID: " + categoryId);
        }

        new Book.Builder()
                .title(title)
                .author(author)
                .category(category)
                .priceInCentimes(priceInCentimes)
                .coverReference(coverReference)
                .validate();

        return bookRepository.add(title, author, category,
                priceInCentimes, coverReference);
    }

    public Book editBook(long id, String title, long authorId, long categoryId,
                         long priceInCentimes, String coverReference) {
        Book updatedBook = buildBook(id, title, authorId, categoryId,
                priceInCentimes, coverReference);

        try {
            bookRepository.update(updatedBook);
        } catch (NoSuchElementException exception) {
            throw new BookNotFoundException(id);
        }

        return updatedBook;
    }

    private Book buildBook(long id, String title, long authorId, long categoryId,
                           long priceInCentimes, String coverReference) {
        Author author = authorRepository.findById(authorId);
        if (author == null) {
            throw new IllegalArgumentException("Unknown author ID: " + authorId);
        }

        Category category = categoryRepository.findById(categoryId);
        if (category == null) {
            throw new IllegalArgumentException("Unknown category ID: " + categoryId);
        }

        return new Book.Builder()
                .id(id)
                .title(title)
                .author(author)
                .category(category)
                .priceInCentimes(priceInCentimes)
                .coverReference(coverReference)
                .build();
    }
}