package com.bookstore.order.model;

public class OrderLine {
    private final long bookId;
    private final String title;
    private final long unitPriceInCentimes;
    private final int quantity;

    public OrderLine(long bookId, String title, long unitPriceInCentimes, int quantity) {
        if (bookId <= 0)
            throw new IllegalArgumentException("Book id must be positive.");
        if (title == null || title.isBlank())
            throw new IllegalArgumentException("Title is required.");
        if (unitPriceInCentimes < 0)
            throw new IllegalArgumentException("Price cannot be negative.");
        if (quantity <= 0)
            throw new IllegalArgumentException("Quantity must be positive.");
        this.bookId = bookId;
        this.title = title;
        this.unitPriceInCentimes = unitPriceInCentimes;
        this.quantity = quantity;
    }

    public long getBookId() { return bookId; }
    public String getTitle() { return title; }
    public long getUnitPriceInCentimes() { return unitPriceInCentimes; }
    public int getQuantity() { return quantity; }

    public long totalInCentimes() {
        return unitPriceInCentimes * quantity;
    }
}
