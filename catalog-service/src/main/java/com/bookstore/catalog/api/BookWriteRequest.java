package com.bookstore.catalog.api;

public record BookWriteRequest(
        String title, Long authorId, Long categoryId,
        Long priceInCentimes, String coverReference) {

    public void validate() {
        if (title == null || title.replaceAll("(?U)\\s+", " ").strip().isEmpty()) {
            throw new IllegalArgumentException("Book title must not be blank");
        }
        if (title.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Book title contains an invalid character");
        }
        if (authorId == null || authorId <= 0) {
            throw new IllegalArgumentException("authorId must be positive");
        }
        if (categoryId == null || categoryId <= 0) {
            throw new IllegalArgumentException("categoryId must be positive");
        }
        if (priceInCentimes == null || priceInCentimes < 0) {
            throw new IllegalArgumentException("priceInCentimes must be zero or greater");
        }
        if (coverReference != null && coverReference.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("coverReference contains an invalid character");
        }
    }
}
