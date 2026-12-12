package com.bookstore.catalog.api;

import com.bookstore.catalog.model.Author;

public record AuthorResponse(long id, String name, String birthDate, String nationality) {

    public static AuthorResponse from(Author author) {
        String birthDate = author.getBirthDate() == null ? null : author.getBirthDate().toString();
        return new AuthorResponse(author.getId(), author.getName(), birthDate, author.getNationality());
    }
}
