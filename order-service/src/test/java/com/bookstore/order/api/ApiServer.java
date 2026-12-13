package com.bookstore.order.api;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

final class ApiServer implements AutoCloseable {
    private static final Gson GSON = new Gson();

    private final HttpServer server;
    private final HttpClient http = HttpClient.newHttpClient();
    private final String baseUrl;

    private ApiServer(HttpServer server) {
        this.server = server;
        this.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    static ApiServer start(Map<String, HttpHandler> contexts) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            contexts.forEach(server::createContext);
            server.start();
            return new ApiServer(server);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String[] customer(long userId) {
        return new String[] {"X-User-Id", Long.toString(userId), "X-User-Role", "CUSTOMER"};
    }

    static String[] admin(long userId) {
        return new String[] {"X-User-Id", Long.toString(userId), "X-User-Role", "ADMIN"};
    }

    HttpResponse<String> send(String method, String path, String body, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(2))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        for (int i = 0; i < headers.length; i += 2)
            if (!headers[i + 1].isEmpty())
                request.header(headers[i], headers[i + 1]);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    static JsonObject object(HttpResponse<String> response) {
        return GSON.fromJson(response.body(), JsonObject.class);
    }

    static JsonArray array(HttpResponse<String> response) {
        return GSON.fromJson(response.body(), JsonArray.class);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
