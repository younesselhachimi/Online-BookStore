package com.bookstore.inventory.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.bookstore.inventory.InventoryApplication;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mysql.cj.jdbc.MysqlDataSource;
import com.sun.net.httpserver.HttpServer;

@Testcontainers
class InventoryProviderContractIT {
    private static final Path MAPPINGS = Path.of("..", "contracts", "inventory-api", "mappings")
            .toAbsolutePath().normalize();

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0").withInitScript("db/schema.sql");

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Gson GSON = new Gson();
    private static MysqlDataSource database;
    private static HttpServer server;
    private static String baseUrl;

    @BeforeAll
    static void start() throws IOException {
        database = new MysqlDataSource();
        database.setURL(MYSQL.getJdbcUrl());
        database.setUser(MYSQL.getUsername());
        database.setPassword(MYSQL.getPassword());
        server = InventoryApplication.start(database, 0);
        baseUrl = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    @TestFactory
    Stream<DynamicTest> realInventoryHonoursEveryContract() throws IOException {
        List<Path> contracts;
        try (Stream<Path> files = Files.list(MAPPINGS)) {
            contracts = files.filter(file -> file.toString().endsWith(".json")).sorted().toList();
        }
        assertFalse(contracts.isEmpty(), "No contract found in " + MAPPINGS);
        return contracts.stream()
                .map(file -> DynamicTest.dynamicTest(file.getFileName().toString(), () -> verify(read(file))));
    }

    private void verify(JsonObject contract) throws Exception {
        resetDatabase();
        prepare(contract.getAsJsonObject("metadata").getAsJsonObject("given"));

        JsonObject request = contract.getAsJsonObject("request");
        JsonObject expected = contract.getAsJsonObject("response");
        HttpResponse<String> response = send(request.get("method").getAsString(),
                request.get("url").getAsString(), body(request), false);

        assertEquals(expected.get("status").getAsInt(), response.statusCode(), response.body());
        JsonObject actual = GSON.fromJson(response.body(), JsonObject.class);
        for (Map.Entry<String, JsonElement> field : expected.getAsJsonObject("jsonBody").entrySet())
            assertEquals(field.getValue(), actual.get(field.getKey()), "Field " + field.getKey());
    }

    private void prepare(JsonObject given) throws Exception {
        for (JsonElement stock : given.getAsJsonArray("stock")) {
            JsonObject item = stock.getAsJsonObject();
            String body = "{\"onHand\":" + item.get("onHand").getAsInt() + "}";
            HttpResponse<String> response = send("PUT", "/admin/stock/" + item.get("bookId").getAsLong(), body, true);
            assertEquals(200, response.statusCode(), "Could not prepare stock: " + response.body());
        }
        for (JsonElement reservation : given.getAsJsonArray("reservations")) {
            HttpResponse<String> response = send("POST", "/internal/reservations", GSON.toJson(reservation), false);
            assertEquals(200, response.statusCode(), "Could not prepare reservation: " + response.body());
        }
    }

    private static String body(JsonObject request) {
        if (!request.has("bodyPatterns"))
            return null;
        JsonElement json = request.getAsJsonArray("bodyPatterns").get(0).getAsJsonObject().get("equalToJson");
        return GSON.toJson(json);
    }

    private static void resetDatabase() throws Exception {
        try (Connection connection = database.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM reservation_items");
            statement.executeUpdate("DELETE FROM reservations");
            statement.executeUpdate("DELETE FROM stock");
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return GSON.fromJson(Files.readString(file), JsonObject.class);
    }

    private static HttpResponse<String> send(String method, String path, String body, boolean admin)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (admin)
            request.header("X-User-Id", "1").header("X-User-Role", "ADMIN");
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
