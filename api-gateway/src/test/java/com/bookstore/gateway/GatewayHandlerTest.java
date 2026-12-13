package com.bookstore.gateway;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GatewayHandlerTest {

    private static final String FIXED_BODY =
            "{\n  \"id\": 42,\n  \"title\": \"Java illustr\u00e9\",\n  \"coverReference\": null\n}";

    private final HttpClient client = HttpClient.newHttpClient();
    private final Gson gson = new Gson();
    private HttpServer catalog;
    private HttpServer gateway;

    @BeforeEach
    void startServers() throws IOException {
        catalog = HttpServer.create(new InetSocketAddress(0), 0);
        catalog.createContext("/", this::replyAsCatalog);
        catalog.start();
        gateway = GatewayApplication.start(URI.create(
                "http://localhost:" + catalog.getAddress().getPort()), 0);
    }

    @AfterEach
    void stopServers() {
        if (gateway != null) gateway.stop(0);
        if (catalog != null) catalog.stop(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/books?title=clean%20code&authorId=3&categoryId=2",
            "/books/7", "/authors", "/categories"
    })
    void forwardsRoutesQueriesAndCorrelation(String path) throws Exception {
        var response = request("GET", path, "request-123");
        var json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(200, response.statusCode());
        assertEquals(path, json.get("uri").getAsString());
        assertEquals("request-123", json.get("correlationId").getAsString());
        assertEquals("application/json; charset=UTF-8",
                response.headers().firstValue("Content-Type").orElseThrow());
    }

    @Test
    void forwardsTheExactBodyIncludingFormattingAndAccents() throws Exception {
        var response = request("GET", "/books/42", "request-123");
        assertEquals(200, response.statusCode());
        assertEquals(FIXED_BODY, response.body());
    }

    @ParameterizedTest
    @CsvSource({
            "/books?authorId=abc, 400, INVALID_INPUT",
            "/books/999, 404, BOOK_NOT_FOUND",
            "/books/503, 503, SERVICE_UNAVAILABLE"
    })
    void preservesCatalogErrorsAndRetryAfter(String path, int status, String code)
            throws Exception {
        var response = request("GET", path, "request-123");
        assertError(response, status, code);
        assertEquals("Stub Catalog error", JsonParser.parseString(response.body())
                .getAsJsonObject().get("message").getAsString());
        if (status == 503) {
            assertEquals("10", response.headers().firstValue("Retry-After").orElseThrow());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /bookshelf, 404, ROUTE_NOT_FOUND",
            "GET, /books/1/extra, 404, ROUTE_NOT_FOUND",
            "GET, /internal/auth/validate, 404, ROUTE_NOT_FOUND",
            "GET, /admin/unknown, 404, ROUTE_NOT_FOUND",
            "POST, /books, 405, METHOD_NOT_ALLOWED"
    })
    void rejectsUnsupportedRequests(String method, String path, int status, String code)
            throws Exception {
        var response = request(method, path, "request-123");
        assertError(response, status, code);
        if (status == 405) {
            assertEquals("GET", response.headers().firstValue("Allow").orElseThrow());
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"bad id"})
    void createsAndForwardsCorrelationWhenNeeded(String supplied) throws Exception {
        var response = request("GET", "/books", supplied);
        String id = response.headers().firstValue("X-Correlation-Id").orElseThrow();
        assertEquals(200, response.statusCode());
        assertDoesNotThrow(() -> UUID.fromString(id));
        assertEquals(id, JsonParser.parseString(response.body())
                .getAsJsonObject().get("correlationId").getAsString());
    }

    @Test
    void generates503WhenCatalogCannotBeReached() throws Exception {
        catalog.stop(0);
        catalog = null;
        var response = request("GET", "/books", "request-123");
        assertError(response, 503, "SERVICE_UNAVAILABLE");
        assertEquals("Catalog is temporarily unavailable",
                JsonParser.parseString(response.body()).getAsJsonObject()
                        .get("message").getAsString());
    }

    @Test
    void checksGatewayHealth() throws Exception {
        var response = request("GET", "/health", "request-123");
        assertEquals(200, response.statusCode());
        assertEquals("", response.body());
    }

    private void replyAsCatalog(HttpExchange exchange) throws IOException {
        try {
            String uri = exchange.getRequestURI().toString();
            String id = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
            int status = switch (uri) {
                case "/books?authorId=abc" -> 400;
                case "/books/999" -> 404;
                case "/books/503" -> 503;
                default -> 200;
            };
            String body;
            if (uri.equals("/books/42")) {
                body = FIXED_BODY;
            } else if (status >= 400) {
                String code = switch (status) {
                    case 400 -> "INVALID_INPUT";
                    case 404 -> "BOOK_NOT_FOUND";
                    default -> "SERVICE_UNAVAILABLE";
                };
                body = gson.toJson(Map.of("code", code,
                        "message", "Stub Catalog error", "correlationId", id));
            } else {
                body = gson.toJson(Map.of("uri", uri, "correlationId", id));
            }
            if (status == 503) exchange.getResponseHeaders().set("Retry-After", "10");
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        } finally {
            exchange.close();
        }
    }

    private HttpResponse<String> request(String method, String path, String id) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(
                "http://localhost:" + gateway.getAddress().getPort() + path))
                .timeout(Duration.ofSeconds(10))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (id != null) builder.header("X-Correlation-Id", id);
        var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if ("request-123".equals(id)) {
            assertEquals(id, response.headers().firstValue("X-Correlation-Id").orElseThrow());
        }
        return response;
    }

    private void assertError(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode());
        var json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(3, json.size());
        assertEquals(code, json.get("code").getAsString());
        assertEquals("request-123", json.get("correlationId").getAsString());
    }
}
