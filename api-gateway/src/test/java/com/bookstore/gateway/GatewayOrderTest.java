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

class GatewayOrderTest {
    private final HttpClient client = HttpClient.newHttpClient();
    private final AtomicInteger orderCalls = new AtomicInteger();
    private HttpServer auth, order, other, gateway;
    private volatile String receivedMethod, receivedPath, receivedBody, receivedUser, receivedRole;
    private volatile String receivedAuthorization, receivedCorrelation;
    private volatile int orderStatus = 200;
    private volatile String orderBody = "{\"service\":\"order\"}";

    @BeforeEach
    void start() throws Exception {
        auth = HttpServer.create(new InetSocketAddress(0), 0);
        auth.createContext("/internal/auth/validate", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String token = JsonParser.parseString(body).getAsJsonObject().get("token").getAsString();
            if (token.equals("X".repeat(43))) {
                reply(exchange, 401, "{}");
            } else {
                String role = token.equals("A".repeat(43)) ? "ADMIN" : "CUSTOMER";
                reply(exchange, 200, "{\"userId\":7,\"role\":\"" + role + "\"}");
            }
        });
        auth.start();
        order = HttpServer.create(new InetSocketAddress(0), 0);
        order.createContext("/", exchange -> {
            orderCalls.incrementAndGet();
            receivedMethod = exchange.getRequestMethod();
            receivedPath = exchange.getRequestURI().toString();
            receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            receivedUser = exchange.getRequestHeaders().getFirst("X-User-Id");
            receivedRole = exchange.getRequestHeaders().getFirst("X-User-Role");
            receivedAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            receivedCorrelation = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
            exchange.getResponseHeaders().set("Location", "/orders/1");
            reply(exchange, orderStatus, orderBody);
        });
        order.start();
        other = HttpServer.create(new InetSocketAddress(0), 0);
        other.createContext("/", exchange -> reply(exchange, 418, "{\"service\":\"wrong-destination\"}"));
        other.start();
        gateway = GatewayApplication.start(address(other), address(auth), address(other), address(order), 0);
    }

    @AfterEach
    void stop() {
        if (gateway != null) gateway.stop(0);
        if (auth != null) auth.stop(0);
        if (order != null) order.stop(0);
        if (other != null) other.stop(0);
    }

    @ParameterizedTest
    @CsvSource({"GET,/cart", "POST,/cart/items", "PUT,/cart/items/1", "DELETE,/cart/items/1",
            "GET,/orders", "POST,/orders", "GET,/orders/1"})
    void forwardsCustomerRequestsWithVerifiedIdentity(String method, String path) throws Exception {
        String body = "{\"bookId\":1,\"quantity\":2}";
        var response = request(method, path + "?example=clean%20code", "C", body);
        assertEquals(200, response.statusCode());
        assertEquals(orderBody, response.body());
        assertEquals(method, receivedMethod);
        assertEquals(path + "?example=clean%20code", receivedPath);
        assertEquals(body, receivedBody);
        assertEquals("7", receivedUser);
        assertEquals("CUSTOMER", receivedRole);
        assertNull(receivedAuthorization);
        assertEquals("order-test", receivedCorrelation);
        assertEquals(1, orderCalls.get());
    }

    @ParameterizedTest @CsvSource({"NONE,401", "X,401", "C,403", "A,200"})
    void protectsAdminOrders(String token, int status) throws Exception {
        assertEquals(status, request("GET", "/admin/orders", token, "").statusCode());
        assertEquals(status == 200 ? 1 : 0, orderCalls.get());
    }

    @ParameterizedTest
    @CsvSource({"GET,/cart", "POST,/cart/items", "PUT,/cart/items/1", "DELETE,/cart/items/1",
            "GET,/orders", "POST,/orders", "GET,/orders/1"})
    void authenticatesEveryCustomerRoute(String method, String path) throws Exception {
        assertEquals(401, request(method, path, "NONE", "{}").statusCode());
        assertEquals(0, orderCalls.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1", "+5", "007", "9223372036854775808"})
    void rejectsInvalidIdsBeforeCallingOrder(String id) throws Exception {
        assertEquals(400, request("GET", "/orders/" + id, "C", "").statusCode());
        assertEquals(400, request("PUT", "/cart/items/" + id, "C", "{}").statusCode());
        assertEquals(0, orderCalls.get());
    }

    @ParameterizedTest @ValueSource(ints = {201, 202, 404, 409, 503})
    void preservesOrderStatusBodyAndLocation(int status) throws Exception {
        orderStatus = status;
        orderBody = "{\"status\":\"upstream-response\"}";
        var response = request("POST", "/orders", "C", "");
        assertEquals(status, response.statusCode());
        assertEquals(orderBody, response.body());
        assertEquals("/orders/1", response.headers().firstValue("Location").orElseThrow());
    }

    @Test
    void preservesAllowedMethodsAndKeepsInternalRoutesPrivate() throws Exception {
        var method = request("PATCH", "/cart/items/1", "C", "{}");
        assertEquals(405, method.statusCode());
        assertEquals("PUT, DELETE", method.headers().firstValue("Allow").orElseThrow());
        assertEquals(404, request("POST", "/internal/payments", "A", "{}").statusCode());
        assertEquals(404, request("GET", "/orders/1/extra", "C", "").statusCode());
        assertEquals(0, orderCalls.get());
    }

    @Test
    void reportsUnavailableOrder() throws Exception {
        order.stop(0);
        order = null;
        var response = request("GET", "/cart", "C", "");
        assertEquals(503, response.statusCode());
        assertTrue(response.body().contains("Order"));
    }

    @Test
    void authFailurePreventsForwarding() throws Exception {
        auth.stop(0);
        auth = null;
        assertEquals(503, request("POST", "/orders", "C", "").statusCode());
        assertEquals(0, orderCalls.get());
    }

    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        var builder = HttpRequest.newBuilder(address(gateway).resolve(path)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").header("X-Correlation-Id", "order-test")
                .header("X-User-Id", "999").header("X-User-Role", "ADMIN")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (!token.equals("NONE")) builder.header("Authorization", "Bearer " + token.repeat(43));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static URI address(HttpServer server) {
        return URI.create("http://localhost:" + server.getAddress().getPort());
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        } finally { exchange.close(); }
    }
}
