package com.bookstore.order.api;

import java.util.List;

import com.bookstore.order.model.Cart;

record CartResponse(long customerId, List<Item> items) {
    record Item(long bookId, int quantity) { }

    static CartResponse from(Cart cart) {
        List<Item> items = cart.getItems().stream()
                .map(item -> new Item(item.getBookId(), item.getQuantity()))
                .toList();
        return new CartResponse(cart.getCustomerId(), items);
    }
}
