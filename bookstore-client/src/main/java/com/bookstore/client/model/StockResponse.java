package com.bookstore.client.model;

public record StockResponse(long bookId, int onHand, int available) {
    public StockResponse {
        if (bookId <= 0 || onHand < 0 || available < 0 || available > onHand)
            throw new IllegalArgumentException("Invalid stock response");
    }
}
