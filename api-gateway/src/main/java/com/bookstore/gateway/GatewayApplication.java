package com.bookstore.gateway;

import com.bookstore.gateway.routing.GatewayHandler;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

public final class GatewayApplication {
    public static void main(String[] args) throws IOException {
        URI catalog = URI.create(System.getenv().getOrDefault("CATALOG_URL", "http://localhost:8081"));
        URI auth = URI.create(System.getenv().getOrDefault("AUTH_URL", "http://localhost:8083"));
        URI inventory = URI.create(System.getenv().getOrDefault("INVENTORY_URL", "http://localhost:8082"));
        URI order = URI.create(System.getenv().getOrDefault("ORDER_URL", "http://localhost:8084"));
        int port = Integer.parseInt(System.getenv().getOrDefault("GATEWAY_PORT", "8080"));
        HttpServer server = start(catalog, auth, inventory, order, port);
        System.out.println("Gateway listening on port " + server.getAddress().getPort());
    }

    public static HttpServer start(URI catalog, int port) throws IOException {
        return start(catalog, URI.create("http://localhost:8083"), port);
    }

    public static HttpServer start(URI catalog, URI auth, int port) throws IOException {
        return start(catalog, auth, URI.create("http://localhost:8082"), port);
    }

    public static HttpServer start(URI catalog, URI auth, URI inventory, int port) throws IOException {
        return start(catalog, auth, inventory, URI.create("http://localhost:8084"), port);
    }

    public static HttpServer start(URI catalog, URI auth, URI inventory, URI order, int port) throws IOException {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).create();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new GatewayHandler(catalog, auth, inventory, order, client, gson));
        server.start();
        return server;
    }
}
