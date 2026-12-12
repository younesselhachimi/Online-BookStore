package com.bookstore.catalog.service;

import com.bookstore.catalog.exception.BookNotFoundException;
import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.AuthorRepository;
import com.bookstore.catalog.repository.BookRepository;
import com.bookstore.catalog.repository.CategoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    private static final String TITLE = "Othello";
    private static final String COVER = "cover.jpg";
    private static final long PRICE = 9990L;
    private static final long BOOK_ID = 42L;
    private static final Author AUTHOR = new Author.Builder().id(2L).name("Shakespeare").build();
    private final Category category = new Category(2L, "Literature");

    @Mock
    private BookRepository books;

    @Mock
    private AuthorRepository authors;

    @Mock
    private CategoryRepository categories;

    private BookService service;

    @BeforeEach
    void setUp() {
        service = new BookService(books, authors, categories);
    }

    @Test
    void findsTheStoredBook() {
        Book saved = book();
        when(books.findById(BOOK_ID)).thenReturn(saved);

        assertSame(saved, service.findBookById(BOOK_ID));
    }

    @Test
    void throwsWhenTheBookIdIsUnknown() {
        assertThrows(BookNotFoundException.class, () -> service.findBookById(BOOK_ID));
    }

    @Test
    void addRejectsAnUnknownAuthor() {
        assertThrows(IllegalArgumentException.class, () -> service.addBook(TITLE, 99L, category.getId(), PRICE, COVER));

        verifyNoInteractions(books);
    }

    @Test
    void addRejectsAnUnknownCategory() {
        when(authors.findById(AUTHOR.getId())).thenReturn(AUTHOR);

        assertThrows(IllegalArgumentException.class, () -> service.addBook(TITLE, AUTHOR.getId(), 99L, PRICE, COVER));

        verifyNoInteractions(books);
    }

    @Test
    void addsAndReturnsTheSavedBook() {
        stubBookReferences();
        Book saved = book();
        when(books.add(TITLE, AUTHOR, category, PRICE, COVER)).thenReturn(saved);

        Book result = service.addBook(TITLE, AUTHOR.getId(), category.getId(), PRICE, COVER);

        assertSame(saved, result);
        verify(books).add(TITLE, AUTHOR, category, PRICE, COVER);
    }

    @ParameterizedTest
    @CsvSource({"' ', 9990", "Othello, -1"})
    void addRejectsInvalidDetailsBeforeSaving(String title, long price) {
        stubBookReferences();

        assertThrows(IllegalArgumentException.class,
                () -> service.addBook(title, AUTHOR.getId(), category.getId(), price, COVER));

        verifyNoInteractions(books);
    }

    @Test
    void editThrowsWhenTheBookIdIsUnknown() {
        stubBookReferences();
        doThrow(NoSuchElementException.class).when(books).update(any());

        assertThrows(BookNotFoundException.class,
                () -> service.editBook(BOOK_ID, TITLE, AUTHOR.getId(), category.getId(), PRICE, COVER));
    }

    @Test
    void editRejectsAnUnknownAuthor() {
        assertThrows(IllegalArgumentException.class,
                () -> service.editBook(BOOK_ID, TITLE, 99L, category.getId(), PRICE, COVER));

        verifyNoInteractions(books);
    }

    @Test
    void editRejectsAnUnknownCategory() {
        when(authors.findById(AUTHOR.getId())).thenReturn(AUTHOR);

        assertThrows(IllegalArgumentException.class,
                () -> service.editBook(BOOK_ID, TITLE, AUTHOR.getId(), 99L, PRICE, COVER));

        verifyNoInteractions(books);
    }

    @Test
    void editsAndReturnsTheBookItSaves() {
        stubBookReferences();

        Book updated = service.editBook(BOOK_ID, TITLE, AUTHOR.getId(), category.getId(), PRICE, COVER);

        assertEquals(BOOK_ID, updated.getId());
        assertEquals(TITLE, updated.getTitle());
        assertSame(AUTHOR, updated.getAuthor());
        assertSame(category, updated.getCategory());
        assertEquals(PRICE, updated.getPriceInCentimes());
        assertEquals(COVER, updated.getCoverReference());
        verify(books).update(updated);
    }

    @Test
    void returnsSearchResultsFromTheRepository() {
        List<Book> matches = List.of(book());
        when(books.search(TITLE, null, null)).thenReturn(matches);

        assertSame(matches, service.searchBooks(TITLE, null, null));
    }

    @Test
    void listsBooksWithNoFilters() {
        List<Book> matches = List.of(book());
        when(books.search(null, null, null)).thenReturn(matches);

        assertEquals(matches, service.listBooks());
    }

    private void stubBookReferences() {
        when(authors.findById(AUTHOR.getId())).thenReturn(AUTHOR);
        when(categories.findById(category.getId())).thenReturn(category);
    }

    private Book book() {
        return new Book.Builder()
                .id(BOOK_ID)
                .title(TITLE)
                .author(AUTHOR)
                .category(category)
                .priceInCentimes(PRICE)
                .coverReference(COVER)
                .build();
    }
}
