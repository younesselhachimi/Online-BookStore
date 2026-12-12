package com.bookstore.order.model;

public record AuthenticatedUser(long userId, boolean admin) {

    public AuthenticatedUser {
        if (userId <= 0)
            throw new IllegalArgumentException("User id must be positive.");
    }
}
