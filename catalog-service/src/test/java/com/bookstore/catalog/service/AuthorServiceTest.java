package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

    private static final LocalDate BIRTH_DATE =
            LocalDate.of(1980, 5, 10);

    // Fake repository: these tests do not access the database.
    @Mock
    private AuthorRepository repository;

    private AuthorService service;

    @BeforeEach
    void setUp() {
        // Create a fresh service before every test.
        service = new AuthorService(repository);
    }

    @Test
    void listAuthorsReturnsExistingAuthors() {
        // Prepare the authors returned by the repository.
        List<Author> expected = List.of(
                author(1, BIRTH_DATE, "Moroccan"),
                author(2, null, null));

        when(repository.findAll()).thenReturn(expected);

        List<Author> actual = service.listAuthors();

        // The service must return the same authors.
        assertEquals(expected, actual);
    }

    @Test
    void listAuthorsReturnsEmptyList() {
        // No authors exist in storage.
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
    void searchNormalizesName(
            String enteredName,
            String normalizedName) {

        // Each row checks whitespace cleanup and preserved capitalization.
        List<Author> expected = List.of(
                author(1, BIRTH_DATE, "Moroccan"));

        when(repository.findByName(normalizedName))
                .thenReturn(expected);

        List<Author> actual =
                service.findAuthorsByName(enteredName);

        assertEquals(expected, actual);
        verify(repository).findByName(normalizedName);
    }

    @Test
    void searchReturnsEmptyListWhenNoMatchesExist() {
        // Searching for an unknown name should return an empty list.
        when(repository.findByName("Unknown"))
                .thenReturn(List.of());

        assertTrue(
                service.findAuthorsByName("Unknown").isEmpty());
    }

    @Test
    void searchRejectsNullName() {
        // Reject a missing name before calling the repository.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.findAuthorsByName(null));

        verify(repository, never()).findByName(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", "\n", "\u00A0"})
    void searchRejectsBlankNames(String name) {
        // Empty names and whitespace-only names are invalid.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.findAuthorsByName(name));

        verify(repository, never()).findByName(any());
    }

    @Test
    void addAuthorReturnsCreatedAuthor() {
        // Arrange: the repository reports successful creation.
        Author created = author(1, BIRTH_DATE, "Moroccan");

        when(repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan"))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        // Act
        AuthorService.CreationResult result =
                service.addAuthor(
                        "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        // Assert: only the created-author outcome is populated.
        assertAll(
                () -> assertEquals(created, result.createdAuthor()),
                () -> assertNull(result.reusedAuthor()),
                () -> assertTrue(result.matches().isEmpty()));

        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void addAuthorReturnsReusedAuthor() {
        // The repository reports reuse; this does not test its no-books check.
        Author existing = author(1, BIRTH_DATE, "Moroccan");

        when(repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan"))
                .thenReturn(new AuthorRepository.AddResult(
                        null, existing, List.of()));

        AuthorService.CreationResult result =
                service.addAuthor(
                        "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        // Only the reused-author outcome should be populated.
        assertAll(
                () -> assertNull(result.createdAuthor()),
                () -> assertEquals(existing, result.reusedAuthor()),
                () -> assertTrue(result.matches().isEmpty()));

        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void addAuthorReturnsMatchesForUserDecision() {
        // Matching authors must be returned for the user's selection.
        List<Author> matches = List.of(
                author(1, BIRTH_DATE, "Moroccan"),
                author(2, null, null));

        when(repository.addIfNameAbsent(
                "Ahmed Hassan", null, null))
                .thenReturn(new AuthorRepository.AddResult(
                        null, null, matches));

        AuthorService.CreationResult result =
                service.addAuthor("Ahmed Hassan", null, null);

        assertAll(
                () -> assertNull(result.createdAuthor()),
                () -> assertNull(result.reusedAuthor()),
                () -> assertEquals(matches, result.matches()));

        // The first attempt must not call confirmed creation.
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void addAuthorNormalizesNameAndNationality() {
        // The repository should receive cleaned input.
        Author created = author(1, BIRTH_DATE, "Moroccan");

        when(repository.addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan"))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        AuthorService.CreationResult result =
                service.addAuthor(
                        " \tAhmed   Hassan \n",
                        BIRTH_DATE,
                        "  Moroccan  ");

        assertEquals(created, result.createdAuthor());

        verify(repository).addIfNameAbsent(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan");
    }

    @Test
    void addAuthorAcceptsNullOptionalDetails() {
        // Birth date and nationality may both be missing.
        Author created = author(1, null, null);

        when(repository.addIfNameAbsent(
                "Ahmed Hassan", null, null))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        AuthorService.CreationResult result =
                service.addAuthor("Ahmed Hassan", null, null);

        assertEquals(created, result.createdAuthor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t"})
    void addAuthorConvertsBlankNationalityToNull(
            String nationality) {

        // Blank nationality must be passed to storage as null.
        Author created = author(1, null, null);

        when(repository.addIfNameAbsent(
                "Ahmed Hassan", null, null))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        AuthorService.CreationResult result =
                service.addAuthor(
                        "Ahmed Hassan", null, nationality);

        assertEquals(created, result.createdAuthor());

        verify(repository).addIfNameAbsent(
                "Ahmed Hassan", null, null);
    }

    @Test
    void addAuthorRejectsNullName() {
        // A required name cannot be null.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.addAuthor(null, null, null));

        verify(repository, never())
                .addIfNameAbsent(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", "\n", "\u00A0"})
    void addAuthorRejectsBlankNames(String name) {
        // Invalid names must be rejected before storage is accessed.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.addAuthor(name, null, null));

        verify(repository, never())
                .addIfNameAbsent(any(), any(), any());
    }

    @Test
    void addAuthorAcceptsTodayAsBirthDate() {
        // Today is the latest valid birth date.
        LocalDate today = LocalDate.now();
        Author created = author(1, today, null);

        when(repository.addIfNameAbsent(
                "Ahmed Hassan", today, null))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        AuthorService.CreationResult result =
                service.addAuthor("Ahmed Hassan", today, null);

        assertEquals(created, result.createdAuthor());
    }

    @Test
    void addAuthorRejectsFutureBirthDate() {
        // A future birth date must fail before repository creation.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.addAuthor(
                        "Ahmed Hassan", LocalDate.MAX, null));

        verify(repository, never())
                .addIfNameAbsent(any(), any(), any());
    }

    @Test
    void confirmedCreationReturnsCreatedAuthor() {
        // After confirmation, the service uses repository.add().
        Author created = author(2, BIRTH_DATE, "Moroccan");

        when(repository.add(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan"))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        AuthorService.CreationResult result =
                service.createDifferentPerson(
                        " Ahmed   Hassan ",
                        BIRTH_DATE,
                        " Moroccan ");

        assertAll(
                () -> assertEquals(created, result.createdAuthor()),
                () -> assertNull(result.reusedAuthor()),
                () -> assertTrue(result.matches().isEmpty()));

        verify(repository).add(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        verify(repository, never())
                .addIfNameAbsent(any(), any(), any());
    }

    @Test
    void confirmedCreationReturnsReusedAuthor() {
        // Confirmation still allows the repository to apply the reuse rule.
        Author existing = author(1, BIRTH_DATE, "Moroccan");

        when(repository.add(
                "Ahmed Hassan", BIRTH_DATE, "Moroccan"))
                .thenReturn(new AuthorRepository.AddResult(
                        null, existing, List.of()));

        AuthorService.CreationResult result =
                service.createDifferentPerson(
                        "Ahmed Hassan", BIRTH_DATE, "Moroccan");

        assertAll(
                () -> assertNull(result.createdAuthor()),
                () -> assertEquals(existing, result.reusedAuthor()),
                () -> assertTrue(result.matches().isEmpty()));
    }

    @Test
    void confirmedCreationAcceptsNullOptionalDetails() {
        // Confirmed creation also accepts missing optional details.
        Author created = author(2, null, null);

        when(repository.add("Ahmed Hassan", null, null))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        AuthorService.CreationResult result =
                service.createDifferentPerson(
                        "Ahmed Hassan", null, null);

        assertEquals(created, result.createdAuthor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t"})
    void confirmedCreationConvertsBlankNationalityToNull(
            String nationality) {

        // Nationality normalization also applies after confirmation.
        Author created = author(2, null, null);

        when(repository.add("Ahmed Hassan", null, null))
                .thenReturn(new AuthorRepository.AddResult(
                        created, null, List.of()));

        AuthorService.CreationResult result =
                service.createDifferentPerson(
                        "Ahmed Hassan", null, nationality);

        assertEquals(created, result.createdAuthor());

        verify(repository).add("Ahmed Hassan", null, null);
    }

    @Test
    void confirmedCreationRejectsNullName() {
        // Confirmation does not bypass required-name validation.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.createDifferentPerson(
                        null, null, null));

        verify(repository, never()).add(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", "\n", "\u00A0"})
    void confirmedCreationRejectsBlankNames(String name) {
        // Blank names remain invalid after confirmation.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.createDifferentPerson(
                        name, null, null));

        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void confirmedCreationRejectsFutureBirthDate() {
        // Confirmation does not bypass birth-date validation.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.createDifferentPerson(
                        "Ahmed Hassan", LocalDate.MAX, null));

        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void findAuthorByIdReturnsExistingAuthor() {
        // ID 1 is valid and identifies an existing author.
        Author existing = author(1, BIRTH_DATE, "Moroccan");

        when(repository.findById(1L)).thenReturn(existing);

        Author actual = service.findAuthorById(1L);

        assertEquals(existing, actual);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0})
    void findAuthorByIdRejectsNonPositiveIds(long id) {
        // Zero and negative IDs are invalid.
        assertThrows(
                IllegalArgumentException.class,
                () -> service.findAuthorById(id));

        verify(repository, never()).findById(id);
    }

    @Test
    void findAuthorByIdRejectsUnknownAuthor() {
        // A positive ID can still refer to an author that does not exist.
        when(repository.findById(99L)).thenReturn(null);

        assertThrows(
                NoSuchElementException.class,
                () -> service.findAuthorById(99L));
    }

    @Test
    void addAuthorPropagatesRepositoryFailure() {
        // Simulate a storage failure and check that it reaches the caller.
        when(repository.addIfNameAbsent(
                "Ahmed Hassan", null, null))
                .thenThrow(new IllegalStateException(
                        "Database unavailable"));

        assertThrows(
                IllegalStateException.class,
                () -> service.addAuthor(
                        "Ahmed Hassan", null, null));
    }

    // Build sample authors shared by the tests.
    private static Author author(
            long id,
            LocalDate birthDate,
            String nationality) {

        return new Author.Builder()
                .id(id)
                .name("Ahmed Hassan")
                .birthDate(birthDate)
                .nationality(nationality)
                .build();
    }
}
