package com.bookstore.order;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;

@Testcontainers
class OrderApplicationIT {
    private static final long REFUSE_ABOVE = 3000;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18")
            .withDatabaseName("order_app_test")
            .withInitScript("db/schema.sql");

    @RegisterExtension
    static WireMockExtension catalog = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).build();

    @RegisterExtension
    static WireMockExtension inventory = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).build();

    private final HttpClient http = HttpClient.newHttpClient();
    private final Gson gson = new Gson();
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void start() throws Exception {
        PGSimpleDataSource database = new PGSimpleDataSource();
        database.setURL(POSTGRES.getJdbcUrl());
        database.setUser(POSTGRES.getUsername());
        database.setPassword(POSTGRES.getPassword());
        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE TABLE order_lines, orders, cart_items, carts");
            statement.execute("ALTER SEQUENCE order_id_seq RESTART");
        }

        OrderConfig config = new OrderConfig(0, catalog.baseUrl(), inventory.baseUrl(), null,
                REFUSE_ABOVE, Duration.ofSeconds(2));
        server = OrderApplication.start(database, config);
        baseUrl = "http://localhost:" + server.getAddress().getPort();

        catalog.stubFor(get("/books/7").willReturn(okJson(
                "{\"id\":7,\"title\":\"Dune\",\"priceInCentimes\":1250}")));
        inventory.stubFor(post("/internal/reservations").willReturn(okJson(
                "{\"orderId\":1,\"status\":\"HELD\"}")));
        inventory.stubFor(put(urlEqualTo("/internal/reservations/1/confirm")).willReturn(okJson(
                "{\"orderId\":1,\"status\":\"CONFIRMED\"}")));
        inventory.stubFor(put(urlEqualTo("/internal/reservations/1/release")).willReturn(okJson(
                "{\"orderId\":1,\"status\":\"RELEASED\"}")));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void healthIsUp() throws Exception {
        HttpResponse<String> response = send("GET", "/health", null);

        assertEquals(200, response.statusCode());
        assertEquals("UP", object(response).get("status").getAsString());
    }

    @Test
    void customerBuysABook() throws Exception {
        assertEquals(200, send("POST", "/cart/items", "{\"bookId\":7,\"quantity\":2}").statusCode());

        HttpResponse<String> checkout = send("POST", "/orders", null);

        assertEquals(201, checkout.statusCode());
        assertEquals("CONFIRMED", object(checkout).get("status").getAsString());
        assertEquals("PAY-1", object(checkout).get("paymentReference").getAsString());
        inventory.verify(putRequestedFor(urlEqualTo("/internal/reservations/1/confirm")));

        JsonArray history = gson.fromJson(send("GET", "/orders", null).body(), JsonArray.class);
        assertEquals(1, history.size());
        assertEquals(0, object(send("GET", "/cart", null)).getAsJsonArray("items").size());
    }

    @Test
    void expensiveOrderIsRefusedAndStockReleased() throws Exception {
        send("POST", "/cart/items", "{\"bookId\":7,\"quantity\":3}");

        HttpResponse<String> checkout = send("POST", "/orders", null);

        assertEquals(201, checkout.statusCode());
        assertEquals("FAILED", object(checkout).get("status").getAsString());
        assertEquals("Payment refused.", object(checkout).get("failureReason").getAsString());
        inventory.verify(putRequestedFor(urlEqualTo("/internal/reservations/1/release")));
    }

    @Test
    void inventoryDownIsUncertain() throws Exception {
        inventory.stubFor(post("/internal/reservations").willReturn(aResponse().withStatus(503)));
        send("POST", "/cart/items", "{\"bookId\":7,\"quantity\":1}");

        HttpResponse<String> checkout = send("POST", "/orders", null);

        assertEquals(202, checkout.statusCode());
        assertEquals("OUTCOME_UNKNOWN", object(checkout).get("status").getAsString());
    }

    @Test
    void unknownRouteIs404() throws Exception {
        HttpResponse<String> response = send("GET", "/nothing", null);

        assertEquals(404, response.statusCode());
        assertEquals("NOT_FOUND", object(response).get("code").getAsString());
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(5))
                .header("X-User-Id", "1")
                .header("X-User-Role", "CUSTOMER")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonObject object(HttpResponse<String> response) {
        return gson.fromJson(response.body(), JsonObject.class);
    }
}
