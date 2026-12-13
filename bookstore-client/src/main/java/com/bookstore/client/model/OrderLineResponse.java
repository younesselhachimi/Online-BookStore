package com.bookstore.client.model;

public record OrderLineResponse(long bookId, String title, long unitPriceInCentimes, int quantity) {
    public OrderLineResponse {
        if (bookId <= 0 || title == null || title.isBlank() || unitPriceInCentimes < 0 || quantity <= 0)
            throw new IllegalArgumentException("Invalid order line");
    }

    public long totalInCentimes() {
        return unitPriceInCentimes * quantity;
    }
}
