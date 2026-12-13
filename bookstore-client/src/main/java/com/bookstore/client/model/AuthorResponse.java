package com.bookstore.client.model;

public record AuthorResponse(long id, String name, String birthDate, String nationality) {
    public AuthorResponse {
        if (id <= 0 || name == null || name.isBlank()) throw new IllegalArgumentException("Invalid author response");
    }

    @Override public String toString() {
        return name + " — ID " + id + " — Born: " + (birthDate == null ? "Unknown" : birthDate)
                + " — " + (nationality == null ? "Unknown" : nationality);
    }
}
