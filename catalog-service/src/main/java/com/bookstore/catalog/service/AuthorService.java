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

    public Author addAuthor(String name, LocalDate birthDate, String nationality) {
        String validName = requireName(name);
        String validNationality = nationality == null || nationality.isBlank()
                ? null : nationality.strip();

        List<Author> matches = authorRepository.findByName(validName);
        if (!matches.isEmpty()) {
            if (birthDate == null) {
                throw new IllegalArgumentException(
                        "An author with this name already exists. Enter the birth date.");
            }
            if (validNationality == null) {
                throw new IllegalArgumentException(
                        "An author with this name already exists. Enter the nationality.");
            }
        }

        for (Author existing : matches) {
            if (birthDate != null && birthDate.equals(existing.getBirthDate())
                    && validNationality != null
                    && existing.getNationality() != null
                    && validNationality.equalsIgnoreCase(existing.getNationality().strip())) {
                throw new IllegalArgumentException(
                        "An author with this name, birth date, and nationality already exists.");
            }
        }

        return authorRepository.add(validName, birthDate, validNationality);
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Author name must not be blank");
        }
        return name.strip();
    }
}
