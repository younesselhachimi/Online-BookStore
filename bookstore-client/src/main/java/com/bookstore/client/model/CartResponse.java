package com.bookstore.client.model;

import java.util.List;

public record CartResponse(long customerId, List<CartItemResponse> items) {
    public CartResponse {
        if (customerId <= 0 || items == null || items.contains(null))
            throw new IllegalArgumentException("Invalid cart response");
        items = List.copyOf(items);
    }
}
