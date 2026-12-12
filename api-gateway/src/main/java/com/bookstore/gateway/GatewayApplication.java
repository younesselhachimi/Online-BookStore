package com.bookstore.gateway;

import com.bookstore.gateway.routing.GatewayHandler;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

public class GatewayApplication {

    public static void main(String[] args) throws IOException {
        URI catalog = URI.create(System.getenv().getOrDefault(
                "CATALOG_URL", "http://localhost:8081"));
        int port = Integer.parseInt(System.getenv().getOrDefault("GATEWAY_PORT", "8080"));
        HttpServer server = start(catalog, port);
        System.out.println("Gateway listening on port " + server.getAddress().getPort());
    }

    public static HttpServer start(URI catalog, int port) throws IOException {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        GatewayHandler handler = new GatewayHandler(catalog, client, new Gson());
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", handler);
        server.start();
        return server;
    }
}
