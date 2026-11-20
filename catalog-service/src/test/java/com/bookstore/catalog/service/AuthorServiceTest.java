package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorServiceTest {
    private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 1, 1);

    @Mock
    private AuthorRepository repository;
    private AuthorService service;

    @BeforeEach
    void setUp() {
        service = new AuthorService(repository);
    }

    @Test
    void createsAnAuthorWithoutOptionalDetailsWhenTheNameIsNew() {
        Author saved = author(12, null, null);
        when(repository.findByName("Ahmed Hassan")).thenReturn(List.of());
        when(repository.add("Ahmed Hassan", null, null)).thenReturn(saved);

        assertSame(saved, service.addAuthor(" Ahmed Hassan ", null, null));
    }

    @Test
    void rejectsAMatchingNameBirthDateAndNationality() {
        when(repository.findByName("ahmed hassan"))
                .thenReturn(List.of(author(12, BIRTH_DATE, " Moroccan ")));

        assertThrows(IllegalArgumentException.class,
                () -> service.addAuthor(" ahmed hassan ", BIRTH_DATE, " moroccan "));
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void checksEveryAuthorWithTheSameName() {
        when(repository.findByName("Ahmed Hassan")).thenReturn(List.of(
                author(12, BIRTH_DATE.minusYears(1), "Moroccan"),
                author(37, BIRTH_DATE, "Moroccan")));

        assertThrows(IllegalArgumentException.class,
                () -> service.addAuthor("Ahmed Hassan", BIRTH_DATE, "Moroccan"));
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void allowsTheSameNameWithADifferentBirthDate() {
        Author saved = author(37, BIRTH_DATE.plusYears(1), "Moroccan");
        when(repository.findByName("Ahmed Hassan"))
                .thenReturn(List.of(author(12, BIRTH_DATE, "Moroccan")));
        when(repository.add("Ahmed Hassan", saved.getBirthDate(), "Moroccan"))
                .thenReturn(saved);

        assertSame(saved, service.addAuthor("Ahmed Hassan", saved.getBirthDate(), "Moroccan"));
    }

    @Test
    void allowsTheSameNameAndBirthDateWithADifferentNationality() {
        Author saved = author(37, BIRTH_DATE, "Egyptian");
        when(repository.findByName("Ahmed Hassan"))
                .thenReturn(List.of(author(12, BIRTH_DATE, "Moroccan")));
        when(repository.add("Ahmed Hassan", BIRTH_DATE, "Egyptian")).thenReturn(saved);

        assertSame(saved, service.addAuthor("Ahmed Hassan", BIRTH_DATE, " Egyptian "));
    }

    @Test
    void requiresBirthDateFirstWhenTheNameExists() {
        when(repository.findByName("Ahmed Hassan"))
                .thenReturn(List.of(author(12, BIRTH_DATE, "Moroccan")));

        for (String nationality : new String[] {null, "Moroccan"}) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> service.addAuthor("Ahmed Hassan", null, nationality));
            assertEquals("An author with this name already exists. Enter the birth date.",
                    exception.getMessage());
        }
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void requiresNationalityAfterBirthDateWhenTheNameExists() {
        when(repository.findByName("Ahmed Hassan"))
                .thenReturn(List.of(author(12, BIRTH_DATE, "Moroccan")));
        for (String nationality : new String[] {null, "", "   "}) {
            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> service.addAuthor("Ahmed Hassan", BIRTH_DATE, nationality));
            assertEquals("An author with this name already exists. Enter the nationality.",
                    exception.getMessage());
        }
        verify(repository, never()).add(any(), any(), any());
    }

    @Test
    void allowsCreationWhenExistingAuthorDetailsAreUnknown() {
        Author saved = author(37, BIRTH_DATE, "Moroccan");
        when(repository.findByName("Ahmed Hassan"))
                .thenReturn(List.of(author(12, null, null)));
        when(repository.add("Ahmed Hassan", BIRTH_DATE, "Moroccan")).thenReturn(saved);

        assertSame(saved, service.addAuthor("Ahmed Hassan", BIRTH_DATE, "Moroccan"));
    }

    @Test
    void rejectsInvalidNamesBeforeAccessingStorage() {
        for (String name : new String[] {null, "", "   "}) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.addAuthor(name, null, null));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void returnsAllMatchingAuthorsForSelection() {
        List<Author> matches = List.of(
                author(12, BIRTH_DATE, "Moroccan"),
                author(37, BIRTH_DATE.plusYears(1), "Egyptian"));
        when(repository.findByName("Ahmed Hassan")).thenReturn(matches);

        assertSame(matches, service.findAuthorsByName(" Ahmed Hassan "));
    }

    private static Author author(long id, LocalDate birthDate, String nationality) {
        return new Author.Builder().id(id).name("Ahmed Hassan")
                .birthDate(birthDate).nationality(nationality).build();
    }
}
