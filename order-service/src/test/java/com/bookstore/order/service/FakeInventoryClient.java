package com.bookstore.order.service;

import java.util.ArrayList;
import java.util.List;

import com.bookstore.order.client.InventoryClient;
import com.bookstore.order.client.ReservationStatus;
import com.bookstore.order.model.OrderLine;

class FakeInventoryClient implements InventoryClient {
    ReservationStatus nextStatus = ReservationStatus.RESERVED;
    final List<Long> reserved = new ArrayList<>();
    final List<Long> confirmed = new ArrayList<>();
    final List<Long> released = new ArrayList<>();
    List<OrderLine> lastLines = List.of();

    @Override
    public ReservationStatus reserve(long orderId, List<OrderLine> lines) {
        reserved.add(orderId);
        lastLines = List.copyOf(lines);
        return nextStatus;
    }

    @Override
    public void confirm(long orderId) {
        confirmed.add(orderId);
    }

    @Override
    public void release(long orderId) {
        released.add(orderId);
    }
}
