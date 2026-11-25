package com.bookstore.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.mysql.cj.jdbc.MysqlDataSource;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@Testcontainers
class InventoryContractIT {
    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
                .withInitScript("db/schema.sql");

    static HttpServer server;
    static String base;
    static final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void startApp() throws IOException {
        MysqlDataSource ds = new MysqlDataSource();
        ds.setURL(mysql.getJdbcUrl());
        ds.setUser(mysql.getUsername());
        ds.setPassword(mysql.getPassword());
        server = InventoryApplication.start(ds, 0);           // 0 = pick any free port
        base = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stopApp() { server.stop(0); }

    // helper: one line per request in every test
    private HttpResponse<String> send(String method, String path, String json, boolean admin) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(json));
        if (admin) b.header("X-User-Role", "ADMIN");
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void putThenGetStock() throws Exception {
        HttpResponse<String> put = send("PUT", "/admin/stock/42", "{\"onHand\":5}", true);
        assertEquals(200, put.statusCode());

        HttpResponse<String> get = send("GET", "/admin/stock/42", null, true);
        assertEquals(200, get.statusCode());
        assertTrue(get.body().contains("\"available\":5"));
    }

    @Test
    void stockWithoutAdminForbidden() throws Exception {
        HttpResponse<String> res = send("GET", "/admin/stock/42", null, false);
        assertEquals(403, res.statusCode());
        assertEquals("FORBIDDEN", json(res).get("code").getAsString());
    }

    @Test
    void unknownStockNotFound() throws Exception {
        HttpResponse<String> res = send("GET", "/admin/stock/999", null, true);
        assertEquals(404, res.statusCode());
        assertEquals("STOCK_NOT_FOUND", json(res).get("code").getAsString());
    }

    @Test
    void reserveHolds() throws Exception {
        setStock(43, 3);
        HttpResponse<String> res = reserve(1, 43, 2);
        assertEquals(200, res.statusCode());
        assertEquals("HELD", json(res).get("status").getAsString());
    }

    @Test
    void shortageOutOfStock() throws Exception {
        setStock(44, 1);
        HttpResponse<String> res = reserve(2, 44, 5);
        assertEquals(409, res.statusCode());
        assertEquals("OUT_OF_STOCK", json(res).get("code").getAsString());
    }

    @Test
    void sameOrderTwiceDuplicate() throws Exception {
        setStock(45, 10);
        assertEquals(200, reserve(3, 45, 1).statusCode());

        HttpResponse<String> second = reserve(3, 45, 1);
        assertEquals(409, second.statusCode());
        assertEquals("DUPLICATE_ID", json(second).get("code").getAsString());
    }

    @Test
    void confirmThenConfirmAgain() throws Exception {
        setStock(46, 5);
        assertEquals(200, reserve(4, 46, 2).statusCode());

        HttpResponse<String> first = send("PUT", "/internal/reservations/4/confirm", null, false);
        assertEquals(200, first.statusCode());
        assertEquals("CONFIRMED", json(first).get("status").getAsString());

        HttpResponse<String> again = send("PUT", "/internal/reservations/4/confirm", null, false);
        assertEquals(409, again.statusCode());
        assertEquals("CONFLICT", json(again).get("code").getAsString());
    }

    @Test
    void confirmUnknownOrderNotFound() throws Exception {
        HttpResponse<String> res = send("PUT", "/internal/reservations/999/confirm", null, false);
        assertEquals(404, res.statusCode());
        assertEquals("RESERVATION_NOT_FOUND", json(res).get("code").getAsString());
    }

    private static JsonObject json(HttpResponse<String> res) {
        return new Gson().fromJson(res.body(), JsonObject.class);
    }

    private void setStock(long bookId, int onHand) throws Exception {
        HttpResponse<String> res = send("PUT", "/admin/stock/" + bookId, "{\"onHand\":" + onHand + "}", true);
        assertEquals(200, res.statusCode());
    }

    private HttpResponse<String> reserve(long orderId, long bookId, int quantity) throws Exception {
        String body = String.format(
                "{\"orderId\":%d,\"items\":[{\"bookId\":%d,\"quantity\":%d}]}", orderId, bookId, quantity);
        return send("POST", "/internal/reservations", body, false);
    }
}