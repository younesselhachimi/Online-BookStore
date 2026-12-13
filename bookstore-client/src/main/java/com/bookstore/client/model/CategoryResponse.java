package com.bookstore.client.model;

public record CategoryResponse(long id, String name) {
    public CategoryResponse {
        if (id <= 0 || name == null || name.isBlank()) throw new IllegalArgumentException("Invalid category response");
    }

    @Override public String toString() { return name + " — ID " + id; }
}
