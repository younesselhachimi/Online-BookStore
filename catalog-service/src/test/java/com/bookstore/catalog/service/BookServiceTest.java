package com.bookstore.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.NoSuchElementException;
import java.util.List;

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
class BookServiceTest {
    
    @Mock 
    BookRepository bookRepository;
    @Mock 
    AuthorRepository authorRepository;
    @Mock 
    CategoryRepository categoryRepository;

    private BookService catalogService;

    @BeforeEach
    void setUp() {
        catalogService = new BookService(
                                bookRepository, 
                                authorRepository, 
                                categoryRepository
                            );
    }

    @Test
    void findBookByIdReturnsTheStoredBook() {
        Author author = new Author.Builder().id(1).name("Robert Basmadigian").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build();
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
        assertThrows(IllegalArgumentException.class, () -> catalogService.addBook("Clean Code", 1L, 99L,
                           8990L, "Cover"));

        verifyNoInteractions(bookRepository);
    }

    @Test 
    void addBookRejectsAnUnknownCategoryAndSavesNothing() {
        Author author = new Author.Builder().id(2).name("Shakespeare").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build();
        when(authorRepository.findById(2L)).thenReturn(author);

        assertThrows(IllegalArgumentException.class, () -> catalogService.addBook("Clean Code", author.getId(), 99L,
                           8990L, "Cover"));

        verifyNoInteractions(bookRepository);
    }

    @Test 
    void addValidBookAndSaveItAndReturnIt() {
        Author author = new Author.Builder().id(2).name("Shakespeare").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build();
        Category category = new Category(2, "Literature");

        when(authorRepository.findById(2L)).thenReturn(author);
        when(categoryRepository.findById(2L)).thenReturn(category);

        Book savedBook = new Book.Builder()
                .id(43L)
                .title("Othello")
                .author(author)
                .category(category)
                .priceInCentimes(9990L)
                .coverReference("newCover")
                .build();
        when(bookRepository.add("Othello", author, category, 9990L, "newCover"))
                .thenReturn(savedBook);

        Book book = catalogService.addBook("Othello", author.getId(), category.getId(), 9990, "newCover");

        assertSame(savedBook, book);
        assertEquals(43L, book.getId());
        assertEquals(2L, book.getAuthor().getId());
        assertSame(category, book.getCategory());

        verify(bookRepository).add("Othello", author, category, 9990L, "newCover");
    }

    @Test
    void addBookRejectsInvalidDetailsBeforeSaving() {
        Author author = new Author.Builder().id(2L).name("Shakespeare").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build();
        Category category = new Category(2L, "Literature");
        when(authorRepository.findById(2L)).thenReturn(author);
        when(categoryRepository.findById(2L)).thenReturn(category);

        assertThrows(IllegalArgumentException.class,
                () -> catalogService.addBook(" ", 2L, 2L, 9990L, "cover"));
        assertThrows(IllegalArgumentException.class,
                () -> catalogService.addBook("Othello", 2L, 2L, -1L, "cover"));

        verifyNoInteractions(bookRepository);
    }

    @Test 
    void editBookThrowsWhenTheBookIsUknown() {
        Author author = new Author.Builder().id(2).name("Shakespeare").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build();
        Category category = new Category(2, "Literature");

        when(authorRepository.findById(2L)).thenReturn(author);
        when(categoryRepository.findById(2L)).thenReturn(category);
        
        doThrow(NoSuchElementException.class).when(bookRepository).update(any());
        assertThrows(BookNotFoundException.class, () -> catalogService.editBook(44L, "Atomic Habits", author.getId(), category.getId(), 11999L, "its cover"));
    }

    @Test
    void editBookRejectsAnUnknownAuthorBeforeSaving() {
        assertThrows(IllegalArgumentException.class,
                () -> catalogService.editBook(42L, "Othello", 2L, 2L, 9990L, null));

        verifyNoInteractions(bookRepository);
    }

    @Test
    void editBookRejectsAnUnknownCategoryBeforeSaving() {
        Author author = new Author.Builder().id(2L).name("Shakespeare").build();
        when(authorRepository.findById(2L)).thenReturn(author);

        assertThrows(IllegalArgumentException.class,
                () -> catalogService.editBook(42L, "Othello", 2L, 2L, 9990L, null));

        verifyNoInteractions(bookRepository);
    }

    @Test 
    void SearchingReturnWhateverTheRepositoryFinds() {
        Author author = new Author.Builder().id(4).name("Gustavo fring").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build();
        Category category = new Category(4, "Chemistry");

        Book myBook = new Book.Builder()
                    .id(42)
                    .title("cook meth well")
                    .author(author)
                    .category(category)
                    .priceInCentimes(8990)
                    .build();

        List<Book> myBooks = List.of(myBook);
        
        when(bookRepository.search("cook meth well", null, null)).thenReturn(myBooks);
        List<Book> books = catalogService.searchBooks("cook meth well", null, null);

        assertSame(myBooks, books);
    }

    @Test
    void listBooksReturnsAllBooksFromRepository() {
        Book book = new Book.Builder()
                .id(42L)
                .title("Clean Code")
                .author(new Author.Builder().id(1L).name("Robert C. Martin").birthDate(java.time.LocalDate.of(1980, 1, 1)).nationality("Test nationality").build())
                .category(new Category(1L, "Programming"))
                .priceInCentimes(8990L)
                .build();

        List<Book> expectedBooks = List.of(book);
        when(bookRepository.search(null, null, null)).thenReturn(expectedBooks);

        List<Book> actualBooks = catalogService.listBooks();

        assertEquals(expectedBooks, actualBooks);
        verify(bookRepository).search(null, null, null);
    }
}
