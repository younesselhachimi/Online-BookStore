package com.bookstore.order.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

import com.bookstore.order.model.OrderLine;

public class HttpInventoryClient implements InventoryClient {
    public HttpInventoryClient(HttpClient http, String baseUrl, Duration timeout) {
    }

    @Override
    public ReservationStatus reserve(long orderId, List<OrderLine> lines) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void confirm(long orderId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void release(long orderId) {
        throw new UnsupportedOperationException();
    }
}
