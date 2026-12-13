package com.bookstore.client.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record OrderResponse(long id, long customerId, String status, long totalInCentimes,
                            String paymentReference, String failureReason, String failureCode,
                            List<OrderLineResponse> lines) {
    private static final Set<String> STATUSES =
            Set.of("PENDING", "RESERVED", "CONFIRMED", "FAILED", "OUTCOME_UNKNOWN");

    public OrderResponse {
        if (id <= 0 || customerId <= 0 || status == null || !STATUSES.contains(status)
                || totalInCentimes < 0 || lines == null || lines.isEmpty() || lines.stream().anyMatch(Objects::isNull))
            throw new IllegalArgumentException("Invalid order response");
        if (status.equals("CONFIRMED") && (paymentReference == null || paymentReference.isBlank()))
            throw new IllegalArgumentException("A confirmed order needs a payment reference");
        lines = List.copyOf(lines);
    }
}
