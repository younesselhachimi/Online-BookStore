package com.bookstore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.CheckoutOutcome;
import com.bookstore.client.model.CheckoutOutcome.Kind;
import com.bookstore.client.model.OrderLineResponse;
import com.bookstore.client.model.OrderResponse;

class CheckoutOutcomeTest {

    @Test
    void confirmedOrderShowsReferenceAndTotal() {
        CheckoutOutcome outcome = CheckoutOutcome.from(order("CONFIRMED", "PAY-5", null));

        assertEquals(Kind.CONFIRMED, outcome.kind());
        assertTrue(outcome.confirmed());
        assertEquals("Order #5 confirmed", outcome.title());
        assertTrue(outcome.message().contains("PAY-5"));
        assertTrue(outcome.message().contains("25.00 MAD"));
        assertEquals(5L, outcome.orderId());
    }

    @Test
    void shortageIsExplained() {
        CheckoutOutcome outcome = CheckoutOutcome.from(order("FAILED", null, "Not enough stock.", "OUT_OF_STOCK"));

        assertEquals(Kind.OUT_OF_STOCK, outcome.kind());
        assertFalse(outcome.confirmed());
        assertTrue(outcome.message().contains("not charged"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Payment refused.", "Payment refused. Stock release pending."})
    void refusedPaymentIsExplained(String reason) {
        CheckoutOutcome outcome = CheckoutOutcome.from(order("FAILED", null, reason, "PAYMENT_REFUSED"));

        assertEquals(Kind.PAYMENT_REFUSED, outcome.kind());
        assertTrue(outcome.message().contains("not charged"));
    }

    @Test
    void otherFailureKeepsTheServerReason() {
        CheckoutOutcome outcome = CheckoutOutcome.from(order("FAILED", null, "Something else."));

        assertEquals(Kind.FAILED, outcome.kind());
        assertTrue(outcome.message().startsWith("Something else."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"OUTCOME_UNKNOWN", "PENDING", "RESERVED"})
    void unfinishedOrderIsNeverShownAsSuccess(String status) {
        CheckoutOutcome outcome = CheckoutOutcome.from(order(status, null, null));

        assertEquals(Kind.UNRESOLVED, outcome.kind());
        assertFalse(outcome.confirmed());
        assertTrue(outcome.message().contains("Do not pay again"));
    }

    @Test
    void emptyCartIsExplained() {
        assertEquals(Kind.EMPTY_CART, CheckoutOutcome.from(error(409, "EMPTY_CART")).kind());
    }

    @Test
    void checkoutInProgressSendsToHistory() {
        CheckoutOutcome outcome = CheckoutOutcome.from(error(409, "CHECKOUT_IN_PROGRESS"));

        assertEquals(Kind.IN_PROGRESS, outcome.kind());
        assertTrue(outcome.message().contains("order history"));
        assertNull(outcome.orderId());
    }

    @Test
    void removedBookIsExplained() {
        assertEquals(Kind.BOOK_UNAVAILABLE, CheckoutOutcome.from(error(404, "BOOK_NOT_FOUND")).kind());
    }

    @Test
    void expiredSessionAsksToSignIn() {
        assertEquals(Kind.SIGNED_OUT, CheckoutOutcome.from(error(401, "UNAUTHORIZED")).kind());
    }

    @Test
    void unavailableServiceDoesNotPromiseAnything() {
        CheckoutOutcome outcome = CheckoutOutcome.from(error(503, "SERVICE_UNAVAILABLE"));

        assertEquals(Kind.UNAVAILABLE, outcome.kind());
        assertTrue(outcome.message().contains("order history"));
        assertTrue(outcome.message().contains("Reference: cid-9."));
    }

    @Test
    void lostConnectionIsUnavailable() {
        CheckoutOutcome outcome = CheckoutOutcome.from(new IOException("Connection reset"));

        assertEquals(Kind.UNAVAILABLE, outcome.kind());
        assertFalse(outcome.message().contains("Connection reset"));
    }

    @Test
    void codeDecidesNotTheMessageText() {
        CheckoutOutcome outcome = CheckoutOutcome.from(order("FAILED", null, "Stock épuisé.", "OUT_OF_STOCK"));

        assertEquals(Kind.OUT_OF_STOCK, outcome.kind());
    }

    @Test
    void reasonTextAloneIsNotTrusted() {
        assertEquals(Kind.FAILED, CheckoutOutcome.from(order("FAILED", null, "Not enough stock.", null)).kind());
    }

    private static OrderResponse order(String status, String reference, String reason) {
        return order(status, reference, reason, null);
    }

    private static OrderResponse order(String status, String reference, String reason, String code) {
        return new OrderResponse(5, 1, status, 2500, reference, reason, code,
                List.of(new OrderLineResponse(7, "Dune", 1250, 2)));
    }

    private static GatewayException error(int status, String code) {
        return new GatewayException(status, code, "cid-9");
    }
}
