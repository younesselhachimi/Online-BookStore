package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.repository.AuthorRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

public class AuthorService {

    private final AuthorRepository authorRepository;

    public AuthorService(AuthorRepository authorRepository) {
        this.authorRepository = authorRepository;
    }

    // One outcome: created author, reused author, or matches for selection.
    public record CreationResult(
            Author createdAuthor,
            Author reusedAuthor,
            List<Author> matches) {
    }

    public List<Author> listAuthors() {
        return authorRepository.findAll();
    }

    public List<Author> findAuthorsByName(String name) {
        return authorRepository.findByName(requireName(name));
    }

    public Author findAuthorById(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException(
                    "Author ID must be positive");
        }

        Author author = authorRepository.findById(id);

        if (author == null) {
            throw new NoSuchElementException(
                    "Author not found: " + id);
        }

        return author;
    }

    // First attempt: creates, reuses, or returns matches for the user's decision.
    public CreationResult addAuthor(
            String name,
            LocalDate birthDate,
            String nationality) {

        String validName = requireName(name);
        validateBirthDate(birthDate);

        AuthorRepository.AddResult result =
                authorRepository.addIfNameAbsent(
                        validName,
                        birthDate,
                        optionalText(nationality));

        return toCreationResult(result);
    }

    // Called after the user confirms "Create a different person".
    // The repository can still reuse one eligible author or return multiple candidates.
    public CreationResult createDifferentPerson(
            String name,
            LocalDate birthDate,
            String nationality) {

        String validName = requireName(name);
        validateBirthDate(birthDate);

        AuthorRepository.AddResult result =
                authorRepository.add(
                        validName,
                        birthDate,
                        optionalText(nationality));

        return toCreationResult(result);
    }

    private static CreationResult toCreationResult(
            AuthorRepository.AddResult result) {

        return new CreationResult(
                result.createdAuthor(),
                result.reusedAuthor(),
                result.matches());
    }

    private static String requireName(String name) {
        if (name == null) {
            throw new IllegalArgumentException(
                    "Author name must not be blank");
        }

        String normalizedName = name.replaceAll("(?U)\\s+", " ").strip();
        if (normalizedName.isEmpty()) {
            throw new IllegalArgumentException(
                    "Author name must not be blank");
        }

        return normalizedName;
    }

    private static void validateBirthDate(LocalDate birthDate) {
        if (birthDate != null && birthDate.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Birth date cannot be in the future.");
        }
    }

    private static String optionalText(String value) {
        return value == null || value.isBlank()
                ? null
                : value.strip();
    }
}
