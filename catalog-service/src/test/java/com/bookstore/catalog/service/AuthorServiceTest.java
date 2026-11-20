package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorServiceTest {

    @Mock
    private AuthorRepository repository;

    private AuthorService service;

    @BeforeEach
    void setUp() {
        service = new AuthorService(repository);
    }

    @Test
    void createsAnAuthorWithoutOptionalDetailsWhenTheNameIsNew() {
        Author saved = new Author.Builder().id(12).name("Ahmed Hassan").build();
        when(repository.findByName("Ahmed Hassan")).thenReturn(List.of());
        when(repository.add("Ahmed Hassan", null, null, null)).thenReturn(saved);

        assertSame(saved, service.addAuthor(" Ahmed Hassan ", null, null, null));
    }

    @Test
    void rejectsAnExistingNameWithoutABirthPlace() {
        Author existing = new Author.Builder().id(12).name("Ahmed Hassan").build();
        when(repository.findByName("Ahmed Hassan")).thenReturn(List.of(existing));

        for (String placeOfBirth : new String[] {null, "", "   "}) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.addAuthor("Ahmed Hassan", null, null, placeOfBirth));
        }

        verify(repository, never()).add(any(), any(), any(), any());
    }

    @Test
    void createsAnotherAuthorWithTheSameNameWhenABirthPlaceIsProvided() {
        Author existing = new Author.Builder().id(12).name("Ahmed Hassan").build();
        Author saved = new Author.Builder().id(37).name("ahmed hassan").birthPlace("Rabat").build();
        when(repository.findByName("ahmed hassan")).thenReturn(List.of(existing));
        when(repository.add("ahmed hassan", null, null, "Rabat"))
                .thenReturn(saved);

        assertSame(saved, service.addAuthor(" ahmed hassan ", null, null,
                " Rabat "));
    }

    @Test
    void rejectsInvalidNamesBeforeAccessingStorage() {
        for (String name : new String[] {null, "", "   "}) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.addAuthor(name, null, null, "Rabat"));
        }

        verifyNoInteractions(repository);
    }

    @Test
    void returnsAllMatchingAuthorsForSelection() {
        List<Author> matches = List.of(
                new Author.Builder().id(12).name("Ahmed Hassan").birthPlace("Cairo").build(),
                new Author.Builder().id(37).name("Ahmed Hassan").birthPlace("Rabat").build());
        when(repository.findByName("Ahmed Hassan")).thenReturn(matches);

        assertSame(matches, service.findAuthorsByName(" Ahmed Hassan "));
    }
}
