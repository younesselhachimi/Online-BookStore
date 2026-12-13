package com.bookstore.order.api;

import java.io.IOException;

import com.bookstore.order.payment.SimulatedPaymentService;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

public class PaymentHandler implements HttpHandler {
    public PaymentHandler(SimulatedPaymentService payments, Gson gson) {
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        throw new UnsupportedOperationException();
    }
}
