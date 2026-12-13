package com.bookstore.gateway;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GatewayInventoryTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private final AtomicInteger inventoryCalls = new AtomicInteger();
    private final AtomicInteger catalogCalls = new AtomicInteger();
    private HttpServer inventory, catalog, auth, gateway;
    private volatile int inventoryStatus = 200;
    private volatile String inventoryBody = "{\"bookId\":27,\"onHand\":10,\"available\":7}";
    private volatile String receivedMethod, receivedUri, receivedBody, receivedRole;
    private volatile String receivedUserId, receivedAuthorization, receivedCorrelation, receivedType;

    @BeforeEach
    void start() throws Exception {
        inventory = HttpServer.create(new InetSocketAddress(0), 0);
        inventory.createContext("/", exchange -> {
            inventoryCalls.incrementAndGet();
            receivedMethod = exchange.getRequestMethod();
            receivedUri = exchange.getRequestURI().toString();
            receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            receivedRole = exchange.getRequestHeaders().getFirst("X-User-Role");
            receivedUserId = exchange.getRequestHeaders().getFirst("X-User-Id");
            receivedAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            receivedCorrelation = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
            receivedType = exchange.getRequestHeaders().getFirst("Content-Type");
            exchange.getResponseHeaders().set("Retry-After", "5");
            reply(exchange, inventoryStatus, inventoryBody);
        });
        inventory.start();
        catalog = HttpServer.create(new InetSocketAddress(0), 0);
        catalog.createContext("/", exchange -> {
            catalogCalls.incrementAndGet();
            reply(exchange, 200, "[]");
        });
        catalog.start();
        auth = HttpServer.create(new InetSocketAddress(0), 0);
        auth.createContext("/internal/auth/validate", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String token = JsonParser.parseString(body).getAsJsonObject().get("token").getAsString();
            if (token.equals("C".repeat(43))) {
                reply(exchange, 401, "{}");
            } else {
                String role = token.equals("A".repeat(43)) ? "ADMIN" : "CUSTOMER";
                reply(exchange, 200, "{\"userId\":7,\"role\":\"" + role + "\"}");
            }
        });
        auth.start();
        gateway = GatewayApplication.start(address(catalog), address(auth), address(inventory), 0);
    }

    @AfterEach
    void stop() {
        if (gateway != null) gateway.stop(0);
        if (inventory != null) inventory.stop(0);
        if (catalog != null) catalog.stop(0);
        if (auth != null) auth.stop(0);
    }

    @ParameterizedTest @ValueSource(strings = {"GET", "PUT"})
    void forwardsStockOnlyToInventoryWithVerifiedIdentity(String method) throws Exception {
        String body = method.equals("PUT") ? "{\"onHand\":10}" : "";
        var response = request(method, "/admin/stock/27?example=clean%20code", "A", body);
        assertEquals(200, response.statusCode());
        assertEquals(inventoryBody, response.body());
        assertEquals(method, receivedMethod);
        assertEquals("/admin/stock/27?example=clean%20code", receivedUri);
        assertEquals(body, receivedBody);
        assertEquals("ADMIN", receivedRole);
        assertEquals("7", receivedUserId);
        assertNull(receivedAuthorization);
        assertEquals("inventory-test", receivedCorrelation);
        assertEquals("application/json; charset=UTF-8", receivedType);
        assertEquals(1, inventoryCalls.get());
        assertEquals(0, catalogCalls.get());
    }

    @ParameterizedTest
    @CsvSource({"GET,NONE,401", "PUT,NONE,401", "GET,BAD,401", "PUT,BAD,401",
            "GET,C,401", "PUT,C,401", "GET,B,403", "PUT,B,403"})
    void rejectsUnauthorizedRequestsBeforeForwarding(String method, String token, int status) throws Exception {
        var response = request(method, "/admin/stock/27", token, "{\"onHand\":10}");
        assertEquals(status, response.statusCode());
        assertEquals(0, inventoryCalls.get());
        assertEquals(0, catalogCalls.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1", "+5", "007", "9223372036854775808"})
    void rejectsInvalidStockIds(String id) throws Exception {
        assertEquals(400, request("GET", "/admin/stock/" + id, "A", "").statusCode());
        assertEquals(0, inventoryCalls.get());
    }

    @Test
    void checksMethodsAndExactPathsWithoutExposingInternalRoutes() throws Exception {
        var method = request("POST", "/admin/stock/27", "NONE", "{}");
        assertEquals(405, method.statusCode());
        assertEquals("GET, PUT", method.headers().firstValue("Allow").orElseThrow());
        assertEquals(404, request("GET", "/admin/stock/27/extra", "A", "").statusCode());
        assertEquals(404, request("GET", "/admin/stock/", "A", "").statusCode());
        assertEquals(404, request("POST", "/internal/reservations", "A", "{}").statusCode());
        assertEquals(0, inventoryCalls.get());
    }

    @ParameterizedTest
    @CsvSource({"400,INVALID_INPUT", "404,STOCK_NOT_FOUND", "503,SERVICE_UNAVAILABLE"})
    void preservesInventoryErrors(int status, String code) throws Exception {
        inventoryStatus = status;
        inventoryBody = "{\"code\":\"" + code + "\",\"message\":\"Inventory response\",\"correlationId\":\"inventory-test\"}";
        var response = request("GET", "/admin/stock/27", "A", "");
        assertEquals(status, response.statusCode());
        assertEquals(inventoryBody, response.body());
        assertEquals("5", response.headers().firstValue("Retry-After").orElseThrow());
        assertEquals("inventory-test", response.headers().firstValue("X-Correlation-Id").orElseThrow());
    }

    @Test
    void reportsInventoryConnectionFailureWithoutBlockingCatalog() throws Exception {
        inventory.stop(0);
        inventory = null;
        var response = request("GET", "/admin/stock/27", "A", "");
        assertEquals(503, response.statusCode());
        var error = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals("SERVICE_UNAVAILABLE", error.get("code").getAsString());
        assertTrue(error.get("message").getAsString().contains("Inventory"));
        assertEquals(200, request("GET", "/books", "NONE", "").statusCode());
        assertEquals(1, catalogCalls.get());
    }

    @Test
    void authFailurePreventsStockForwarding() throws Exception {
        auth.stop(0);
        auth = null;
        assertEquals(503, request("PUT", "/admin/stock/27", "A", "{\"onHand\":10}").statusCode());
        assertEquals(0, inventoryCalls.get());
    }

    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        var builder = HttpRequest.newBuilder(address(gateway).resolve(path)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("X-Correlation-Id", "inventory-test")
                .header("X-User-Id", "999").header("X-User-Role", "ADMIN")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (!token.equals("NONE")) {
            builder.header("Authorization", "Bearer " + (token.equals("BAD") ? "bad" : token.repeat(43)));
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static URI address(HttpServer server) {
        return URI.create("http://localhost:" + server.getAddress().getPort());
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        } finally { exchange.close(); }
    }
}
