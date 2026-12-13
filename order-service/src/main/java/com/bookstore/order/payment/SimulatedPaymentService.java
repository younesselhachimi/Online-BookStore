package com.bookstore.order.payment;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.bookstore.order.client.PaymentResult;

public class SimulatedPaymentService {
    private final long refuseAboveInCentimes;
    private final Map<Long, PaymentResult> answers = new ConcurrentHashMap<>();

    public SimulatedPaymentService(long refuseAboveInCentimes) {
        if (refuseAboveInCentimes < 0)
            throw new IllegalArgumentException("The refusal limit cannot be negative.");
        this.refuseAboveInCentimes = refuseAboveInCentimes;
    }

    public PaymentResult pay(long orderId, long amountInCentimes) {
        if (orderId <= 0)
            throw new IllegalArgumentException("Order id must be positive.");
        if (amountInCentimes < 0)
            throw new IllegalArgumentException("Amount cannot be negative.");
        return answers.computeIfAbsent(orderId, id -> decide(id, amountInCentimes));
    }

    private PaymentResult decide(long orderId, long amountInCentimes) {
        if (amountInCentimes > refuseAboveInCentimes)
            return PaymentResult.refused();
        return PaymentResult.approved("PAY-" + orderId);
    }
}
