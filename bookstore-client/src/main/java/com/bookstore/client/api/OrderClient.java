package com.bookstore.client.api;

import java.io.IOException;
import java.util.List;

import com.bookstore.client.model.OrderResponse;

public interface OrderClient {
    OrderResponse checkout(String token) throws IOException, InterruptedException;
    List<OrderResponse> history(String token) throws IOException, InterruptedException;
    OrderResponse findOrder(long orderId, String token) throws IOException, InterruptedException;
    List<OrderResponse> allOrders(String token) throws IOException, InterruptedException;
}
