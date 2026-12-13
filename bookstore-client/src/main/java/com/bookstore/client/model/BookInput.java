package com.bookstore.client.model;

public record BookInput(String title, long authorId, long categoryId, long priceInCentimes, String coverReference) {
    public BookInput {
        if (title == null) throw new IllegalArgumentException("Title is required");
        title = title.replaceAll("(?U)\\s+", " ").strip();
        if (title.isEmpty() || title.indexOf('\0') >= 0) throw new IllegalArgumentException("Enter a valid book title");
        if (authorId <= 0 || categoryId <= 0) throw new IllegalArgumentException("Select an author and a category");
        if (priceInCentimes < 0) throw new IllegalArgumentException("Price must not be negative");
        if (coverReference != null) {
            coverReference = coverReference.strip();
            if (coverReference.indexOf('\0') >= 0) throw new IllegalArgumentException("Invalid cover reference");
            if (coverReference.isEmpty()) coverReference = null;
        }
    }
}
