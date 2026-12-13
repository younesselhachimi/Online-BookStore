package com.bookstore.order.api;

record UpdateQuantityRequest(Integer quantity) {

    void validate() {
        if (quantity == null)
            throw new IllegalArgumentException("quantity is required.");
        if (quantity <= 0)
            throw new IllegalArgumentException("Quantity must be positive.");
    }
}
