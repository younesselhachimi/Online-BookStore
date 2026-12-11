package com.bookstore.order.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Cart {
    private final long customerId;
    private final Map<Long, CartItem> items = new LinkedHashMap<>();

    public Cart(long customerId) {
        if (customerId <= 0)
            throw new IllegalArgumentException("Customer id must be positive.");
        this.customerId = customerId;
    }

    public void addItem(long bookId, int quantity) {
        CartItem added = new CartItem(bookId, quantity);
        items.merge(bookId, added,
                (old, extra) -> old.withQuantity(old.getQuantity() + extra.getQuantity()));
    }

    public void updateQuantity(long bookId, int quantity) {
        CartItem existing = items.get(bookId);
        if (existing == null)
            throw new IllegalArgumentException("Book " + bookId + " is not in the cart.");
        items.put(bookId, existing.withQuantity(quantity));
    }

    public void removeItem(long bookId) {
        if (items.remove(bookId) == null)
            throw new IllegalArgumentException("Book " + bookId + " is not in the cart.");
    }

    public List<CartItem> getItems() {
        return List.copyOf(items.values());
    }

    public boolean isEmpty() { return items.isEmpty(); }

    public long getCustomerId() { return customerId; }
}
