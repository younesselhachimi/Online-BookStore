package com.bookstore.client.model;

import java.math.BigDecimal;

public record BookResponse(long id, String title, long authorId, String authorName,
                           long categoryId, String categoryName, long priceInCentimes,
                           String coverReference) {
    public BookResponse {
        if (id <= 0 || authorId <= 0 || categoryId <= 0 || title == null || title.isBlank()
                || authorName == null || authorName.isBlank() || categoryName == null
                || categoryName.isBlank() || priceInCentimes < 0) {
            throw new IllegalArgumentException("Invalid book response");
        }
    }

    public String formattedPrice() {
        return BigDecimal.valueOf(priceInCentimes, 2).toPlainString();
    }
}
