package com.bookstore.order.client;

import java.net.http.HttpClient;
import java.time.Duration;

public class HttpPaymentClient implements PaymentClient {
    public HttpPaymentClient(HttpClient http, String baseUrl, Duration timeout) {
    }

    @Override
    public PaymentResult pay(long orderId, long amountInCentimes) {
        throw new UnsupportedOperationException();
    }
}
