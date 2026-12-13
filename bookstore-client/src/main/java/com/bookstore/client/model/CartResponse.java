package com.bookstore.client.model;

import java.util.List;
import java.util.Objects;

public record CartResponse(long customerId, List<CartItemResponse> items) {
    public CartResponse {
        if (customerId <= 0 || items == null || items.stream().anyMatch(Objects::isNull))
            throw new IllegalArgumentException("Invalid cart response");
        items = List.copyOf(items);
    }
}
