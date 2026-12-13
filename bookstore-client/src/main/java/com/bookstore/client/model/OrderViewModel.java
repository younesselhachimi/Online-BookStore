package com.bookstore.client.model;

import java.util.List;
import java.util.stream.Collectors;

public record OrderViewModel(long id, long customerId, String status, String statusLabel,
                             String books, String formattedTotal, String details) {

    public static OrderViewModel from(OrderResponse order) {
        String books = order.lines().stream()
                .map(line -> line.title() + " × " + line.quantity())
                .collect(Collectors.joining(", "));
        return new OrderViewModel(order.id(), order.customerId(), order.status(), label(order.status()),
                books, MadAmount.format(order.totalInCentimes()), details(order));
    }

    public static List<OrderViewModel> from(List<OrderResponse> orders) {
        return orders.stream().map(OrderViewModel::from).toList();
    }

    private static String label(String status) {
        return switch (status) {
            case "CONFIRMED" -> "Confirmed";
            case "FAILED" -> "Failed";
            case "OUTCOME_UNKNOWN" -> "Not confirmed yet";
            default -> "Processing";
        };
    }

    private static String details(OrderResponse order) {
        return switch (order.status()) {
            case "CONFIRMED" -> "Payment " + order.paymentReference();
            case "FAILED" -> order.failureReason() == null ? "" : order.failureReason();
            case "OUTCOME_UNKNOWN" -> "Waiting for a service to answer. Do not pay again.";
            default -> "";
        };
    }
}
