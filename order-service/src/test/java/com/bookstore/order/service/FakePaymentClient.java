package com.bookstore.order.service;

import com.bookstore.order.client.PaymentClient;
import com.bookstore.order.client.PaymentResult;

class FakePaymentClient implements PaymentClient {
    PaymentResult nextResult = PaymentResult.approved("PAY-1");
    int calls = 0;
    long lastAmount = -1;

    @Override
    public PaymentResult pay(long orderId, long amountInCentimes) {
        calls++;
        lastAmount = amountInCentimes;
        return nextResult;
    }
}
