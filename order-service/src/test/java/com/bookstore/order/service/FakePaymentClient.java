package com.bookstore.order.service;

import com.bookstore.order.client.PaymentClient;
import com.bookstore.order.client.PaymentResult;
import com.bookstore.order.exception.ServiceUnavailableException;

public class FakePaymentClient implements PaymentClient {
    PaymentResult nextResult = PaymentResult.approved("PAY-1");
    boolean down = false;
    int calls = 0;
    long lastAmount = -1;

    @Override
    public PaymentResult pay(long orderId, long amountInCentimes) {
        calls++;
        lastAmount = amountInCentimes;
        if (down)
            throw new ServiceUnavailableException("Payment is unavailable.");
        return nextResult;
    }
}
