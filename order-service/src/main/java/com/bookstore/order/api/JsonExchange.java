package com.bookstore.order.api;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.bookstore.order.model.AuthenticatedUser;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;

final class JsonExchange {
    private static final String CORRELATION = "X-Correlation-Id";

    private final HttpExchange exchange;
    private final Gson gson;
    private final String correlationId;

    JsonExchange(HttpExchange exchange, Gson gson) {
        this.exchange = exchange;
        this.gson = gson;
        String supplied = exchange.getRequestHeaders().getFirst(CORRELATION);
        this.correlationId = supplied == null || supplied.isBlank() ? UUID.randomUUID().toString() : supplied;
    }

    String method() {
        return exchange.getRequestMethod();
    }

    String path() {
        return exchange.getRequestURI().getPath();
    }

    String correlationId() {
        return correlationId;
    }

    AuthenticatedUser user() {
        return IdentityHeaders.read(exchange.getRequestHeaders());
    }

    <T> T read(Class<T> type) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        T value = gson.fromJson(body, type);
        if (value == null)
            throw new IllegalArgumentException("A JSON body is required.");
        return value;
    }

    void header(String name, String value) {
        exchange.getResponseHeaders().set(name, value);
    }

    void send(int status, Object body) throws IOException {
        byte[] bytes = gson.toJson(body).getBytes(StandardCharsets.UTF_8);
        header("Content-Type", "application/json");
        header(CORRELATION, correlationId);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
