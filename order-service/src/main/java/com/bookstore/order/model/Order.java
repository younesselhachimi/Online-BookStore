package com.bookstore.order.model;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.bookstore.order.exception.InvalidTransitionException;

public class Order {
    private final long id;
    private final long customerId;
    private final List<OrderLine> lines;
    private OrderStatus status = OrderStatus.PENDING;
    private String paymentReference;
    private String failureReason;
    private FailureCode failureCode;

    public Order(long id, long customerId, List<OrderLine> lines) {
        if (id <= 0)
            throw new IllegalArgumentException("Order id must be positive.");
        if (customerId <= 0)
            throw new IllegalArgumentException("Customer id must be positive.");
        if (lines == null || lines.isEmpty())
            throw new IllegalArgumentException("An order needs at least one line.");

        Set<Long> seen = new HashSet<>();
        for (OrderLine line : lines) {
            if (line == null)
                throw new IllegalArgumentException("Order line cannot be null.");
            if (!seen.add(line.getBookId()))
                throw new IllegalArgumentException("Book " + line.getBookId() + " appears twice.");
        }

        this.id = id;
        this.customerId = customerId;
        this.lines = List.copyOf(lines);
    }

    public static Order restore(long id, long customerId, List<OrderLine> lines, OrderStatus status,
                                String paymentReference, String failureReason, FailureCode failureCode) {
        if (status == null)
            throw new IllegalArgumentException("Status is required.");
        Order order = new Order(id, customerId, lines);
        order.status = status;
        order.paymentReference = paymentReference;
        order.failureReason = failureReason;
        order.failureCode = failureCode;
        return order;
    }

    public void markReserved() {
        moveTo(OrderStatus.RESERVED, OrderStatus.PENDING);
    }

    public void markConfirmed(String paymentReference) {
        if (paymentReference == null || paymentReference.isBlank())
            throw new IllegalArgumentException("Payment reference is required to confirm.");
        moveTo(OrderStatus.CONFIRMED, OrderStatus.RESERVED, OrderStatus.OUTCOME_UNKNOWN);
        this.paymentReference = paymentReference;
    }

    public void markFailed(FailureCode code, String reason) {
        if (code == null)
            throw new IllegalArgumentException("A failure code is required.");
        if (reason == null || reason.isBlank())
            throw new IllegalArgumentException("A failure reason is required.");
        moveTo(OrderStatus.FAILED, OrderStatus.PENDING, OrderStatus.RESERVED, OrderStatus.OUTCOME_UNKNOWN);
        this.failureCode = code;
        this.failureReason = reason;
    }

    public void markOutcomeUnknown() {
        moveTo(OrderStatus.OUTCOME_UNKNOWN, OrderStatus.PENDING, OrderStatus.RESERVED);
    }

    private void moveTo(OrderStatus next, OrderStatus... allowedFrom) {
        for (OrderStatus from : allowedFrom) {
            if (status == from) {
                status = next;
                return;
            }
        }
        throw new InvalidTransitionException("Order " + id + " cannot go from " + status + " to " + next + ".");
    }

    public long totalInCentimes() {
        long total = 0;
        for (OrderLine line : lines)
            total += line.totalInCentimes();
        return total;
    }

    public boolean isOwnedBy(long customerId) {
        return this.customerId == customerId;
    }

    public boolean isUnresolved() {
        return status == OrderStatus.PENDING || status == OrderStatus.RESERVED
                || status == OrderStatus.OUTCOME_UNKNOWN;
    }

    public long getId() { return id; }
    public long getCustomerId() { return customerId; }
    public List<OrderLine> getLines() { return lines; }
    public OrderStatus getStatus() { return status; }
    public String getPaymentReference() { return paymentReference; }
    public String getFailureReason() { return failureReason; }
    public FailureCode getFailureCode() { return failureCode; }
}
