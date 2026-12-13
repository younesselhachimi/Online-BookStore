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

class AuthApiTest extends ClientHttpFixture {
    @Test
    void loginPreservesCredentialsAndReturnsIdentity() throws Exception {
        var login = new AuthApi(gateway).login("customer@example.com", " mot de passe é ");
        assertEquals("POST", receivedMethod);
        assertEquals("/auth/login", receivedPath);
        assertEquals("application/json", receivedType);
        assertNull(receivedToken);
        assertEquals(" mot de passe é ", JsonParser.parseString(receivedBody).getAsJsonObject().get("password").getAsString());
        assertEquals(7, login.userId());
        assertEquals("ADMIN", login.role());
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
