package com.bookstore.order.api;

import java.util.List;

import com.bookstore.order.model.Order;

record OrderResponse(long id, long customerId, String status, long totalInCentimes,
                     String paymentReference, String failureReason, String failureCode, List<Line> lines) {
    record Line(long bookId, String title, long unitPriceInCentimes, int quantity) { }

    static OrderResponse from(Order order) {
        List<Line> lines = order.getLines().stream()
                .map(line -> new Line(line.getBookId(), line.getTitle(),
                        line.getUnitPriceInCentimes(), line.getQuantity()))
                .toList();
        return new OrderResponse(order.getId(), order.getCustomerId(), order.getStatus().name(),
                order.totalInCentimes(), order.getPaymentReference(), order.getFailureReason(),
                order.getFailureCode() == null ? null : order.getFailureCode().name(), lines);
    }

    static List<OrderResponse> from(List<Order> orders) {
        return orders.stream().map(OrderResponse::from).toList();
    }
}
