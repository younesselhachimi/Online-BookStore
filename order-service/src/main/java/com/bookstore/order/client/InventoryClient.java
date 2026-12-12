package com.bookstore.order.client;

import java.util.List;

import com.bookstore.order.model.OrderLine;

public interface InventoryClient {
    ReservationStatus reserve(long orderId, List<OrderLine> lines);

    void confirm(long orderId);

    void release(long orderId);
}
