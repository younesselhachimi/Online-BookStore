package com.bookstore.auth.api;

import com.bookstore.auth.api.AuthMessages.*;
import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.auth.exception.*;
import com.bookstore.auth.model.*;
import com.bookstore.auth.service.*;
import com.google.gson.Gson;
import com.google.gson.stream.*;
import com.sun.net.httpserver.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

public final class AuthHandler implements HttpHandler {
    private static final String CORRELATION = "X-Correlation-Id";
    private final AuthService auth;
    private final TokenService tokens;
    private final DatabaseConnection database;
    private final Gson gson;

    public AuthHandler(AuthService auth, TokenService tokens, DatabaseConnection database, Gson gson) {
        this.auth = auth;
        this.tokens = tokens;
        this.database = database;
        this.gson = gson;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String supplied = exchange.getRequestHeaders().getFirst(CORRELATION);
        String id = supplied != null && supplied.matches("[A-Za-z0-9._-]{1,128}")
                ? supplied : UUID.randomUUID().toString();
        exchange.getResponseHeaders().set(CORRELATION, id);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        try {
            String path = exchange.getRequestURI().getRawPath();
            boolean health = path.equals("/health");
            boolean register = path.equals("/auth/register");
            boolean login = path.equals("/auth/login");
            boolean validate = path.equals("/internal/auth/validate");
            boolean refresh = path.equals("/auth/refresh");
            boolean logout = path.equals("/auth/logout");
            if (!health && !register && !login && !validate && !refresh && !logout) {
                error(exchange, 404, "ROUTE_NOT_FOUND", "Route not found");
                return;
            }
            String method = health ? "GET" : "POST";
            if (!method.equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", method);
                error(exchange, 405, "METHOD_NOT_ALLOWED", "Method not allowed");
                return;
            }
            if (health) {
                try (Connection ignored = database.getConnection()) { }
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            if (contentType == null || !contentType.split(";", 2)[0].strip()
                    .equalsIgnoreCase("application/json")) {
                error(exchange, 415, "UNSUPPORTED_MEDIA_TYPE", "Content-Type must be application/json");
                return;
            }
            Map<String, String> body;
            try {
                body = readStrings(exchange, validate ? Set.of("token") : refresh || logout
                        ? Set.of("refreshToken") : Set.of("email", "password"));
            } catch (IllegalArgumentException exception) {
                error(exchange, 400, "INVALID_INPUT", "Invalid Auth request");
                return;
            }
            if (refresh) {
                json(exchange, 200, LoginResponse.from(tokens.refreshToken(body.get("refreshToken"))));
            } else if (logout) {
                tokens.logout(body.get("refreshToken"));
                exchange.sendResponseHeaders(204, -1);
            } else if (validate) {
                TokenRequest request = new TokenRequest(body.get("token"));
                AuthenticatedUser identity = tokens.validateToken(request.token());
                json(exchange, 200, new IdentityResponse(identity.userId(), identity.role()));
            } else {
                CredentialsRequest request = new CredentialsRequest(body.get("email"), body.get("password"));
                char[] password = request.password().toCharArray();
                try {
                    if (register) {
                        User user;
                        try {
                            user = auth.register(request.email(), password);
                        } catch (IllegalArgumentException exception) {
                            error(exchange, 400, "INVALID_INPUT", "Invalid registration input");
                            return;
                        }
                        json(exchange, 201, new RegisterResponse(user.id()));
                    } else {
                        SessionResult result = auth.login(request.email(), password);
                        json(exchange, 200, LoginResponse.from(result));
                    }
                } finally {
                    Arrays.fill(password, '\0');
                }
            }
        } catch (EmailAlreadyUsedException exception) {
            error(exchange, 409, "CONFLICT", "Email already registered");
        } catch (AuthenticationException exception) {
            error(exchange, 401, "UNAUTHENTICATED", exception.getMessage());
        } catch (SQLException exception) {
            failure(exchange, exception, true);
        } catch (RuntimeException exception) {
            boolean sqlFailure = false;
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException) { sqlFailure = true; break; }
            }
            failure(exchange, exception, sqlFailure);
        } finally {
            exchange.close();
        }
    }

    private Map<String, String> readStrings(HttpExchange exchange, Set<String> allowed) throws IOException {
        Map<String, String> fields = new HashMap<>();
        try (JsonReader reader = gson.newJsonReader(new InputStreamReader(
                exchange.getRequestBody(), StandardCharsets.UTF_8))) {
            if (reader.peek() != JsonToken.BEGIN_OBJECT) throw new IllegalArgumentException();
            reader.beginObject();
            while (reader.hasNext()) {
                String field = reader.nextName();
                if (!allowed.contains(field) || fields.containsKey(field)
                        || reader.peek() != JsonToken.STRING) throw new IllegalArgumentException();
                fields.put(field, reader.nextString());
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT || !fields.keySet().equals(allowed)) {
                throw new IllegalArgumentException();
            }
            return fields;
        } catch (MalformedJsonException | EOFException exception) {
            throw new IllegalArgumentException("Malformed JSON", exception);
        }
    }

    private void failure(HttpExchange exchange, Exception exception, boolean sql) throws IOException {
        System.err.println("Auth request " + exchange.getResponseHeaders().getFirst(CORRELATION) + " failed");
        exception.printStackTrace(System.err);
        error(exchange, sql ? 503 : 500, sql ? "SERVICE_UNAVAILABLE" : "INTERNAL_ERROR",
                sql ? "Auth is temporarily unavailable" : "Could not process Auth request");
    }

    private void error(HttpExchange exchange, int status, String code, String message) throws IOException {
        json(exchange, status, new ErrorResponse(code, message,
                exchange.getResponseHeaders().getFirst(CORRELATION)));
    }

    private void json(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] body = gson.toJson(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
