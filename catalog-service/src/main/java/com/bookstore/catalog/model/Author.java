package com.bookstore.catalog.model;

public final class Author {

    private final long id;
    private final String name;

    public Author(long id, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Author name must not be blank");
        }

        this.id = id;
        this.name = name;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}