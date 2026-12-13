package com.bookstore.order.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.bookstore.order.client.HttpPaymentClient;
import com.bookstore.order.client.PaymentResult;
import com.bookstore.order.payment.SimulatedPaymentService;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;

class PaymentHandlerTest {
    private static final String PAYMENTS = "/internal/payments";

    private final HttpClient http = HttpClient.newHttpClient();
    private final Gson gson = new Gson();
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(PAYMENTS, new PaymentHandler(new SimulatedPaymentService(10_000), gson));
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void approvedPaymentIs200() throws Exception {
        HttpResponse<String> response = post(PAYMENTS, "{\"orderId\":5,\"amountInCentimes\":2500}");

        assertEquals(200, response.statusCode());
        JsonObject body = json(response);
        assertEquals(5, body.get("orderId").getAsLong());
        assertEquals("APPROVED", body.get("status").getAsString());
        assertEquals("PAY-5", body.get("reference").getAsString());
    }

    @Test
    void refusedPaymentIs200WithoutReference() throws Exception {
        HttpResponse<String> response = post(PAYMENTS, "{\"orderId\":6,\"amountInCentimes\":20000}");

        assertEquals(200, response.statusCode());
        JsonObject body = json(response);
        assertEquals("REFUSED", body.get("status").getAsString());
        assertFalse(body.has("reference"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{\"orderId\":5}", "{\"amountInCentimes\":100}",
            "{\"orderId\":0,\"amountInCentimes\":100}", "{\"orderId\":5,\"amountInCentimes\":-1}", ""})
    void invalidBodyIs400(String body) throws Exception {
        HttpResponse<String> response = post(PAYMENTS, body);

        assertEquals(400, response.statusCode());
        assertEquals("INVALID_INPUT", json(response).get("code").getAsString());
    }

    @Test
    void otherMethodIs405() throws Exception {
        HttpResponse<String> response = http.send(request(PAYMENTS).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertEquals(405, response.statusCode());
    }

    @Test
    void otherPathIs404() throws Exception {
        HttpResponse<String> response = post(PAYMENTS + "/5", "{\"orderId\":5,\"amountInCentimes\":100}");

        assertEquals(404, response.statusCode());
    }

    @Test
    void correlationIdIsEchoed() throws Exception {
        HttpRequest request = request(PAYMENTS).header("X-Correlation-Id", "cid-42")
                .POST(HttpRequest.BodyPublishers.ofString("{\"orderId\":7,\"amountInCentimes\":100}")).build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals("cid-42", response.headers().firstValue("X-Correlation-Id").orElseThrow());
    }

    @Test
    void paymentClientUnderstandsTheSimulator() {
        HttpPaymentClient client = new HttpPaymentClient(http, baseUrl, Duration.ofSeconds(2));

        assertEquals(PaymentResult.approved("PAY-8"), client.pay(8, 100));
        assertEquals(PaymentResult.approved("PAY-8"), client.pay(8, 100));
        assertEquals(PaymentResult.refused(), client.pay(9, 50_000));
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest request = request(path).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(2));
    }

    private JsonObject json(HttpResponse<String> response) {
        return gson.fromJson(response.body(), JsonObject.class);
    }
}
