package com.bookstore.catalog.model;

public final class Category {

    private final long id;
    private String name;

    public Category(long id, String name) {
        this.id = id;
        this.name = requireValidName(name);
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void rename(String name) {
        this.name = requireValidName(name);
    }

    private static String requireValidName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name must not be blank");
        }
        return name;
    }
}