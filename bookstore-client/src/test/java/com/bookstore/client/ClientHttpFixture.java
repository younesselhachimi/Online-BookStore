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

/** Shared local HTTP fixture; each test gets an independent server. */
abstract class ClientHttpFixture {
    protected static final String LOGIN = new Gson().toJson(Map.of("token", "A".repeat(43), "refreshToken", "R".repeat(43),
            "userId", 7, "role", "ADMIN", "expiresAt", "2030-01-01T12:30:00Z", "refreshExpiresAt", "2030-01-08T12:00:00Z"));
    protected HttpServer server;
    protected GatewayClient gateway;
    protected int status = 200;
    protected String response = LOGIN;
    protected String receivedMethod, receivedPath, receivedBody, receivedToken, receivedType;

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

}
