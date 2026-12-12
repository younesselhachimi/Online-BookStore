package com.bookstore.order.client;

public interface PaymentClient {
    PaymentResult pay(long orderId, long amountInCentimes);
}
