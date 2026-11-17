package com.bookstore.inventory.exception;

public class StockNotFoundException extends RuntimeException{
    public StockNotFoundException(String e) {
        super(e);
    }
}
