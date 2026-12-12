package com.bookstore.gateway.routing;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

public class GatewayHandler implements HttpHandler {

    private static final String CORRELATION = "X-Correlation-Id";
    private final URI catalog;
    private final HttpClient client;
    private final Gson gson;

    public GatewayHandler(URI catalog, HttpClient client, Gson gson) {
        if (catalog == null || catalog.getHost() == null
                || !("http".equalsIgnoreCase(catalog.getScheme())
                     || "https".equalsIgnoreCase(catalog.getScheme()))
                || catalog.getRawUserInfo() != null || catalog.getRawQuery() != null
                || catalog.getRawFragment() != null
                || !(catalog.getRawPath().isEmpty() || catalog.getRawPath().equals("/"))) {
            throw new IllegalArgumentException("CATALOG_URL must contain only the service address");
        }
        this.catalog = catalog;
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
            boolean health = path.equals("/health");
            boolean catalogRoute = path.equals("/books") || path.matches("/books/[^/]+")
                    || path.equals("/authors") || path.equals("/categories");
            if (!health && !catalogRoute) {
                sendError(exchange, 404, "ROUTE_NOT_FOUND", "Route not found", id);
            } else if (!exchange.getRequestMethod().equals("GET")) {
                exchange.getResponseHeaders().set("Allow", "GET");
                sendError(exchange, 405, "METHOD_NOT_ALLOWED", "Method not allowed", id);
            } else if (health) {
                exchange.sendResponseHeaders(200, -1);
            } else {
                forward(exchange, id);
            }
        } finally {
            exchange.close();
        }
    }

    private void forward(HttpExchange exchange, String id) throws IOException {
        String query = exchange.getRequestURI().getRawQuery();
        String path = exchange.getRequestURI().getRawPath();
        URI target = catalog.resolve(path + (query == null ? "" : "?" + query));
        HttpRequest request = HttpRequest.newBuilder(target)
                .timeout(Duration.ofSeconds(5))
                .header(CORRELATION, id)
                .header("Accept", "application/json")
                .GET().build();
        HttpResponse<byte[]> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            unavailable(exchange, id, exception);
            return;
        } catch (IOException exception) {
            unavailable(exchange, id, exception);
            return;
        }
        for (String header : new String[]{"Content-Type", "Allow", "Retry-After"}) {
            response.headers().firstValue(header)
                    .ifPresent(value -> exchange.getResponseHeaders().set(header, value));
        }
        byte[] body = response.body();
        boolean noBody = body.length == 0 || response.statusCode() == 204 || response.statusCode() == 304;
        exchange.sendResponseHeaders(response.statusCode(), noBody ? -1 : body.length);
        if (!noBody) exchange.getResponseBody().write(body);
    }

    private void unavailable(HttpExchange exchange, String id, Exception exception) throws IOException {
        System.err.println("Gateway request " + id + " could not reach Catalog");
        exception.printStackTrace(System.err);
        sendError(exchange, 503, "SERVICE_UNAVAILABLE", "Catalog is temporarily unavailable", id);
    }

    private void sendError(HttpExchange exchange, int status, String code, String message,
                           String id) throws IOException {
        byte[] body = gson.toJson(new ErrorResponse(code, message, id))
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private record ErrorResponse(String code, String message, String correlationId) {
    }
}
