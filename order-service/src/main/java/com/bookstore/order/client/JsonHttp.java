package com.bookstore.order.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import com.bookstore.order.exception.ServiceUnavailableException;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;

final class JsonHttp {
    private record ErrorBody(String code) { }

    private final HttpClient http;
    private final String baseUrl;
    private final Duration timeout;
    private final Gson gson = new Gson();

    JsonHttp(HttpClient http, String baseUrl, Duration timeout) {
        if (http == null || baseUrl == null || baseUrl.isBlank() || timeout == null)
            throw new IllegalArgumentException("HTTP client, base URL and timeout are required.");
        this.http = http;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeout = timeout;
    }

    HttpResponse<String> get(String path) {
        return send(request(path).GET());
    }

    HttpResponse<String> post(String path, Object body) {
        return send(request(path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body))));
    }

    HttpResponse<String> put(String path) {
        return send(request(path).PUT(HttpRequest.BodyPublishers.noBody()));
    }

    void requireOk(HttpResponse<String> response) {
        if (response.statusCode() != 200)
            throw unexpected(response);
    }

    <T> T read(HttpResponse<String> response, Class<T> type) {
        try {
            T value = gson.fromJson(response.body(), type);
            if (value == null)
                throw unexpected(response);
            return value;
        } catch (JsonParseException e) {
            throw new ServiceUnavailableException("Unreadable answer from " + response.uri(), e);
        }
    }

    String errorCode(HttpResponse<String> response) {
        try {
            ErrorBody body = gson.fromJson(response.body(), ErrorBody.class);
            return body == null || body.code() == null ? "" : body.code();
        } catch (JsonParseException e) {
            return "";
        }
    }

    ServiceUnavailableException unexpected(HttpResponse<String> response) {
        return new ServiceUnavailableException(
                "Unexpected answer " + response.statusCode() + " from " + response.uri());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(timeout)
                .header("Accept", "application/json");
    }

    private HttpResponse<String> send(HttpRequest.Builder builder) {
        HttpRequest request = builder.build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ServiceUnavailableException("No answer from " + request.uri(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Interrupted while calling " + request.uri(), e);
        }
    }
}
