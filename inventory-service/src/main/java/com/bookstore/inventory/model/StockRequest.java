package com.bookstore.inventory.model;

public class StockRequest {
    private final long bookId;
    private final int quantity;

    public StockRequest(long bookId, int quantity) {
        if (bookId <=0 )
            throw new IllegalArgumentException("bookId must be positive.");
        if (quantity <= 0)
            throw new IllegalArgumentException("atributes must be positive.");

        this.bookId = bookId;
        this.quantity = quantity;
    }

    public long getBookId() { return bookId; }
    public int getQuantity() { return quantity; }
}
