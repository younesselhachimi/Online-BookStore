package com.bookstore.gateway;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GatewaySecurityTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer catalog;
    private HttpServer auth;
    private HttpServer gateway;

    @BeforeEach
    void start() throws Exception {
        catalog = HttpServer.create(new InetSocketAddress(0), 0);
        catalog.createContext("/", exchange -> echo(exchange, exchange.getRequestMethod().equals("POST") ? 201 : 200));
        catalog.start();
        auth = HttpServer.create(new InetSocketAddress(0), 0);
        auth.createContext("/", exchange -> {
            if (!exchange.getRequestURI().getPath().equals("/internal/auth/validate")) {
                echo(exchange, exchange.getRequestURI().getPath().equals("/auth/register") ? 201 : 200);
                return;
            }
            String token = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().get("token").getAsString();
            int status = token.equals("C".repeat(43)) ? 401 : token.equals("F".repeat(43)) ? 500 : 200;
            String body = token.equals("M".repeat(43)) ? "{\"userId\":\"7\",\"role\":\"ADMIN\"}"
                    : new Gson().toJson(Map.of("userId", 7, "role", token.equals("A".repeat(43)) ? "ADMIN" : "CUSTOMER"));
            reply(exchange, status, body);
        });
        auth.start();
        gateway = GatewayApplication.start(address(catalog), address(auth), 0);
    }

    @AfterEach
    void stop() {
        if (gateway != null) gateway.stop(0);
        if (auth != null) auth.stop(0);
        if (catalog != null) catalog.stop(0);
    }

    @ParameterizedTest
    @CsvSource({"/admin/books,NONE,401", "/admin/books,BAD,401", "/admin/books,C,401",
            "/admin/books,B,403", "/admin/books,M,503", "/admin/books,F,503",
            "/admin/authors,NONE,401", "/admin/authors,C,401", "/admin/authors,B,403", "/admin/authors,F,503",
            "/admin/categories,NONE,401", "/admin/categories,C,401", "/admin/categories,B,403", "/admin/categories,F,503"})
    void refusesMissingInvalidCustomerAndUnavailableAuthentication(String path, String token, int status) throws Exception {
        var response = request("POST", path, token, "{\"title\":\"test\"}");
        assertEquals(status, response.statusCode());
        var error = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(3, error.size());
        assertEquals("gateway-security-test", error.get("correlationId").getAsString());
    }

    @ParameterizedTest
    @CsvSource({"POST,/admin/books,201", "PUT,/admin/books/42,200",
            "POST,/admin/authors,201", "POST,/admin/categories,201"})
    void forwardsOnlyVerifiedIdentityAndPreservesWrites(String method, String path, int status) throws Exception {
        String body = "{ \"title\": \"Java illustr\u00e9\" }";
        var response = request(method, path + "?example=clean%20code", "A", body);
        assertEquals(status, response.statusCode());
        var echo = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals("7", echo.get("userId").getAsString());
        assertEquals("ADMIN", echo.get("role").getAsString());
        assertEquals("", echo.get("authorization").getAsString());
        assertEquals(body, echo.get("body").getAsString());
        assertEquals(method, echo.get("method").getAsString());
        assertEquals(path + "?example=clean%20code", echo.get("uri").getAsString());
        assertEquals("application/json; charset=utf-8", echo.get("contentType").getAsString());
        if (status == 201) assertEquals("/books/42", response.headers().firstValue("Location").orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({"/auth/register,201", "/auth/login,200", "/auth/refresh,200", "/auth/logout,200"})
    void forwardsPublicAuthWithoutCallerIdentity(String path, int status) throws Exception {
        var response = request("POST", path, "NONE", "{\"email\":\"a@example.com\"}");
        assertEquals(status, response.statusCode());
        var echo = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals("", echo.get("userId").getAsString());
        assertEquals("", echo.get("role").getAsString());
    }

    @Test
    void deniesInternalRoutesAndHandlesAuthConnectionFailure() throws Exception {
        assertEquals(404, request("POST", "/internal/auth/validate", "A", "{}").statusCode());
        auth.stop(0);
        auth = null;
        assertEquals(503, request("POST", "/admin/books", "A", "{}").statusCode());
        assertEquals(200, request("GET", "/books", "NONE", "").statusCode());
    }

    private static URI address(HttpServer server) {
        return URI.create("http://localhost:" + server.getAddress().getPort());
    }

    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(address(gateway).resolve(path)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=utf-8")
                .header("X-Correlation-Id", "gateway-security-test")
                .header("X-User-Id", "999").header("X-User-Role", "ADMIN")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (!token.equals("NONE")) request.header("Authorization", "Bearer " + (token.equals("BAD") ? "bad" : token.repeat(43)));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void echo(HttpExchange exchange, int status) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("method", exchange.getRequestMethod());
        body.addProperty("uri", exchange.getRequestURI().toString());
        body.addProperty("body", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        for (String[] header : new String[][]{{"X-User-Id", "userId"}, {"X-User-Role", "role"},
                {"Authorization", "authorization"}, {"Content-Type", "contentType"}}) {
            String value = exchange.getRequestHeaders().getFirst(header[0]);
            body.addProperty(header[1], value == null ? "" : value);
        }
        if (status == 201) exchange.getResponseHeaders().set("Location", "/books/42");
        reply(exchange, status, body.toString());
    }

    private void reply(HttpExchange exchange, int status, String body) throws IOException {
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.getResponseHeaders().set("X-Correlation-Id", exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        } finally { exchange.close(); }
    }
}
