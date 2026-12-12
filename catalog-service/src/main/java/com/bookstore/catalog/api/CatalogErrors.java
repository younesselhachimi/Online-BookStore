package com.bookstore.catalog.api;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.UUID;

public final class CatalogErrors {

    private static final String HEADER = "X-Correlation-Id";

    private CatalogErrors() {
    }

    public static void beginRequest(HttpExchange exchange) {
        String supplied = exchange.getRequestHeaders().getFirst(HEADER);
        String id = supplied != null && supplied.matches("[A-Za-z0-9._-]{1,128}")
                ? supplied : UUID.randomUUID().toString();
        exchange.getResponseHeaders().set(HEADER, id);
    }

    public static void send(HttpExchange exchange, Gson gson, int status, String message)
            throws IOException {
        String code = switch (status) {
            case 400 -> "INVALID_INPUT";
            case 403 -> "FORBIDDEN";
            case 404 -> "ROUTE_NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            case 503 -> "SERVICE_UNAVAILABLE";
            default -> "INTERNAL_ERROR";
        };
        send(exchange, gson, status, code, message);
    }

    public static void send(HttpExchange exchange, Gson gson, int status, String code,
                            String message) throws IOException {
        ErrorResponse response = new ErrorResponse(code, message,
                exchange.getResponseHeaders().getFirst(HEADER));
        byte[] body = gson.toJson(response).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    public static void failure(HttpExchange exchange, Gson gson, RuntimeException exception,
                               String message) throws IOException {
        log(exchange, exception);
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException) {
                send(exchange, gson, 503, "Catalog is temporarily unavailable");
                return;
            }
        }
        send(exchange, gson, 500, message);
    }

    public static void log(HttpExchange exchange, Exception exception) {
        System.err.println("Catalog request " + exchange.getResponseHeaders().getFirst(HEADER)
                + " failed");
        exception.printStackTrace(System.err);
    }
}
