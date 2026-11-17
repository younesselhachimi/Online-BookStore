package com.bookstore.inventory.exception;

public class OutOfStockException extends RuntimeException {
    public OutOfStockException(String e) {
        super(e);
    }
}
