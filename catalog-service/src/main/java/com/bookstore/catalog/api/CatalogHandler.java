package com.bookstore.catalog.api;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.exception.BookNotFoundException;
import com.bookstore.catalog.service.BookService;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CatalogHandler implements HttpHandler {

    private final BookService books;
    private final DatabaseConnection database;
    private final Gson gson;

    public CatalogHandler(BookService books, DatabaseConnection database, Gson gson) {
        this.books = books;
        this.database = database;
        this.gson = gson;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        CatalogErrors.beginRequest(exchange);
        try {
            String path = exchange.getRequestURI().getPath();
            boolean health = path.equals("/health");
            boolean listing = path.equals("/books");
            boolean detail = path.matches("/books/[^/]+");

            if (!health && !listing && !detail) {
                sendError(exchange, 404, "Route not found");
                return;
            }
            if (!exchange.getRequestMethod().equals("GET")) {
                exchange.getResponseHeaders().set("Allow", "GET");
                sendError(exchange, 405, "Method not allowed");
                return;
            }

            if (health) {
                checkHealth(exchange);
            } else if (listing) {
                listBooks(exchange);
            } else {
                findBook(exchange, path.substring("/books/".length()));
            }
        } catch (BookNotFoundException exception) {
            CatalogErrors.send(exchange, gson, 404, "BOOK_NOT_FOUND", exception.getMessage());
        } catch (RuntimeException exception) {
            CatalogErrors.failure(exchange, gson, exception, "Could not read the catalog");
        } finally {
            exchange.close();
        }
    }

    private void checkHealth(HttpExchange exchange) throws IOException {
        try (Connection connection = database.getConnection()) {
            // Finish the database check before sending a successful response.
        } catch (SQLException exception) {
            CatalogErrors.log(exchange, exception);
            sendError(exchange, 503, "Catalog is temporarily unavailable");
            return;
        }
        exchange.sendResponseHeaders(200, -1);
    }

    private void listBooks(HttpExchange exchange) throws IOException {
        Map<String, String> filters;
        Long authorId;
        Long categoryId;
        try {
            filters = parseFilters(exchange.getRequestURI().getRawQuery());
            authorId = optionalId(filters.get("authorId"), "authorId");
            categoryId = optionalId(filters.get("categoryId"), "categoryId");
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, exception.getMessage());
            return;
        }

        List<BookResponse> response = books
                .searchBooks(filters.get("title"), authorId, categoryId)
                .stream().map(BookResponse::from).toList();
        sendJson(exchange, 200, response);
    }

    private void findBook(HttpExchange exchange, String value) throws IOException {
        long id;
        try {
            id = positiveId(value, "Book ID");
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, exception.getMessage());
            return;
        }
        sendJson(exchange, 200, BookResponse.from(books.findBookById(id)));
    }

    private static Map<String, String> parseFilters(String rawQuery) {
        Map<String, String> filters = new HashMap<>();
        Set<String> allowed = Set.of("title", "authorId", "categoryId");
        if (rawQuery == null || rawQuery.isEmpty()) {
            return filters;
        }
        for (String parameter : rawQuery.split("&", -1)) {
            String[] pair = parameter.split("=", 2);
            String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
            String value = pair.length == 2
                    ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
            if (value.indexOf('\0') >= 0) {
                throw new IllegalArgumentException(key + " contains an invalid character");
            }
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException("Unknown query parameter " + key);
            }
            if (filters.putIfAbsent(key, value) != null) {
                throw new IllegalArgumentException("Repeated query parameter " + key);
            }
        }
        return filters;
    }

    private static Long optionalId(String value, String field) {
        return value == null ? null : positiveId(value, field);
    }

    private static long positiveId(String value, String field) {
        long id;
        try {
            id = Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(field + " must be a positive integer");
        }
        if (id <= 0) {
            throw new IllegalArgumentException(field + " must be a positive integer");
        }
        return id;
    }

    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        CatalogErrors.send(exchange, gson, status, message);
    }

    private void sendJson(HttpExchange exchange, int status, Object response) throws IOException {
        byte[] body = gson.toJson(response).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
