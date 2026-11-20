package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;

import java.time.LocalDate;
import java.util.List;

public class AuthorService {

    private final AuthorRepository authorRepository;

    public AuthorService(AuthorRepository authorRepository) {
        this.authorRepository = authorRepository;
    }

    public List<Author> listAuthors() {
        return authorRepository.findAll();
    }

    public List<Author> findAuthorsByName(String name) {
        return authorRepository.findByName(requireName(name));
    }

    public Author addAuthor(String name, LocalDate birthDate, String nationality,
                            String birthPlace) {
        String validName = requireName(name);
        String placeOfBirth = birthPlace == null || birthPlace.isBlank()
                ? null : birthPlace.strip();

        if (!authorRepository.findByName(validName).isEmpty() && placeOfBirth == null) {
            throw new IllegalArgumentException(
                    "An author with this name already exists. "
                    + "Provide a birthplace to help distinguish the new author.");
        }

        return authorRepository.add(validName, birthDate, nationality, placeOfBirth);
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Author name must not be blank");
        }
        return name.strip();
    }
}
