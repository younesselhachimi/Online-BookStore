package com.bookstore.auth;

import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.auth.model.Role;
import com.bookstore.auth.repository.*;
import com.bookstore.auth.service.TokenService;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

import java.net.URI;
import java.net.http.*;
import java.sql.*;
import java.time.*;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class AuthApiIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18")
            .withDatabaseName("auth_test").withInitScript("db/schema.sql");
    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private static final String CREDENTIALS = "{\"email\":\"customer@example.com\",\"password\":\"long bookstore password\"}";
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer server;
    private DatabaseConnection database;

    @BeforeEach
    void start() throws Exception {
        database = new DatabaseConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE refresh_sessions, session_families, sessions, users RESTART IDENTITY");
        }
        server = AuthApplication.start(database, 0, Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(30));
    }

    @AfterEach
    void stop() { if (server != null) server.stop(0); }

    @Test
    void registersLogsInValidatesAndRejectsExpiredAndDeletedUsers() throws Exception {
        var registration = request("POST", "/auth/register", CREDENTIALS, "application/json", 201);
        assertEquals(1, registration.size());
        long id = registration.get("userId").getAsLong();
        assertError(request("POST", "/auth/register", CREDENTIALS, "application/json", 409), "CONFLICT");
        var login = request("POST", "/auth/login", CREDENTIALS, "application/json; charset=utf-8", 200);
        assertEquals(6, login.size());
        assertEquals(id, login.get("userId").getAsLong());
        assertEquals("CUSTOMER", login.get("role").getAsString());
        String raw = login.get("token").getAsString();
        assertEquals(id, validateToken(raw, 200).get("userId").getAsLong());
        assertError(request("POST", "/auth/login", CREDENTIALS.replace("long bookstore password", "incorrect"),
                "application/json", 401), "UNAUTHENTICATED");
        var users = new PostgresUserRepository(database);
        String expired = new TokenService(users, new PostgresTokenRepository(database),
                Clock.fixed(NOW.minusSeconds(3600), ZoneOffset.UTC), Duration.ofMinutes(30)).issueToken(id);
        assertError(validateToken(expired, 401), "UNAUTHENTICATED");
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM users WHERE id = " + id);
        }
        assertError(validateToken(raw, 401), "UNAUTHENTICATED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{", "{}",
            "{\"email\":7,\"password\":\"long bookstore password\"}",
            "{\"email\":\"a@example.com\",\"password\":null}",
            "{\"email\":\"a@example.com\",\"password\":\"long bookstore password\",\"role\":\"ADMIN\"}",
            "{\"email\":\"a@example.com\",\"email\":\"b@example.com\",\"password\":\"long bookstore password\"}",
            "{\"email\":\"a@example.com\",\"password\":\"long bookstore password\",}",
            "{email:\"a@example.com\",password:\"long bookstore password\"}",
            "{\"email\":\"a@example.com\",\"password\":\"long bookstore password\"} true"})
    void rejectsBadJsonAndLeavesUsersUnchanged(String body) throws Exception {
        assertError(request("POST", "/auth/register", body, "application/json", 400), "INVALID_INPUT");
        assertError(request("POST", "/auth/login", body, "application/json", 400), "INVALID_INPUT");
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM users")) {
            assertTrue(result.next());
            assertEquals(0, result.getInt(1));
        }
    }

    @Test
    void refreshesRotatesRejectsReplayAndLogsOut() throws Exception {
        request("POST", "/auth/register", CREDENTIALS, "application/json", 201);
        var first = request("POST", "/auth/login", CREDENTIALS, "application/json", 200);
        String oldRefresh = first.get("refreshToken").getAsString();
        var second = refreshRequest("/auth/refresh", oldRefresh, 200);
        assertNotEquals(first.get("token"), second.get("token"));
        assertNotEquals(first.get("refreshToken"), second.get("refreshToken"));
        assertEquals(first.get("refreshExpiresAt"), second.get("refreshExpiresAt"));
        validateToken(second.get("token").getAsString(), 200);
        refreshRequest("/auth/refresh", oldRefresh, 401);
        validateToken(second.get("token").getAsString(), 401);
        refreshRequest("/auth/refresh", second.get("refreshToken").getAsString(), 401);
        var another = request("POST", "/auth/login", CREDENTIALS, "application/json", 200);
        refreshRequest("/auth/logout", another.get("refreshToken").getAsString(), 204);
        refreshRequest("/auth/logout", another.get("refreshToken").getAsString(), 204);
        validateToken(another.get("token").getAsString(), 401);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/auth/refresh", "/auth/logout"})
    void checksRefreshInputMethodsAndContentType(String path) throws Exception {
        request("GET", path, "", "", 405);
        request("POST", path, "{}", "text/plain", 415);
        for (String body : new String[]{"", "null", "[]", "{}", "{\"refreshToken\":null}",
                "{\"refreshToken\":\"x\",\"refreshToken\":\"y\"}", "{\"token\":\"x\"}"}) {
            request("POST", path, body, "application/json", 400);
        }
        refreshRequest(path, "bad", 401);
        if (path.endsWith("refresh")) refreshRequest(path, "A".repeat(43), 401);
    }

    private JsonObject refreshRequest(String path, String token, int status) throws Exception {
        return request("POST", path, new Gson().toJson(Map.of("refreshToken", token)), "application/json", status);
    }

    @ParameterizedTest
    @CsvSource({"GET,/health,200", "GET,/auth/register,405", "POST,/health,405",
            "POST,/auth/register/,404", "POST,/unknown,404"})
    void checksPathsAndMethods(String method, String path, int status) throws Exception {
        request(method, path, CREDENTIALS, "application/json", status);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "text/plain"})
    void requiresJsonContentType(String contentType) throws Exception {
        assertError(request("POST", "/auth/register", CREDENTIALS, contentType, 415), "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void returnsGeneric503WhenTheDatabaseFails() throws Exception {
        server.stop(0);
        DatabaseConnection broken = new DatabaseConnection(POSTGRES.getJdbcUrl(), "test", "test") {
            @Override public Connection getConnection() throws SQLException { throw new SQLException("Private database details"); }
        };
        server = AuthApplication.start(broken, 0);
        assertError(request("GET", "/health", "", "", 503), "SERVICE_UNAVAILABLE");
        assertError(request("POST", "/auth/register", CREDENTIALS, "application/json", 503), "SERVICE_UNAVAILABLE");
        assertError(request("POST", "/auth/login", CREDENTIALS, "application/json", 503), "SERVICE_UNAVAILABLE");
        assertError(validateToken("A".repeat(43), 503), "SERVICE_UNAVAILABLE");
    }

    @Test
    void treatsCorruptedStoredHashesAsInternalFailures() throws Exception {
        new PostgresUserRepository(database).add("customer@example.com", AuthTestRepositories.HASH, Role.CUSTOMER);
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE users SET password_hash = 'broken'");
        }
        assertError(request("POST", "/auth/login", CREDENTIALS, "application/json", 500), "INTERNAL_ERROR");
    }

    private JsonObject validateToken(String token, int status) throws Exception {
        return request("POST", "/internal/auth/validate", new Gson().toJson(Map.of("token", token)), "application/json", status);
    }

    private JsonObject request(String method, String path, String body, String contentType, int status) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + server.getAddress().getPort() + path))
                .timeout(Duration.ofSeconds(10)).header("X-Correlation-Id", "auth-http-test")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (!contentType.isEmpty()) builder.header("Content-Type", contentType);
        var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), response.body());
        assertEquals("auth-http-test", response.headers().firstValue("X-Correlation-Id").orElseThrow());
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
        assertFalse(response.body().contains("Private database details"));
        return response.body().isEmpty() ? new JsonObject() : JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private void assertError(JsonObject error, String code) {
        assertEquals(3, error.size());
        assertEquals(code, error.get("code").getAsString());
        assertEquals("auth-http-test", error.get("correlationId").getAsString());
    }
}
