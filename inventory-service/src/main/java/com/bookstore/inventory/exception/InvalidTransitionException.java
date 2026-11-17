package com.bookstore.inventory.exception;

public class InvalidTransitionException extends RuntimeException {
    public InvalidTransitionException(String e) {
        super(e);
    }
}
