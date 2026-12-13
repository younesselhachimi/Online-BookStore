package com.bookstore.order.api;

import java.io.IOException;

import com.bookstore.order.service.CartService;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

public class CartHandler implements HttpHandler {
    public CartHandler(CartService carts, Gson gson) {
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        throw new UnsupportedOperationException();
    }
}
