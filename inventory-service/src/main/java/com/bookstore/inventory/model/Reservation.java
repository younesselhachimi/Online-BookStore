package com.bookstore.inventory.model;

import java.util.List;

import com.bookstore.inventory.exception.InvalidTransitionException;

public class Reservation {
    public  enum Status { HELD, CONFIRMED, RELEASED }
    private final long orderId;
    private final List<StockRequest> items;
    private Status status;

    public Reservation (long orderId, List<StockRequest> items) {
        if (orderId <= 0)
            throw new IllegalArgumentException("orderId must be a positive attribute.");
        if (items == null || items.isEmpty())
            throw new IllegalArgumentException("The list of items cannot be empty or null.");

        this.orderId = orderId;
        this.items = List.copyOf(items);
        this.status = Status.HELD;
    }

    public long getOrderId() { return orderId; }
    public Status getStatus() { return status; }
    public List<StockRequest> getItems() { return items; }

    public Reservation confirm() {
        if (status != Status.HELD)
            throw new InvalidTransitionException("Cannot confire a reservation that is not held.");

        status = Status.CONFIRMED;
        return this;
    }

    public Reservation release() {
        if (status != Status.HELD)
            throw new InvalidTransitionException("Cannot confire a reservation that is not held.");

        status = Status.RELEASED;
        return this;
    }
}
