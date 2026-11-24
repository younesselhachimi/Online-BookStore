package com.bookstore.inventory.exception;

public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String e) {
        super(e);
    }
}
