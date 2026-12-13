package com.bookstore.e2e;

import com.bookstore.auth.AuthApplication;
import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.catalog.CatalogApplication;
import com.bookstore.gateway.GatewayApplication;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

import java.net.URI;
import java.net.http.*;
import java.sql.*;
import java.time.*;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Real HTTP services and isolated databases; no JavaFX or Auth/Catalog stubs. */
@Testcontainers
class GatewayAuthRefreshIT {
    @Container
    static final PostgreSQLContainer<?> AUTH_DB = new PostgreSQLContainer<>("postgres:18")
            .withDatabaseName("auth_e2e").withInitScript("auth-db/db/schema.sql");
    @Container
    static final PostgreSQLContainer<?> CATALOG_DB = new PostgreSQLContainer<>("postgres:18")
            .withDatabaseName("catalog_e2e").withInitScript("catalog-db/db/schema.sql");
    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private static final String CREDENTIALS = "{\"email\":\"customer@example.com\",\"password\":\"long bookstore password\"}";
    private static final String BOOK = "{\"title\":\"Flow book\",\"authorId\":1,\"categoryId\":1,\"priceInCentimes\":12000}";
    private final HttpClient client = HttpClient.newHttpClient();
    private final Gson gson = new Gson();
    private final TestClock clock = new TestClock(NOW);
    private HttpServer auth, catalog, gateway;

    @BeforeEach
    void start() throws Exception {
        try (Connection connection = AUTH_DB.createConnection(""); Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE refresh_sessions, session_families, sessions, users RESTART IDENTITY");
        }
        try (Connection connection = CATALOG_DB.createConnection(""); Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE books, authors, categories RESTART IDENTITY");
            statement.executeUpdate("INSERT INTO authors(name) VALUES ('Test author')");
            statement.executeUpdate("INSERT INTO categories(name) VALUES ('Programming')");
        }
        auth = AuthApplication.start(new DatabaseConnection(AUTH_DB.getJdbcUrl(), AUTH_DB.getUsername(),
                AUTH_DB.getPassword()), 0, clock, Duration.ofMinutes(30));
        catalog = CatalogApplication.start(new com.bookstore.catalog.config.DatabaseConnection(
                CATALOG_DB.getJdbcUrl(), CATALOG_DB.getUsername(), CATALOG_DB.getPassword()), 0);
        gateway = GatewayApplication.start(address(catalog), address(auth), 0);
    }

    @AfterEach
    void stop() {
        if (gateway != null) gateway.stop(0);
        if (catalog != null) catalog.stop(0);
        if (auth != null) auth.stop(0);
    }

    @Test
    void registersChecksRolesExpiresRefreshesAndWritesThroughGateway() throws Exception {
        var registration = request("POST", "/auth/register", CREDENTIALS, null, 201);
        var original = login();
        assertEquals(registration.getAsJsonObject().get("userId"), original.get("userId"));
        assertEquals("CUSTOMER", original.get("role").getAsString());
        write(original, 403); // Spoofed ADMIN headers below must not grant access.
        assertBookCount(0);
        promoteToAdmin(); // Controlled staff setup, never public registration.
        write(original, 201); // Auth reads the user's current role.
        clock.advance(Duration.ofMinutes(30));
        write(original, 401);
        assertBookCount(1);
        var renewed = refresh(original, 200);
        assertNotEquals(original.get("token"), renewed.get("token"));
        assertNotEquals(original.get("refreshToken"), renewed.get("refreshToken"));
        assertEquals(original.get("refreshExpiresAt"), renewed.get("refreshExpiresAt"));
        assertEquals("ADMIN", renewed.get("role").getAsString());
        write(renewed, 201);
        assertBookCount(2);
        var books = request("GET", "/books", "", null, 200).getAsJsonArray();
        assertEquals(2, books.size());
        assertEquals("Flow book", books.get(0).getAsJsonObject().get("title").getAsString());
        request("POST", "/internal/auth/validate", "{}", null, 404);
    }

    @Test
    void replayRevokesTheRotatedLoginAndPreservesAnIndependentLogin() throws Exception {
        registerAdmin();
        var original = login();
        var independent = login();
        var renewed = refresh(original, 200);
        write(renewed, 201);
        refresh(original, 401);
        write(original, 401);
        write(renewed, 401);
        refresh(renewed, 401);
        assertBookCount(1);
        write(independent, 201);
        assertBookCount(2);
    }

    @Test
    void logoutRevokesAccessAndRefreshThroughGateway() throws Exception {
        registerAdmin();
        var original = login();
        var renewed = refresh(original, 200);
        String body = refreshBody(renewed);
        request("POST", "/auth/logout", body, null, 204);
        request("POST", "/auth/logout", body, null, 204);
        write(renewed, 401);
        refresh(renewed, 401);
        assertBookCount(0);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void checksTheRefreshDeadlineThroughGateway(long seconds) throws Exception {
        registerAdmin();
        var original = login();
        clock.advance(Duration.ofDays(7).plusSeconds(seconds));
        if (seconds < 0) {
            var renewed = refresh(original, 200);
            assertEquals(original.get("refreshExpiresAt"), renewed.get("expiresAt"));
            write(renewed, 201);
        } else {
            refresh(original, 401);
            write(original, 401);
            assertBookCount(0);
        }
    }

    private void registerAdmin() throws Exception {
        request("POST", "/auth/register", CREDENTIALS, null, 201);
        promoteToAdmin();
    }

    private void promoteToAdmin() throws SQLException {
        try (Connection connection = AUTH_DB.createConnection(""); PreparedStatement statement = connection.prepareStatement(
                "UPDATE users SET role = 'ADMIN' WHERE email = ?")) {
            statement.setString(1, "customer@example.com");
            assertEquals(1, statement.executeUpdate());
        }
    }

    private JsonObject login() throws Exception {
        return request("POST", "/auth/login", CREDENTIALS, null, 200).getAsJsonObject();
    }

    private JsonObject refresh(JsonObject pair, int status) throws Exception {
        return request("POST", "/auth/refresh", refreshBody(pair), null, status).getAsJsonObject();
    }

    private String refreshBody(JsonObject pair) {
        return gson.toJson(Map.of("refreshToken", pair.get("refreshToken").getAsString()));
    }

    private void write(JsonObject pair, int status) throws Exception {
        var response = request("POST", "/admin/books", BOOK, pair.get("token").getAsString(), status);
        if (status == 201) assertEquals("Flow book", response.getAsJsonObject().get("title").getAsString());
    }

    private void assertBookCount(int expected) throws SQLException {
        try (Connection connection = CATALOG_DB.createConnection(""); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM books")) {
            assertTrue(result.next());
            assertEquals(expected, result.getInt(1));
        }
    }

    private JsonElement request(String method, String path, String body, String token, int status) throws Exception {
        var builder = HttpRequest.newBuilder(address(gateway).resolve(path)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").header("X-Correlation-Id", "refresh-e2e")
                .header("X-User-Id", "999").header("X-User-Role", "ADMIN")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), "Unexpected status for " + method + " " + path);
        assertEquals("refresh-e2e", response.headers().firstValue("X-Correlation-Id").orElseThrow());
        if (path.startsWith("/auth/")) assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
        JsonElement parsed = response.body().isEmpty() ? JsonNull.INSTANCE : JsonParser.parseString(response.body());
        if (status >= 400) {
            assertEquals("refresh-e2e", parsed.getAsJsonObject().get("correlationId").getAsString());
            assertEquals(status == 401 ? "UNAUTHENTICATED" : status == 403 ? "FORBIDDEN" : "ROUTE_NOT_FOUND",
                    parsed.getAsJsonObject().get("code").getAsString());
        }
        return parsed;
    }

    private static URI address(HttpServer server) {
        return URI.create("http://localhost:" + server.getAddress().getPort());
    }

    // Shared, controlled time for the HTTP server; no sleeps or worker-thread test code.
    private static final class TestClock extends Clock {
        private final Instant[] time;
        private final ZoneId zone;
        TestClock(Instant now) { this(new Instant[]{now}, ZoneOffset.UTC); }
        private TestClock(Instant[] time, ZoneId zone) { this.time = time; this.zone = zone; }
        void advance(Duration duration) { synchronized (time) { time[0] = time[0].plus(duration); } }
        @Override public Instant instant() { synchronized (time) { return time[0]; } }
        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId zone) { return new TestClock(time, zone); }
    }
}
