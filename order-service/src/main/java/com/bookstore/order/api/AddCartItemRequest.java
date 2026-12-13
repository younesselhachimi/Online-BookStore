package com.bookstore.order.api;

record AddCartItemRequest(Long bookId, Integer quantity) {

    void validate() {
        if (bookId == null || quantity == null)
            throw new IllegalArgumentException("bookId and quantity are required.");
        if (bookId <= 0)
            throw new IllegalArgumentException("Book id must be positive.");
        if (quantity <= 0)
            throw new IllegalArgumentException("Quantity must be positive.");
    }
}
