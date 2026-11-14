package com.bookstore.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bookstore.catalog.exception.BookNotFoundException;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.AuthorRepository;
import com.bookstore.catalog.repository.BookRepository;
import com.bookstore.catalog.repository.CategoryRepository;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {
    
    @Mock 
    BookRepository bookRepository;
    @Mock 
    AuthorRepository authorRepository;
    @Mock 
    CategoryRepository categoryRepository;

    private CatalogService catalogService;

    @BeforeEach
    void setUp() {
        catalogService = new CatalogService(
                                bookRepository, 
                                authorRepository, 
                                categoryRepository
                            );
    }

    @Test
    void findBookByIdReturnsTheStoredBook() {
        Author author = new Author(1, "Robert Basmadigian");
        Category category = new Category(1, "Science");

        Book book = new Book.Builder()
                    .id(42)
                    .title("Clean Code")
                    .author(author)
                    .category(category)
                    .priceInCentimes(8990)
                    .build();

        when(bookRepository.findById(42L)).thenReturn(book);

        Book result = catalogService.findBookById(42);

        assertSame(book, result);
    }

    @Test 
    void findBookByIdThrowsWhenTheBookIsUnknown() {
        assertThrows(BookNotFoundException.class, () -> catalogService.findBookById(42L));
    }

    @Test 
    void addBookRejectsAnUnknownAuthorAndSavesNothing() {
        assertThrows(IllegalArgumentException.class, () -> catalogService.addBook(42L, "Clean Code", 1L, 99L,
                           8990L, "Cover"));

        verify(bookRepository, never()).add(any());
    }
}
