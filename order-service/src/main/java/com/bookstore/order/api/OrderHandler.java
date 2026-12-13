package com.bookstore.order.api;

import java.io.IOException;

import com.bookstore.order.service.CheckoutService;
import com.bookstore.order.service.OrderQueryService;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

public class OrderHandler implements HttpHandler {
    public OrderHandler(CheckoutService checkout, OrderQueryService queries, Gson gson) {
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        throw new UnsupportedOperationException();
    }
}
