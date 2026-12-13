package com.bookstore.order.client;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;

public class HttpPaymentClient implements PaymentClient {
    private record PaymentRequest(long orderId, long amountInCentimes) { }
    private record PaymentResponse(long orderId, String status, String reference) { }

    private static final String PAYMENTS = "/internal/payments";

    private final JsonHttp json;

    public HttpPaymentClient(HttpClient http, String baseUrl, Duration timeout) {
        this.json = new JsonHttp(http, baseUrl, timeout);
    }

    @Override
    public PaymentResult pay(long orderId, long amountInCentimes) {
        HttpResponse<String> response = json.post(PAYMENTS, new PaymentRequest(orderId, amountInCentimes));
        json.requireOk(response);
        PaymentResponse answer = json.read(response, PaymentResponse.class);
        if ("REFUSED".equals(answer.status()))
            return PaymentResult.refused();
        if ("APPROVED".equals(answer.status()) && answer.reference() != null && !answer.reference().isBlank())
            return PaymentResult.approved(answer.reference());
        throw json.unexpected(response);
    }
}
