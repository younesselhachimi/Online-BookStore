package com.bookstore.order.api;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.bookstore.order.client.PaymentResult;
import com.bookstore.order.payment.SimulatedPaymentService;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

public class PaymentHandler implements HttpHandler {
    private record PaymentRequest(Long orderId, Long amountInCentimes) { }
    private record PaymentResponse(long orderId, String status, String reference) { }

    private static final String PATH = "/internal/payments";
    private static final String CORRELATION = "X-Correlation-Id";

    private final SimulatedPaymentService payments;
    private final Gson gson;

    public PaymentHandler(SimulatedPaymentService payments, Gson gson) {
        this.payments = payments;
        this.gson = gson;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String correlationId = correlationId(exchange);
        try {
            if (!PATH.equals(exchange.getRequestURI().getPath())) {
                send(exchange, 404, new ErrorResponse("NOT_FOUND", "No such route.", correlationId), correlationId);
                return;
            }
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "POST");
                send(exchange, 405, new ErrorResponse("METHOD_NOT_ALLOWED", "Use POST.", correlationId), correlationId);
                return;
            }
            PaymentRequest request = read(exchange);
            PaymentResult result = payments.pay(request.orderId(), request.amountInCentimes());
            send(exchange, 200, new PaymentResponse(request.orderId(), result.status().name(), result.reference()),
                    correlationId);
        } catch (JsonParseException | IllegalArgumentException e) {
            send(exchange, 400, new ErrorResponse("INVALID_INPUT", e.getMessage(), correlationId), correlationId);
        } catch (RuntimeException e) {
            send(exchange, 500, new ErrorResponse("INTERNAL_ERROR", "Payment failed.", correlationId), correlationId);
        }
    }

    private PaymentRequest read(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        PaymentRequest request = gson.fromJson(body, PaymentRequest.class);
        if (request == null || request.orderId() == null || request.amountInCentimes() == null)
            throw new IllegalArgumentException("orderId and amountInCentimes are required.");
        return request;
    }

    private String correlationId(HttpExchange exchange) {
        String supplied = exchange.getRequestHeaders().getFirst(CORRELATION);
        return supplied == null || supplied.isBlank() ? UUID.randomUUID().toString() : supplied;
    }

    private void send(HttpExchange exchange, int status, Object body, String correlationId) throws IOException {
        byte[] bytes = gson.toJson(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set(CORRELATION, correlationId);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
