package com.bookstore.inventory.api;

import java.util.List;

public record ReservationRequest(long orderId, List<Item> items) {
    public record Item (long bookId, int quantity) { }
}
