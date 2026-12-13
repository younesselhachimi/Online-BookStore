package com.bookstore.client.model;

public record CartLine(long bookId, String title, long unitPriceInCentimes, int quantity, boolean available) {

    public CartLine {
        if (bookId <= 0 || title == null || title.isBlank() || unitPriceInCentimes < 0 || quantity <= 0)
            throw new IllegalArgumentException("Invalid cart line");
    }

    public static CartLine of(CartItemResponse item, BookResponse book) {
        if (book == null)
            return new CartLine(item.bookId(), "Unavailable book #" + item.bookId(), 0, item.quantity(), false);
        if (book.id() != item.bookId())
            throw new IllegalArgumentException("Book " + book.id() + " does not match cart item " + item.bookId());
        return new CartLine(item.bookId(), book.title(), book.priceInCentimes(), item.quantity(), true);
    }

    public long lineTotalInCentimes() {
        return unitPriceInCentimes * quantity;
    }

    public String formattedUnitPrice() {
        return available ? MadAmount.format(unitPriceInCentimes) : "-";
    }

    public String formattedLineTotal() {
        return available ? MadAmount.format(lineTotalInCentimes()) : "-";
    }
}
