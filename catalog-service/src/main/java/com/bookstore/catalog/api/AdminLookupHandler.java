package com.bookstore.catalog.api;

import com.bookstore.catalog.exception.DuplicateCategoryException;
import com.bookstore.catalog.service.AuthorService;
import com.bookstore.catalog.service.CategoryService;
import com.google.gson.*;
import com.google.gson.stream.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Admin writes for the author/category choices used by the book form. */
public final class AdminLookupHandler implements HttpHandler {
    private final AuthorService authors;
    private final CategoryService categories;
    private final Gson gson;

    public AdminLookupHandler(AuthorService authors, CategoryService categories, Gson gson) {
        this.authors = authors;
        this.categories = categories;
        this.gson = gson;
    }

    @Override public void handle(HttpExchange exchange) throws IOException {
        CatalogErrors.beginRequest(exchange);
        try {
            String path = exchange.getRequestURI().getPath();
            if (!Set.of("/admin/authors", "/admin/categories").contains(path)) {
                CatalogErrors.send(exchange, gson, 404, "Route not found");
                return;
            }
            if (!exchange.getRequestMethod().equals("POST")) {
                exchange.getResponseHeaders().set("Allow", "POST");
                CatalogErrors.send(exchange, gson, 405, "Method not allowed");
                return;
            }
            // Identity must come from the trusted Gateway, as for admin book writes.
            if (!"ADMIN".equals(exchange.getRequestHeaders().getFirst("X-User-Role"))) {
                CatalogErrors.send(exchange, gson, 403, "Admin role required");
                return;
            }
            String type = exchange.getRequestHeaders().getFirst("Content-Type");
            if (type == null || !type.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) {
                CatalogErrors.send(exchange, gson, 415, "Content-Type must be application/json");
                return;
            }
            save(exchange, path.equals("/admin/authors"));
        } catch (DuplicateCategoryException exception) {
            CatalogErrors.send(exchange, gson, 409, "CONFLICT", exception.getMessage());
        } catch (IllegalArgumentException | JsonParseException exception) {
            CatalogErrors.send(exchange, gson, 400, "Invalid author or category request");
        } catch (RuntimeException exception) {
            CatalogErrors.failure(exchange, gson, exception, "Could not save catalog selection");
        } finally { exchange.close(); }
    }

    private void save(HttpExchange exchange, boolean author) throws IOException {
        JsonObject body = readObject(exchange, author
                ? Set.of("name", "birthDate", "nationality", "differentPerson") : Set.of("name"));
        String name = text(body, "name", true);
        if (!author) {
            CatalogResponses.sendJson(exchange, gson, 201, CategoryResponse.from(categories.addCategory(name)));
            return;
        }
        String date = text(body, "birthDate", false);
        LocalDate birthDate;
        try { birthDate = date == null ? null : LocalDate.parse(date); }
        catch (DateTimeParseException exception) { throw new IllegalArgumentException("Invalid birth date", exception); }
        String nationality = text(body, "nationality", false);
        JsonElement confirmation = body.get("differentPerson");
        if (confirmation != null && (!confirmation.isJsonPrimitive()
                || !confirmation.getAsJsonPrimitive().isBoolean())) {
            throw new IllegalArgumentException("differentPerson must be a boolean");
        }
        AuthorService.CreationResult result = confirmation != null && confirmation.getAsBoolean()
                ? authors.createDifferentPerson(name, birthDate, nationality)
                : authors.addAuthor(name, birthDate, nationality);
        AuthorCreationResponse response = new AuthorCreationResponse(
                result.createdAuthor() == null ? null : AuthorResponse.from(result.createdAuthor()),
                result.reusedAuthor() == null ? null : AuthorResponse.from(result.reusedAuthor()),
                result.matches().stream().map(AuthorResponse::from).toList());
        CatalogResponses.sendJson(exchange, gson, result.createdAuthor() == null ? 200 : 201, response);
    }

    private JsonObject readObject(HttpExchange exchange, Set<String> fields) throws IOException {
        try (JsonReader reader = gson.newJsonReader(new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8))) {
            reader.setStrictness(Strictness.STRICT);
            if (reader.peek() != JsonToken.BEGIN_OBJECT) throw new IllegalArgumentException("Expected an object");
            JsonObject body = new JsonObject();
            reader.beginObject();
            while (reader.hasNext()) {
                String field = reader.nextName();
                if (!fields.contains(field) || body.has(field)) throw new IllegalArgumentException("Unknown or repeated field");
                body.add(field, gson.fromJson(reader, JsonElement.class));
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing content");
            return body;
        } catch (MalformedJsonException | EOFException exception) {
            throw new IllegalArgumentException("Malformed JSON", exception);
        }
    }

    private static String text(JsonObject body, String field, boolean required) {
        JsonElement value = body.get(field);
        if (value == null || value.isJsonNull()) {
            if (required) throw new IllegalArgumentException(field + " is required");
            return null;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field + " must be text");
        }
        String text = value.getAsString();
        if (text.indexOf('\0') >= 0 || (required && text.isBlank())) throw new IllegalArgumentException("Invalid " + field);
        return text;
    }

    private record AuthorCreationResponse(AuthorResponse createdAuthor, AuthorResponse reusedAuthor,
                                          List<AuthorResponse> matches) { }
}
