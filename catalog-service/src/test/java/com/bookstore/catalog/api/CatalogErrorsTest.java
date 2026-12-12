package com.bookstore.catalog.api;

import com.bookstore.catalog.CatalogApplication;
import com.bookstore.catalog.config.DatabaseConnection;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogErrorsTest {

    private final HttpClient client = HttpClient.newHttpClient();
    private DatabaseConnection database;
    private HttpServer server;

    @BeforeEach
    void startServer() throws Exception {
        database = mock(DatabaseConnection.class);
        when(database.getConnection()).thenThrow(new SQLException("Private database details"));
        server = CatalogApplication.start(database, 0);
    }

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /books?authorId=abc, 400, INVALID_INPUT",
            "GET, /books/0, 400, INVALID_INPUT",
            "GET, /unknown, 404, ROUTE_NOT_FOUND",
            "POST, /books, 405, METHOD_NOT_ALLOWED",
            "POST, /admin/books, 403, FORBIDDEN",
            "GET, /health, 503, SERVICE_UNAVAILABLE",
            "GET, /books, 503, SERVICE_UNAVAILABLE",
            "GET, /books/42, 503, SERVICE_UNAVAILABLE",
            "GET, /authors, 503, SERVICE_UNAVAILABLE",
            "GET, /categories, 503, SERVICE_UNAVAILABLE"
    })
    void returnsSharedErrorsAndPreservesCorrelation(String method, String path, int status,
                                                    String code) throws Exception {
        var response = request(method, path, "order-request-123");
        assertEquals(status, response.statusCode());
        assertError(response, code, "order-request-123");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "invalid id", "bad/id"})
    void createsAnIdWhenMissingOrInvalid(String supplied) throws Exception {
        var response = request("GET", "/unknown", supplied);
        String id = response.headers().firstValue("X-Correlation-Id").orElseThrow();
        assertDoesNotThrow(() -> UUID.fromString(id));
        assertError(response, "ROUTE_NOT_FOUND", id);
    }

    @Test
    void healthSuccessAlsoReturnsCorrelation() throws Exception {
        doReturn(mock(Connection.class)).when(database).getConnection();
        var response = request("GET", "/health", "health-123");
        assertEquals(200, response.statusCode());
        assertEquals("", response.body());
        assertEquals("health-123", response.headers().firstValue("X-Correlation-Id").orElseThrow());
    }

    @Test
    void healthDoesNotSendSuccessIfClosingTheConnectionFails() throws Exception {
        Connection connection = mock(Connection.class);
        doThrow(new SQLException("Private close details")).when(connection).close();
        doReturn(connection).when(database).getConnection();
        var response = request("GET", "/health", "health-close-123");
        assertEquals(503, response.statusCode());
        assertError(response, "SERVICE_UNAVAILABLE", "health-close-123");
    }

    @Test
    void unexpectedProgrammingErrorsRemainInternalErrors() throws Exception {
        doThrow(new IllegalStateException("Private internal details")).when(database).getConnection();
        var response = request("GET", "/books", "bug-123");
        assertEquals(500, response.statusCode());
        assertError(response, "INTERNAL_ERROR", "bug-123");
    }

    private HttpResponse<String> request(String method, String path, String id) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:"
                + server.getAddress().getPort() + path)).timeout(Duration.ofSeconds(5))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (id != null) request.header("X-Correlation-Id", id);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertError(HttpResponse<String> response, String code, String id) {
        var error = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(3, error.size());
        assertEquals(code, error.get("code").getAsString());
        assertFalse(error.get("message").getAsString().isBlank());
        assertEquals(id, error.get("correlationId").getAsString());
        assertEquals(id, response.headers().firstValue("X-Correlation-Id").orElseThrow());
        assertFalse(response.body().contains("Private"));
    }
}
