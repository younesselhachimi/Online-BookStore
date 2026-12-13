package com.bookstore.client;

import com.bookstore.client.api.GatewayClient;
import com.bookstore.client.api.AuthApi;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.model.ClientSession.LoginResponse;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class GatewayClientTest {
    private static final String LOGIN = new Gson().toJson(Map.of("token", "A".repeat(43), "refreshToken", "R".repeat(43),
            "userId", 7, "role", "ADMIN", "expiresAt", "2030-01-01T12:30:00Z", "refreshExpiresAt", "2030-01-08T12:00:00Z"));
    private HttpServer server;
    private GatewayClient gateway;
    private int status = 200;
    private String response = LOGIN;
    private String receivedMethod, receivedPath, receivedBody, receivedToken, receivedType;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            try {
                receivedMethod = exchange.getRequestMethod();
                receivedPath = exchange.getRequestURI().toString();
                receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                receivedToken = exchange.getRequestHeaders().getFirst("Authorization");
                receivedType = exchange.getRequestHeaders().getFirst("Content-Type");
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                exchange.getResponseHeaders().set("X-Correlation-Id", "client-test");
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length);
                if (status != 204) exchange.getResponseBody().write(bytes);
            } finally { exchange.close(); }
        });
        server.start();
        gateway = new GatewayClient(URI.create("http://localhost:" + server.getAddress().getPort()));
    }

    @AfterEach
    void stop() { if (server != null) server.stop(0); }

    @Test
    void logsInWithJsonAndRetainsTheCompleteSessionWithoutExposingTokens() throws Exception {
        var login = new AuthApi(gateway).login("customer@example.com", " mot de passe é ");
        assertEquals("POST", receivedMethod);
        assertEquals("/auth/login", receivedPath);
        assertEquals("application/json", receivedType);
        assertNull(receivedToken);
        assertEquals(" mot de passe é ", JsonParser.parseString(receivedBody).getAsJsonObject().get("password").getAsString());
        var session = new ClientSession();
        session.setSession(login);
        assertTrue(session.isAdmin());
        assertEquals(login.token(), session.getToken());
        assertEquals(login.refreshToken(), session.getRefreshToken());
        assertFalse(login.toString().contains(login.token()));
        assertFalse(login.toString().contains(login.refreshToken()));
        session.clear();
        assertNull(session.getToken());
        assertNull(session.getRefreshToken());
        assertFalse(session.isAdmin());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "[]", "{token:'invalid'}"})
    void rejectsInvalidLoginBodies(String body) {
        response = body;
        assertInvalidLoginResponse();
    }

    @ParameterizedTest
    @CsvSource(value = {"refreshToken|NULL", "role|\"SUPERUSER\"", "userId|0",
            "expiresAt|\"tomorrow\"", "expiresAt|\"2031-01-01T00:00:00Z\""}, delimiter = '|', nullValues = "NULL")
    void rejectsInvalidLoginFields(String field, String value) {
        JsonObject data = JsonParser.parseString(LOGIN).getAsJsonObject();
        if (value == null) data.remove(field);
        else data.add(field, JsonParser.parseString(value));
        response = data.toString();
        assertInvalidLoginResponse();
    }

    private void assertInvalidLoginResponse() {
        IOException error = assertThrows(IOException.class,
                () -> gateway.send("POST", "/auth/login", Map.of(), null, LoginResponse.class));
        assertFalse(error.getMessage().contains("A".repeat(43)));
    }

    @ParameterizedTest
    @CsvSource({"401,UNAUTHENTICATED", "503,SERVICE_UNAVAILABLE"})
    void preservesStructuredErrorStatusCodeAndCorrelation(int httpStatus, String code) {
        status = httpStatus;
        response = new Gson().toJson(Map.of("code", code, "message", "Request failed", "correlationId", "server-trace"));
        var error = assertThrows(GatewayClient.GatewayException.class,
                () -> gateway.send("POST", "/auth/login", Map.of(), null, LoginResponse.class));
        assertEquals(status, error.getStatusCode());
        assertEquals(code, error.getCode());
        assertEquals("server-trace", error.getCorrelationId());
    }

    @Test
    void preservesHttpFailuresWithNonJsonBodies() {
        status = 503;
        response = "Service unavailable";
        var error = assertThrows(GatewayClient.GatewayException.class,
                () -> gateway.send("POST", "/auth/login", Map.of(), null, LoginResponse.class));
        assertEquals(503, error.getStatusCode());
        assertEquals("client-test", error.getCorrelationId());
    }

    @Test
    void supportsBearerQueriesAndEmptySuccessfulResponses() throws Exception {
        response = "[]";
        gateway.send("GET", "/books?title=clean%20code", null, "A".repeat(43), JsonArray.class);
        assertEquals("/books?title=clean%20code", receivedPath);
        assertEquals("Bearer " + "A".repeat(43), receivedToken);
        status = 204;
        response = "";
        assertNull(gateway.send("POST", "/auth/logout", Map.of("refreshToken", "R".repeat(43)), null, Void.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://other.example/auth/login", "//other.example/auth/login", "/auth/login#fragment", "auth/login"})
    void refusesPathsOutsideTheGateway(String path) {
        assertThrows(IllegalArgumentException.class,
                () -> gateway.send("GET", path, null, "A".repeat(43), JsonObject.class));
        assertNull(receivedPath);
    }

    @Test
    void registrationReturnsTheGeneratedIdAndSendsOnlyCredentials() throws Exception {
        status = 201;
        response = "{\"userId\":12}";
        assertEquals(12, new AuthApi(gateway).register("customer@example.com", " long password é "));
        assertEquals("POST", receivedMethod);
        assertEquals("/auth/register", receivedPath);
        assertNull(receivedToken);
        var body = JsonParser.parseString(receivedBody).getAsJsonObject();
        assertEquals(2, body.size());
        assertEquals("customer@example.com", body.get("email").getAsString());
        assertEquals(" long password é ", body.get("password").getAsString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "[]", "{\"userId\":0}", "{\"userId\":-1}"})
    void rejectsInvalidRegistrationResponses(String body) {
        status = 201;
        response = body;
        assertThrows(IOException.class, () -> new AuthApi(gateway).register("customer@example.com", "long password"));
    }

    @Test
    void authApiRejectsAnEmptyLoginResponse() {
        status = 204;
        response = "";
        assertThrows(IOException.class, () -> new AuthApi(gateway).login("customer@example.com", "password"));
    }

    @Test
    void logoutSendsTheRefreshTokenAndReportsRevocationFailures() throws Exception {
        status = 204;
        response = "";
        var auth = new AuthApi(gateway);
        auth.logout("R".repeat(43));
        assertEquals("POST", receivedMethod);
        assertEquals("/auth/logout", receivedPath);
        assertNull(receivedToken);
        var body = JsonParser.parseString(receivedBody).getAsJsonObject();
        assertEquals(1, body.size());
        assertEquals("R".repeat(43), body.get("refreshToken").getAsString());
        status = 503;
        response = "Service unavailable";
        assertEquals(503, assertThrows(GatewayClient.GatewayException.class,
                () -> auth.logout("R".repeat(43))).getStatusCode());
    }
}
