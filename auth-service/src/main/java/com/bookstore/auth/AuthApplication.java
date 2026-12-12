package com.bookstore.auth;

import com.bookstore.auth.api.AuthHandler;
import com.bookstore.auth.config.DatabaseConnection;
import com.bookstore.auth.repository.*;
import com.bookstore.auth.service.*;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;

public final class AuthApplication {
    public static void main(String[] args) throws IOException {
        DatabaseConnection database = new DatabaseConnection(System.getenv("DB_URL"),
                System.getenv("DB_USER"), System.getenv("DB_PASSWORD"));
        int port = Integer.parseInt(System.getenv().getOrDefault("AUTH_PORT", "8083"));
        HttpServer server = start(database, port);
        System.out.println("Auth listening on port " + server.getAddress().getPort());
    }

    public static HttpServer start(DatabaseConnection database, int port) throws IOException {
        return start(database, port, Clock.systemUTC(), Duration.ofMinutes(30));
    }

    public static HttpServer start(DatabaseConnection database, int port, Clock clock,
                                   Duration lifetime) throws IOException {
        UserRepository users = new PostgresUserRepository(database);
        TokenService tokens = new TokenService(users, new PostgresTokenRepository(database),
                new PostgresRefreshTokenRepository(database), clock, lifetime);
        AuthService auth = new AuthService(users, new Pbkdf2PasswordHasher(), tokens);
        Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).create();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new AuthHandler(auth, tokens, database, gson));
        server.start();
        return server;
    }
}
