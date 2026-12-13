package com.bookstore.client.model;

public record CartItemResponse(long bookId, int quantity) {
    public CartItemResponse {
        if (bookId <= 0 || quantity <= 0)
            throw new IllegalArgumentException("Invalid cart item");
    }
}
