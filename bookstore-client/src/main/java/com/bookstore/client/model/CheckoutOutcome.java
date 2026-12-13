package com.bookstore.client.model;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.api.SessionExpiredException;

public record CheckoutOutcome(Kind kind, String title, String message, Long orderId) {

    public enum Kind {
        CONFIRMED, OUT_OF_STOCK, PAYMENT_REFUSED, FAILED, UNRESOLVED,
        EMPTY_CART, IN_PROGRESS, BOOK_UNAVAILABLE, SIGNED_OUT, UNAVAILABLE
    }

    private static final String CHECK_HISTORY = "Check your order history before trying again.";

    public CheckoutOutcome {
        if (kind == null || title == null || title.isBlank() || message == null || message.isBlank())
            throw new IllegalArgumentException("Incomplete checkout outcome");
    }

    public static CheckoutOutcome from(OrderResponse order) {
        long id = order.id();
        String total = MadAmount.format(order.totalInCentimes());
        return switch (order.status()) {
            case "CONFIRMED" -> new CheckoutOutcome(Kind.CONFIRMED, "Order #" + id + " confirmed",
                    "Total " + total + ". Payment reference " + order.paymentReference() + ".", id);
            case "FAILED" -> failed(order);
            default -> new CheckoutOutcome(Kind.UNRESOLVED, "Order #" + id + " is not confirmed yet",
                    "A service did not answer in time, so the result is not known. Do not pay again: "
                            + "your cart was kept. " + CHECK_HISTORY, id);
        };
    }

    public static CheckoutOutcome from(Throwable error) {
        if (error instanceof SessionExpiredException)
            return new CheckoutOutcome(Kind.SIGNED_OUT, "Your session has expired",
                    "No order was placed. Sign in again to check out.", null);
        if (error instanceof GatewayException gateway) {
            String code = gateway.getCode() == null ? "" : gateway.getCode();
            if (code.equals("EMPTY_CART"))
                return new CheckoutOutcome(Kind.EMPTY_CART, "Your cart is empty",
                        "Add books to your cart before checking out.", null);
            if (code.equals("CHECKOUT_IN_PROGRESS"))
                return new CheckoutOutcome(Kind.IN_PROGRESS, "A previous order is not finished",
                        "No new order was placed. " + CHECK_HISTORY, null);
            if (code.equals("BOOK_NOT_FOUND"))
                return new CheckoutOutcome(Kind.BOOK_UNAVAILABLE, "A book is no longer sold",
                        "Remove the unavailable book from your cart and try again.", null);
            if (gateway.getStatusCode() == 401)
                return new CheckoutOutcome(Kind.SIGNED_OUT, "Your session has expired",
                        "Sign in again to check out.", null);
        }
        return new CheckoutOutcome(Kind.UNAVAILABLE, "Checkout could not be completed",
                "The bookstore did not answer as expected. " + CHECK_HISTORY + reference(error), null);
    }

    public boolean confirmed() {
        return kind == Kind.CONFIRMED;
    }

    private static CheckoutOutcome failed(OrderResponse order) {
        long id = order.id();
        String reason = order.failureReason() == null ? "" : order.failureReason();
        String code = order.failureCode() == null ? "" : order.failureCode();
        if (code.equals("OUT_OF_STOCK"))
            return new CheckoutOutcome(Kind.OUT_OF_STOCK, "Not enough stock",
                    "Order #" + id + " was not placed and you were not charged. "
                            + "Lower the quantities and try again.", id);
        if (code.equals("PAYMENT_REFUSED"))
            return new CheckoutOutcome(Kind.PAYMENT_REFUSED, "Payment refused",
                    "Order #" + id + " was not paid and you were not charged. Your cart was kept.", id);
        return new CheckoutOutcome(Kind.FAILED, "Order #" + id + " failed",
                reason.isBlank() ? "You were not charged." : reason + " You were not charged.", id);
    }

    private static String reference(Throwable error) {
        if (error instanceof GatewayException gateway && gateway.getCorrelationId() != null)
            return " Reference: " + gateway.getCorrelationId() + ".";
        return "";
    }
}
