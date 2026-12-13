package com.bookstore.order.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.bookstore.order.client.PaymentResult;
import com.bookstore.order.client.PaymentStatus;

class SimulatedPaymentServiceTest {
    private final SimulatedPaymentService payments = new SimulatedPaymentService(10_000);

    @Test
    void approvesAmountUpToLimit() {
        assertEquals(PaymentResult.approved("PAY-1"), payments.pay(1, 10_000));
    }

    @Test
    void refusesAmountAboveLimit() {
        assertEquals(PaymentResult.refused(), payments.pay(2, 10_001));
    }

    @Test
    void sameOrderGetsSameAnswer() {
        PaymentResult first = payments.pay(3, 500);

        assertEquals(first, payments.pay(3, 500));
    }

    @Test
    void firstAnswerWinsForSameOrder() {
        payments.pay(4, 20_000);

        assertEquals(PaymentStatus.REFUSED, payments.pay(4, 100).status());
    }

    @Test
    void ordersGetDifferentReferences() {
        assertNotEquals(payments.pay(5, 100).reference(), payments.pay(6, 100).reference());
    }

    @ParameterizedTest
    @CsvSource({"0, 100", "-1, 100", "1, -1"})
    void invalidPaymentIsRejected(long orderId, long amount) {
        assertThrows(IllegalArgumentException.class, () -> payments.pay(orderId, amount));
    }

    @Test
    void negativeLimitIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new SimulatedPaymentService(-1));
    }
}
