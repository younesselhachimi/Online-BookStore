package com.bookstore.client.model;

import java.time.LocalDate;

public record AuthorInput(String name, String birthDate, String nationality, boolean differentPerson) {
    public AuthorInput {
        if (name == null || name.isBlank() || name.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Enter an author name");
        }
        name = name.strip();
        if (birthDate != null && LocalDate.parse(birthDate).isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Birth date cannot be in the future");
        }
        if (nationality != null && nationality.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Invalid nationality");
        }
        nationality = nationality == null || nationality.isBlank() ? null : nationality.strip();
    }

    public AuthorInput asDifferentPerson() { return new AuthorInput(name, birthDate, nationality, true); }
}
