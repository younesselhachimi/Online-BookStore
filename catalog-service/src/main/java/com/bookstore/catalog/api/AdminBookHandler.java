package com.bookstore.catalog.api;

import com.bookstore.catalog.exception.BookNotFoundException;
import com.bookstore.catalog.model.Book;
import com.bookstore.catalog.service.BookService;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.MalformedJsonException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public class AdminBookHandler implements HttpHandler {

    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "title", "authorId", "categoryId", "priceInCentimes", "coverReference");

    private final BookService books;
    private final Gson gson;

    public AdminBookHandler(BookService books, Gson gson) {
        this.books = books;
        this.gson = gson;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        CatalogErrors.beginRequest(exchange);
        try {
            String path = exchange.getRequestURI().getPath();
            boolean creating = path.equals("/admin/books");
            boolean editing = path.matches("/admin/books/[^/]+");
            if (!creating && !editing) {
                sendError(exchange, 404, "Route not found");
                return;
            }
            String allowedMethod = creating ? "POST" : "PUT";
            if (!exchange.getRequestMethod().equals(allowedMethod)) {
                exchange.getResponseHeaders().set("Allow", allowedMethod);
                sendError(exchange, 405, "Method not allowed");
                return;
            }
            // Local convention shared with Inventory. Deployment requires trusted Gateway identity.
            if (!"ADMIN".equals(exchange.getRequestHeaders().getFirst("X-User-Role"))) {
                sendError(exchange, 403, "Admin role required");
                return;
            }
            String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            if (contentType == null || !contentType.split(";", 2)[0].strip()
                    .equalsIgnoreCase("application/json")) {
                sendError(exchange, 415, "Content-Type must be application/json");
                return;
            }
            saveBook(exchange, creating, path);
        } catch (BookNotFoundException exception) {
            CatalogErrors.send(exchange, gson, 404, "BOOK_NOT_FOUND", exception.getMessage());
        } catch (RuntimeException exception) {
            CatalogErrors.failure(exchange, gson, exception, "Could not save the book");
        } finally {
            exchange.close();
        }
    }

    private void saveBook(HttpExchange exchange, boolean creating, String path) throws IOException {
        BookWriteRequest request;
        long id = 0;
        try {
            if (!creating) {
                id = parseBookId(path.substring("/admin/books/".length()));
            }
            request = readRequest(exchange);
            request.validate();
        } catch (IllegalArgumentException | JsonParseException exception) {
            sendError(exchange, 400, "Invalid book request");
            return;
        }

        Book saved;
        try {
            if (creating) {
                saved = books.addBook(request.title(), request.authorId(), request.categoryId(),
                        request.priceInCentimes(), request.coverReference());
            } else {
                saved = books.editBook(id, request.title(), request.authorId(), request.categoryId(),
                        request.priceInCentimes(), request.coverReference());
            }
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, exception.getMessage());
            return;
        }
        if (creating) {
            exchange.getResponseHeaders().set("Location", "/books/" + saved.getId());
        }
        sendJson(exchange, creating ? 201 : 200, BookResponse.from(saved));
    }

    private BookWriteRequest readRequest(HttpExchange exchange) throws IOException {
        try (JsonReader reader = gson.newJsonReader(
                new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8))) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                throw new IllegalArgumentException("Expected a JSON object");
            }
            JsonObject object = new JsonObject();
            reader.beginObject();
            while (reader.hasNext()) {
                String field = reader.nextName();
                if (!ALLOWED_FIELDS.contains(field)) {
                    throw new IllegalArgumentException("Unknown field " + field);
                }
                if (object.has(field)) {
                    throw new IllegalArgumentException("Duplicate field " + field);
                }
                JsonElement value = gson.fromJson(reader, JsonElement.class);
                object.add(field, value);
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Unexpected trailing content");
            }
            requireInteger(object, "authorId");
            requireInteger(object, "categoryId");
            requireInteger(object, "priceInCentimes");
            requireString(object, "title");
            requireString(object, "coverReference");
            return gson.fromJson(object, BookWriteRequest.class);
        } catch (MalformedJsonException | EOFException exception) {
            throw new IllegalArgumentException("Malformed JSON", exception);
        }
    }

    private static void requireInteger(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value == null || value.isJsonNull()) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                || !value.getAsString().matches("-?[0-9]+")) {
            throw new IllegalArgumentException(field + " must be a whole number");
        }
        try {
            Long.parseLong(value.getAsString());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(field + " is outside the long range");
        }
    }

    private static void requireString(JsonObject object, String field) {
        JsonElement value = object.get(field);
        if (value != null && !value.isJsonNull() && (!value.isJsonPrimitive()
                || !value.getAsJsonPrimitive().isString())) {
            throw new IllegalArgumentException(field + " must be a string");
        }
    }

    private static long parseBookId(String value) {
        long id = Long.parseLong(value);
        if (id <= 0) {
            throw new IllegalArgumentException("Invalid book ID");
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
