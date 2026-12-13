package com.bookstore.gateway.routing;

import com.google.gson.*;
import com.sun.net.httpserver.*;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

public final class GatewayHandler implements HttpHandler {
    private static final String CORRELATION = "X-Correlation-Id";
    private final URI catalog;
    private final URI auth;
    private final HttpClient client;
    private final Gson gson;

    public GatewayHandler(URI catalog, URI auth, HttpClient client, Gson gson) {
        this.catalog = baseAddress(catalog);
        this.auth = baseAddress(auth);
        this.client = client;
        this.gson = gson;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String supplied = exchange.getRequestHeaders().getFirst(CORRELATION);
        String id = supplied != null && supplied.matches("[A-Za-z0-9._-]{1,128}")
                ? supplied : UUID.randomUUID().toString();
        exchange.getResponseHeaders().set(CORRELATION, id);
        try {
            String path = exchange.getRequestURI().getRawPath();
            String allowed = allowedMethod(path);
            if (allowed == null) {
                error(exchange, 404, "ROUTE_NOT_FOUND", "Route not found");
                return;
            }
            if (!allowed.equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", allowed);
                error(exchange, 405, "METHOD_NOT_ALLOWED", "Method not allowed");
                return;
            }
            if (path.equals("/health")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            Identity identity = null;
            if (path.startsWith("/admin/")) {
                identity = authenticate(exchange, id);
                if (identity == null) return;
                if (!identity.role().equals("ADMIN")) {
                    error(exchange, 403, "FORBIDDEN", "Admin role required");
                    return;
                }
            }
            forward(exchange, id, identity, path.startsWith("/auth/") ? auth : catalog);
        } catch (Unavailable exception) {
            System.err.println("Gateway request " + id + " failed calling " + exception.service);
            exception.printStackTrace(System.err);
            error(exchange, 503, "SERVICE_UNAVAILABLE", exception.service + " is temporarily unavailable");
        } catch (RuntimeException exception) {
            System.err.println("Gateway request " + id + " failed");
            exception.printStackTrace(System.err);
            error(exchange, 500, "INTERNAL_ERROR", "Could not process Gateway request");
        } finally {
            exchange.close();
        }
    }

    private Identity authenticate(HttpExchange exchange, String id) throws IOException {
        List<String> headers = exchange.getRequestHeaders().get("Authorization");
        String value = headers == null || headers.size() != 1 ? "" : headers.get(0);
        if (!value.regionMatches(true, 0, "Bearer ", 0, 7)
                || !value.substring(7).matches("[A-Za-z0-9_-]{43}")) {
            error(exchange, 401, "UNAUTHENTICATED", "Missing or invalid token");
            return null;
        }
        String body = gson.toJson(Map.of("token", value.substring(7)));
        HttpRequest request = HttpRequest.newBuilder(auth.resolve("/internal/auth/validate"))
                .timeout(Duration.ofSeconds(5)).header(CORRELATION, id)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        HttpResponse<byte[]> response = send(request, "Auth");
        if (response.statusCode() == 401) {
            error(exchange, 401, "UNAUTHENTICATED", "Invalid or expired token");
            return null;
        }
        if (response.statusCode() != 200) throw new Unavailable("Auth", null);
        try {
            JsonElement parsed = gson.fromJson(new String(response.body(), StandardCharsets.UTF_8), JsonElement.class);
            if (parsed == null || !parsed.isJsonObject()) throw new IllegalArgumentException();
            JsonElement userId = parsed.getAsJsonObject().get("userId");
            JsonElement role = parsed.getAsJsonObject().get("role");
            if (userId == null || !userId.isJsonPrimitive() || !userId.getAsJsonPrimitive().isNumber()
                    || !userId.getAsString().matches("[1-9][0-9]*")
                    || role == null || !role.isJsonPrimitive() || !role.getAsJsonPrimitive().isString()
                    || !Set.of("CUSTOMER", "ADMIN").contains(role.getAsString())) {
                throw new IllegalArgumentException();
            }
            return new Identity(Long.parseLong(userId.getAsString()), role.getAsString());
        } catch (JsonParseException | IllegalArgumentException exception) {
            throw new Unavailable("Auth", exception);
        }
    }

    private void forward(HttpExchange exchange, String id, Identity identity, URI destination) throws IOException {
        String path = exchange.getRequestURI().getRawPath();
        String query = exchange.getRequestURI().getRawQuery();
        URI target = destination.resolve(path + (query == null ? "" : "?" + query));
        HttpRequest.Builder request = HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(5))
                .header(CORRELATION, id).header("Accept", "application/json");
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType != null) request.header("Content-Type", contentType);
        // Caller-supplied identity and Authorization headers are never copied.
        if (identity != null) {
            request.header("X-User-Id", Long.toString(identity.userId()));
            request.header("X-User-Role", identity.role());
        }
        byte[] body = exchange.getRequestBody().readAllBytes();
        request.method(exchange.getRequestMethod(), body.length == 0
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        HttpResponse<byte[]> response = send(request.build(), destination.equals(auth) ? "Auth" : "Catalog");
        for (String header : new String[]{"Content-Type", "Allow", "Location", "Retry-After", "Cache-Control", "WWW-Authenticate"}) {
            response.headers().firstValue(header).ifPresent(value -> exchange.getResponseHeaders().set(header, value));
        }
        byte[] result = response.body();
        boolean empty = result.length == 0 || response.statusCode() == 204 || response.statusCode() == 304;
        exchange.sendResponseHeaders(response.statusCode(), empty ? -1 : result.length);
        if (!empty) exchange.getResponseBody().write(result);
    }

    private HttpResponse<byte[]> send(HttpRequest request, String service) {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new Unavailable(service, exception);
        } catch (IOException exception) {
            throw new Unavailable(service, exception);
        }
    }

    private static String allowedMethod(String path) {
        if (path.equals("/health") || path.equals("/books") || path.matches("/books/[^/]+")
                || path.equals("/authors") || path.equals("/categories")) return "GET";
        if (path.equals("/auth/register") || path.equals("/auth/login") || path.equals("/auth/refresh")
                || path.equals("/auth/logout") || path.equals("/admin/books")
                || path.equals("/admin/authors") || path.equals("/admin/categories")) return "POST";
        if (path.matches("/admin/books/[^/]+")) return "PUT";
        return null;
    }

    private static URI baseAddress(URI uri) {
        if (uri == null || uri.getHost() == null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !(uri.getRawPath().isEmpty() || uri.getRawPath().equals("/"))) {
            throw new IllegalArgumentException("Service URL must contain only its address");
        }
        return uri;
    }

    private void error(HttpExchange exchange, int status, String code, String message) throws IOException {
        if (status == 401) exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer");
        byte[] body = gson.toJson(new ErrorResponse(code, message,
                exchange.getResponseHeaders().getFirst(CORRELATION))).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private record Identity(long userId, String role) { }
    private record ErrorResponse(String code, String message, String correlationId) { }
    private static final class Unavailable extends RuntimeException {
        private final String service;
        private Unavailable(String service, Throwable cause) { super(cause); this.service = service; }
    }
}
