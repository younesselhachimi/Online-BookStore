package com.bookstore.order.payment;

import com.bookstore.order.client.PaymentResult;

public class SimulatedPaymentService {
    public SimulatedPaymentService(long refuseAboveInCentimes) {
    }

    public PaymentResult pay(long orderId, long amountInCentimes) {
        throw new UnsupportedOperationException();
    }
}
