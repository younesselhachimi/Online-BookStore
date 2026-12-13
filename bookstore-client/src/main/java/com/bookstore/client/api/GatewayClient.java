package com.bookstore.client.api;

import com.google.gson.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;

public final class GatewayClient {
    private final URI baseUri;
    private final Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();

    public GatewayClient(URI baseUri) {
        if (baseUri == null || baseUri.getHost() == null
                || !("http".equalsIgnoreCase(baseUri.getScheme()) || "https".equalsIgnoreCase(baseUri.getScheme()))
                || baseUri.getRawUserInfo() != null || baseUri.getRawQuery() != null || baseUri.getRawFragment() != null
                || !(baseUri.getRawPath().isEmpty() || baseUri.getRawPath().equals("/"))) {
            throw new IllegalArgumentException("Gateway URL must contain only its address");
        }
        this.baseUri = baseUri;
    }

    public <T> T send(String method, String path, Object body, String token, Class<T> responseType)
            throws IOException, InterruptedException {
        if (path == null || !path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalArgumentException("Expected a Gateway path such as /auth/login");
        }
        URI relative = URI.create(path);
        if (relative.isAbsolute() || relative.getRawAuthority() != null || relative.getRawFragment() != null) {
            throw new IllegalArgumentException("Expected a path within Gateway");
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(baseUri.resolve(relative))
                .timeout(Duration.ofSeconds(10)).header("Accept", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body == null) request.method(method, HttpRequest.BodyPublishers.noBody());
        else request.header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(gson.toJson(body)));

        HttpResponse<String> response = httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            String correlation = response.headers().firstValue("X-Correlation-Id").orElse(null);
            ErrorResponse error = null;
            try { error = gson.fromJson(response.body(), ErrorResponse.class); }
            catch (RuntimeException ignored) { /* Preserve the HTTP error even if its body is invalid. */ }
            throw new GatewayException(status, error == null ? null : error.code(),
                    error != null && error.correlationId() != null ? error.correlationId() : correlation);
        }
        if (status == 204 || responseType == Void.class) return null;
        try {
            T result = gson.fromJson(response.body(), responseType);
            if (result == null) throw new IOException("Gateway returned an empty response");
            return result;
        } catch (RuntimeException exception) {
            // Keep response data, including credentials, out of public exception messages.
            throw new IOException("Gateway returned an invalid response");
        }
    }

    private record ErrorResponse(String code, String message, String correlationId) { }

    public static final class GatewayException extends IOException {
        private static final long serialVersionUID = 1L;
        private final int statusCode;
        private final String code;
        private final String correlationId;
        public GatewayException(int statusCode, String code, String correlationId) {
            super("Gateway returned HTTP " + statusCode);
            this.statusCode = statusCode;
            this.code = code;
            this.correlationId = correlationId;
        }
        public int getStatusCode() { return statusCode; }
        public String getCode() { return code; }
        public String getCorrelationId() { return correlationId; }
    }
}
