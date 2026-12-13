package com.bookstore.order.service;

import java.util.ArrayList;
import java.util.List;

import com.bookstore.order.client.InventoryClient;
import com.bookstore.order.client.ReservationStatus;
import com.bookstore.order.exception.ServiceUnavailableException;
import com.bookstore.order.model.OrderLine;

public class FakeInventoryClient implements InventoryClient {
    public ReservationStatus nextStatus = ReservationStatus.RESERVED;
    boolean reserveDown = false;
    boolean confirmDown = false;
    boolean releaseDown = false;
    final List<Long> reserved = new ArrayList<>();
    final List<Long> confirmed = new ArrayList<>();
    final List<Long> released = new ArrayList<>();
    List<OrderLine> lastLines = List.of();

    @Override
    public ReservationStatus reserve(long orderId, List<OrderLine> lines) {
        reserved.add(orderId);
        if (reserveDown)
            throw new ServiceUnavailableException("Inventory is unavailable.");
        lastLines = List.copyOf(lines);
        return nextStatus;
    }

    @Override
    public void confirm(long orderId) {
        if (confirmDown)
            throw new ServiceUnavailableException("Inventory is unavailable.");
        confirmed.add(orderId);
    }

    @Override
    public void release(long orderId) {
        if (releaseDown)
            throw new ServiceUnavailableException("Inventory is unavailable.");
        released.add(orderId);
    }
}
