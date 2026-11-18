package com.bookstore.inventory.exception;

public class DuplicateReservationException extends RuntimeException {
    public DuplicateReservationException(String e) {
        super(e);
    } 
}
