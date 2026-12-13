package com.bookstore.catalog.repository;

import com.bookstore.catalog.model.Author;

import java.time.LocalDate;
import java.util.List;

public interface AuthorRepository {

    // One outcome: created author, reused author, or matches for selection.
    record AddResult(
            Author createdAuthor,
            Author reusedAuthor,
            List<Author> matches) {
        public static AddResult created(Author author) {
            return new AddResult(author, null, List.of());
        }

        public static AddResult reused(Author author) {
            return new AddResult(null, author, List.of());
        }

        public static AddResult candidates(List<Author> authors) {
            return new AddResult(null, null, List.copyOf(authors));
        }
    }

    Author findById(long id);

    List<Author> findByName(String name);

    List<Author> findAll();

    // Both operations automatically reuse an author only if exactly one
    // matching record has the same details and no books. Multiple eligible
    // authors are returned as matches for selection.
    // Inputs are validated and normalized by AuthorService.
    AddResult addIfNameAbsent(
            String name,
            LocalDate birthDate,
            String nationality);

    // Called after the user confirms “Create a different person”.
    // The same reuse and selection rules apply.
    AddResult add(
            String name,
            LocalDate birthDate,
            String nationality);
}
