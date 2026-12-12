package com.bookstore.catalog.api;

import com.bookstore.catalog.model.Book;

public record BookResponse(
        long id, String title, long authorId, String authorName,
        long categoryId, String categoryName, long priceInCentimes,
        String coverReference) {

    public static BookResponse from(Book book) {
        return new BookResponse(
                book.getId(), book.getTitle(),
                book.getAuthor().getId(), book.getAuthor().getName(),
                book.getCategory().getId(), book.getCategory().getName(),
                book.getPriceInCentimes(), book.getCoverReference());
    }
}
