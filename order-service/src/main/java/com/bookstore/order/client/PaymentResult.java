package com.bookstore.order.client;

public record PaymentResult(PaymentStatus status, String reference) {
    public PaymentResult {
        if (status == null)
            throw new IllegalArgumentException("Payment status is required.");
        if (status == PaymentStatus.APPROVED && (reference == null || reference.isBlank()))
            throw new IllegalArgumentException("An approved payment needs a reference.");
    }

    public static PaymentResult approved(String reference) {
        return new PaymentResult(PaymentStatus.APPROVED, reference);
    }

    public static PaymentResult refused() {
        return new PaymentResult(PaymentStatus.REFUSED, null);
    }

    public static PaymentResult unknown() {
        return new PaymentResult(PaymentStatus.UNKNOWN, null);
    }
}
