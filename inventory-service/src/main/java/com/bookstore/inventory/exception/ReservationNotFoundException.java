package com.bookstore.inventory.exception;

public class ReservationNotFoundException extends RuntimeException {
    public ReservationNotFoundException(String e) {
        super(e);
    }
}
