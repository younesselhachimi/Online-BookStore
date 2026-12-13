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
    private final URI inventory;
    private final URI order;
    private final HttpClient client;
    private final Gson gson;

    public GatewayHandler(URI catalog, URI auth, HttpClient client, Gson gson) {
        this(catalog, auth, URI.create("http://localhost:8082"), client, gson);
    }

    public GatewayHandler(URI catalog, URI auth, URI inventory, HttpClient client, Gson gson) {
        this(catalog, auth, inventory, URI.create("http://localhost:8084"), client, gson);
    }

    public GatewayHandler(URI catalog, URI auth, URI inventory, URI order, HttpClient client, Gson gson) {
        this.catalog = baseAddress(catalog);
        this.auth = baseAddress(auth);
        this.inventory = baseAddress(inventory);
        this.order = baseAddress(order);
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
            List<String> methods = allowedMethods(path);
            if (methods.isEmpty()) {
                error(exchange, 404, "ROUTE_NOT_FOUND", "Route not found");
                return;
            }
            if (!methods.contains(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", String.join(", ", methods));
                error(exchange, 405, "METHOD_NOT_ALLOWED", "Method not allowed");
                return;
            }
            if (path.equals("/health")) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            Identity identity = null;
            boolean adminRoute = path.startsWith("/admin/");
            if (adminRoute || isOrderRoute(path)) {
                identity = authenticate(exchange, id);
                if (identity == null) return;
                if (adminRoute && !identity.role().equals("ADMIN")) {
                    error(exchange, 403, "FORBIDDEN", "Admin role required");
                    return;
                }
            }
            if (!validRouteId(path)) {
                error(exchange, 400, "INVALID_INPUT", "Resource ID must be a positive integer without leading zeros");
                return;
            }
            forward(exchange, id, identity, destination(path));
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

    private void forward(HttpExchange exchange, String id, Identity identity, Destination destination) throws IOException {
        String path = exchange.getRequestURI().getRawPath();
        String query = exchange.getRequestURI().getRawQuery();
        URI target = destination.address().resolve(path + (query == null ? "" : "?" + query));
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
        HttpResponse<byte[]> response = send(request.build(), destination.name());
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

    private static List<String> allowedMethods(String path) {
        if (path.equals("/health") || path.equals("/books") || path.matches("/books/[^/]+")
                || path.equals("/authors") || path.equals("/categories")) return List.of("GET");
        if (path.equals("/auth/register") || path.equals("/auth/login") || path.equals("/auth/refresh")
                || path.equals("/auth/logout") || path.equals("/admin/books")
                || path.equals("/admin/authors") || path.equals("/admin/categories")) return List.of("POST");
        if (path.matches("/admin/books/[^/]+")) return List.of("PUT");
        if (isStockRoute(path)) return List.of("GET", "PUT");
        if (path.equals("/cart")) return List.of("GET");
        if (path.equals("/cart/items")) return List.of("POST");
        if (path.matches("/cart/items/[^/]+")) return List.of("PUT", "DELETE");
        if (path.equals("/orders")) return List.of("GET", "POST");
        if (path.matches("/orders/[^/]+") || path.equals("/admin/orders")) return List.of("GET");
        return List.of();
    }

    private static boolean isStockRoute(String path) {
        return path.matches("/admin/stock/[^/]+");
    }

    private static boolean isOrderRoute(String path) {
        return path.equals("/cart") || path.equals("/cart/items") || path.matches("/cart/items/[^/]+")
                || path.equals("/orders") || path.matches("/orders/[^/]+") || path.equals("/admin/orders");
    }

    private static boolean validRouteId(String path) {
        for (String prefix : List.of("/admin/stock/", "/cart/items/", "/orders/")) {
            if (path.startsWith(prefix)) {
                String value = path.substring(prefix.length());
                if (!value.matches("[1-9][0-9]*")) return false;
                try {
                    return Long.parseLong(value) > 0;
                } catch (NumberFormatException exception) {
                    return false;
                }
            }
        }
        return true;
    }

    // Keep the destination and its failure label together.
    private Destination destination(String path) {
        if (isStockRoute(path)) return new Destination(inventory, "Inventory");
        if (isOrderRoute(path)) return new Destination(order, "Order");
        return path.startsWith("/auth/")
                ? new Destination(auth, "Auth") : new Destination(catalog, "Catalog");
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
    private record Destination(URI address, String name) { }
    private record ErrorResponse(String code, String message, String correlationId) { }
    private static final class Unavailable extends RuntimeException {
        private final String service;
        private Unavailable(String service, Throwable cause) { super(cause); this.service = service; }
    }
}
