package com.bookstore.order.api;

import java.io.IOException;

import com.bookstore.order.client.PaymentResult;
import com.bookstore.order.payment.SimulatedPaymentService;
import com.google.gson.Gson;

public class PaymentHandler extends JsonHandler {
    private record PaymentRequest(Long orderId, Long amountInCentimes) { }
    private record PaymentResponse(long orderId, String status, String reference) { }

    private static final String PATH = "/internal/payments";

    private final SimulatedPaymentService payments;

    public PaymentHandler(SimulatedPaymentService payments, Gson gson) {
        super(gson);
        this.payments = payments;
    }

    @Override
    protected void route(JsonExchange exchange) throws IOException {
        if (!PATH.equals(exchange.path()))
            throw new RouteNotFoundException();
        requireMethod(exchange, "POST");
        PaymentRequest request = exchange.read(PaymentRequest.class);
        if (request.orderId() == null || request.amountInCentimes() == null)
            throw new IllegalArgumentException("orderId and amountInCentimes are required.");
        PaymentResult result = payments.pay(request.orderId(), request.amountInCentimes());
        exchange.send(200, new PaymentResponse(request.orderId(), result.status().name(), result.reference()));
    }
}
