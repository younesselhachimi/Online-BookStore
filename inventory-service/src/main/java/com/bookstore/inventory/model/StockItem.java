package com.bookstore.inventory.model;

public class StockItem {
    private final long bookId;
    private final int onHand;
    private final int held;

    public StockItem(long bookId, int onHand, int held) {
        if (bookId <=0 )
            throw new IllegalArgumentException("bookId must be positive.");
        if (onHand < 0 || held < 0)
                throw new IllegalArgumentException("Atributes must be positive.");
        if (onHand < held )
                throw new IllegalArgumentException("held items couldnt exceed onHand.");

        this.bookId = bookId;
        this.onHand = onHand;
        this.held   = held;
    }

    public long getBookId() { return bookId; }
    public int getOnHand() { return onHand; }
    public int getHeld() { return held; }

    public int available() { return onHand - held; }
}
