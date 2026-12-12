package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;
import com.bookstore.catalog.repository.AuthorRepository.AddResult;
import com.bookstore.catalog.service.AuthorService.CreationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthorServiceTest {

    private static final String NAME = "Ahmed Hassan";
    private static final String NATIONALITY = "Moroccan";
    private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 5, 10);
    private static final Author KNOWN_AUTHOR = author(1, BIRTH_DATE, NATIONALITY);
    private static final Author AUTHOR_WITHOUT_DETAILS = author(2, null, null);

    @Mock
    private AuthorRepository repository;

    private AuthorService service;

    @BeforeEach
    void setUp() {
        service = new AuthorService(repository);
    }

    @Test
    void listsExistingAuthors() {
        List<Author> authors = List.of(KNOWN_AUTHOR, AUTHOR_WITHOUT_DETAILS);
        when(repository.findAll()).thenReturn(authors);

        assertEquals(authors, service.listAuthors());
    }

    @Test
    void listsNoAuthorsWhenStorageIsEmpty() {
        when(repository.findAll()).thenReturn(List.of());

        assertTrue(service.listAuthors().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "'A', 'A'",
            "'  Ahmed Hassan  ', 'Ahmed Hassan'",
            "'Ahmed    Hassan', 'Ahmed Hassan'",
            "'\u00A0Ahmed\u00A0Hassan\u00A0', 'Ahmed Hassan'",
            "'  aHmEd   HaSsAn  ', 'aHmEd HaSsAn'"
    })
    void normalizesTheNameForSearch(String enteredName, String normalizedName) {
        List<Author> matches = List.of(KNOWN_AUTHOR);
        when(repository.findByName(normalizedName)).thenReturn(matches);

        assertEquals(matches, service.findAuthorsByName(enteredName));
    }

    @Test
    void searchReturnsNoMatchesForAnUnknownName() {
        when(repository.findByName("Unknown")).thenReturn(List.of());

        assertTrue(service.findAuthorsByName("Unknown").isEmpty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "   ", "\t", "\n", "\u00A0"})
    void rejectsMissingAndBlankNamesBeforeAccessingStorage(String name) {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.findAuthorsByName(name)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.addAuthor(name, null, null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.createDifferentPerson(name, null, null)));

        verifyNoInteractions(repository);
    }

    @Test
    void firstAttemptNormalizesInputAndReturnsTheCreatedAuthor() {
        when(repository.addIfNameAbsent(NAME, BIRTH_DATE, NATIONALITY))
                .thenReturn(new AddResult(KNOWN_AUTHOR, null, List.of()));

        CreationResult result = service.addAuthor(" \tAhmed   Hassan \n", BIRTH_DATE, "  Moroccan  ");

        assertEquals(new CreationResult(KNOWN_AUTHOR, null, List.of()), result);
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void firstAttemptReturnsTheReusedAuthor() {
        when(repository.addIfNameAbsent(NAME, BIRTH_DATE, NATIONALITY))
                .thenReturn(new AddResult(null, KNOWN_AUTHOR, List.of()));

        CreationResult result = service.addAuthor(NAME, BIRTH_DATE, NATIONALITY);

        assertEquals(new CreationResult(null, KNOWN_AUTHOR, List.of()), result);
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void firstAttemptReturnsCandidatesForSelection() {
        List<Author> matches = List.of(KNOWN_AUTHOR, AUTHOR_WITHOUT_DETAILS);
        when(repository.addIfNameAbsent(NAME, null, null))
                .thenReturn(new AddResult(null, null, matches));

        assertEquals(new CreationResult(null, null, matches), service.addAuthor(NAME, null, null));
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void confirmedRequestNormalizesInputAndReturnsTheCreatedAuthor() {
        when(repository.add(NAME, BIRTH_DATE, NATIONALITY))
                .thenReturn(new AddResult(KNOWN_AUTHOR, null, List.of()));

        CreationResult result = service.createDifferentPerson(" Ahmed   Hassan ", BIRTH_DATE, " Moroccan ");

        assertEquals(new CreationResult(KNOWN_AUTHOR, null, List.of()), result);
        verify(repository, never()).addIfNameAbsent(any(), any(), any());
    }

    @Test
    void confirmedRequestCanReuseAnAuthor() {
        when(repository.add(NAME, BIRTH_DATE, NATIONALITY))
                .thenReturn(new AddResult(null, KNOWN_AUTHOR, List.of()));

        CreationResult result = service.createDifferentPerson(NAME, BIRTH_DATE, NATIONALITY);

        assertEquals(new CreationResult(null, KNOWN_AUTHOR, List.of()), result);
    }

    @Test
    void confirmedRequestCanStillReturnCandidates() {
        List<Author> matches = List.of(KNOWN_AUTHOR, AUTHOR_WITHOUT_DETAILS);
        when(repository.add(NAME, null, null)).thenReturn(new AddResult(null, null, matches));

        CreationResult result = service.createDifferentPerson(NAME, null, null);

        assertEquals(new CreationResult(null, null, matches), result);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "   ", "\t"})
    void bothCreationPathsAcceptMissingDetailsAndNormalizeBlankNationality(String nationality) {
        AddResult stored = new AddResult(AUTHOR_WITHOUT_DETAILS, null, List.of());
        when(repository.addIfNameAbsent(NAME, null, null)).thenReturn(stored);
        when(repository.add(NAME, null, null)).thenReturn(stored);

        assertAll(
                () -> assertSame(AUTHOR_WITHOUT_DETAILS, service.addAuthor(NAME, null, nationality).createdAuthor()),
                () -> assertSame(AUTHOR_WITHOUT_DETAILS,
                        service.createDifferentPerson(NAME, null, nationality).createdAuthor()));
    }

    @Test
    void acceptsTodayAsTheBirthDate() {
        LocalDate today = LocalDate.now();
        Author created = author(1, today, null);
        when(repository.addIfNameAbsent(NAME, today, null))
                .thenReturn(new AddResult(created, null, List.of()));

        assertSame(created, service.addAuthor(NAME, today, null).createdAuthor());
    }

    @Test
    void bothCreationPathsRejectFutureBirthDates() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> service.addAuthor(NAME, tomorrow, null)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> service.createDifferentPerson(NAME, tomorrow, null)));

        verifyNoInteractions(repository);
    }

    @Test
    void findsAnAuthorById() {
        when(repository.findById(1L)).thenReturn(KNOWN_AUTHOR);

        assertSame(KNOWN_AUTHOR, service.findAuthorById(1L));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0})
    void rejectsNonPositiveIds(long id) {
        assertThrows(IllegalArgumentException.class, () -> service.findAuthorById(id));

        verifyNoInteractions(repository);
    }

    @Test
    void rejectsAnUnknownPositiveId() {
        when(repository.findById(99L)).thenReturn(null);

        assertThrows(NoSuchElementException.class, () -> service.findAuthorById(99L));
    }

    @Test
    void propagatesRepositoryFailure() {
        IllegalStateException failure = new IllegalStateException("Database unavailable");
        when(repository.addIfNameAbsent(NAME, null, null)).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.addAuthor(NAME, null, null)));
    }

    private static Author author(long id, LocalDate birthDate, String nationality) {
        return new Author.Builder().id(id).name(NAME).birthDate(birthDate).nationality(nationality).build();
    }
}
