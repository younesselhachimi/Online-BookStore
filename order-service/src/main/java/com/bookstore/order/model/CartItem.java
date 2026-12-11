package com.bookstore.order.model;

public class CartItem {
    private final long bookId;
    private final int quantity;

    public CartItem(long bookId, int quantity) {
        if (bookId <= 0)
            throw new IllegalArgumentException("Book id must be positive.");
        if (quantity <= 0)
            throw new IllegalArgumentException("Quantity must be positive.");
        this.bookId = bookId;
        this.quantity = quantity;
    }

    public long getBookId() { return bookId; }
    public int getQuantity() { return quantity; }

    public CartItem withQuantity(int newQuantity) {
        return new CartItem(bookId, newQuantity);
    }
}
