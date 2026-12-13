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

class GatewayClientTest extends ClientHttpFixture {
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

}
