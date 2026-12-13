package com.bookstore.order.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.bookstore.order.exception.InvalidTransitionException;

class OrderTest {

    private static Order newOrder() {
        return new Order(1, 7, List.of(
                new OrderLine(42, "Dune", 1500, 2),
                new OrderLine(43, "Emma", 900, 1)));
    }

    private static Order reservedOrder() {
        Order order = newOrder();
        order.markReserved();
        return order;
    }

    @Test
    void newOrderStartsPending() {
        Order order = newOrder();

        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertNull(order.getPaymentReference());
        assertNull(order.getFailureReason());
    }

    @Test
    void emptyOrderRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Order(1, 7, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Order(1, 7, null));
    }

    @Test
    void invalidIdsRejected() {
        List<OrderLine> lines = List.of(new OrderLine(42, "Dune", 1500, 1));

        assertThrows(IllegalArgumentException.class, () -> new Order(0, 7, lines));
        assertThrows(IllegalArgumentException.class, () -> new Order(1, 0, lines));
    }

    @Test
    void sameBookTwiceRejected() {
        List<OrderLine> lines = List.of(
                new OrderLine(42, "Dune", 1500, 1),
                new OrderLine(42, "Dune", 1500, 2));

        assertThrows(IllegalArgumentException.class, () -> new Order(1, 7, lines));
    }

    @Test
    void invalidLineRejected() {
        assertThrows(IllegalArgumentException.class, () -> new OrderLine(0, "Dune", 1500, 1));
        assertThrows(IllegalArgumentException.class, () -> new OrderLine(42, " ", 1500, 1));
        assertThrows(IllegalArgumentException.class, () -> new OrderLine(42, "Dune", -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new OrderLine(42, "Dune", 1500, 0));
    }

    @Test
    void lineKeepsPriceAndTitleSnapshot() {
        OrderLine line = new OrderLine(42, "Dune", 1500, 2);

        assertEquals("Dune", line.getTitle());
        assertEquals(1500, line.getUnitPriceInCentimes());
        assertEquals(3000, line.totalInCentimes());
    }

    @Test
    void totalAddsAllLines() {
        assertEquals(3900, newOrder().totalInCentimes());
    }

    @Test
    void linesAreProtected() {
        List<OrderLine> source = new ArrayList<>(List.of(new OrderLine(42, "Dune", 1500, 1)));
        Order order = new Order(1, 7, source);

        source.clear();                                
        assertEquals(1, order.getLines().size());

        assertThrows(UnsupportedOperationException.class, () -> order.getLines().clear());
    }

    @Test
    void ownershipCheck() {
        Order order = newOrder();

        assertTrue(order.isOwnedBy(7));
        assertFalse(order.isOwnedBy(8));
    }

    @Test
    void successfulCheckoutConfirms() {
        Order order = reservedOrder();

        order.markConfirmed("pay-123");

        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertEquals("pay-123", order.getPaymentReference());
    }

    @Test
    void outOfStockFailsPendingOrder() {
        Order order = newOrder();

        order.markFailed(FailureCode.OUT_OF_STOCK, "OUT_OF_STOCK");

        assertEquals(OrderStatus.FAILED, order.getStatus());
        assertEquals("OUT_OF_STOCK", order.getFailureReason());
    }

    @Test
    void refusedPaymentFailsReservedOrder() {
        Order order = reservedOrder();

        order.markFailed(FailureCode.PAYMENT_REFUSED, "PAYMENT_REFUSED");

        assertEquals(OrderStatus.FAILED, order.getStatus());
    }

    @Test
    void timeoutMakesOutcomeUnknown() {
        Order order = reservedOrder();

        order.markOutcomeUnknown();

        assertEquals(OrderStatus.OUTCOME_UNKNOWN, order.getStatus());
    }

    @Test
    void unknownOutcomeCanBeResolvedEitherWay() {
        Order confirmed = reservedOrder();
        confirmed.markOutcomeUnknown();
        confirmed.markConfirmed("pay-123");
        assertEquals(OrderStatus.CONFIRMED, confirmed.getStatus());

        Order failed = reservedOrder();
        failed.markOutcomeUnknown();
        failed.markFailed(FailureCode.PAYMENT_REFUSED, "PAYMENT_REFUSED");
        assertEquals(OrderStatus.FAILED, failed.getStatus());
    }

    @Test
    void cannotConfirmWithoutReservation() {
        Order order = newOrder();

        assertThrows(InvalidTransitionException.class, () -> order.markConfirmed("pay-123"));
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @Test
    void cannotConfirmWithoutPaymentReference() {
        Order order = reservedOrder();

        assertThrows(IllegalArgumentException.class, () -> order.markConfirmed(" "));
        assertEquals(OrderStatus.RESERVED, order.getStatus());
    }

    @Test
    void failNeedsACode() {
        Order order = newOrder();

        assertThrows(IllegalArgumentException.class, () -> order.markFailed(null, "Not enough stock."));
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @Test
    void failNeedsAReason() {
        Order order = newOrder();

        assertThrows(IllegalArgumentException.class, () -> order.markFailed(FailureCode.OUT_OF_STOCK, ""));
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @Test
    void cannotReserveTwice() {
        Order order = reservedOrder();

        assertThrows(InvalidTransitionException.class, order::markReserved);
    }

    @Test
    void confirmedOrderIsFinal() {
        Order order = reservedOrder();
        order.markConfirmed("pay-123");

        assertThrows(InvalidTransitionException.class, () -> order.markFailed(FailureCode.PAYMENT_REFUSED, "PAYMENT_REFUSED"));
        assertThrows(InvalidTransitionException.class, order::markOutcomeUnknown);
        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
    }

    @Test
    void restoreRebuildsSavedState() {
        Order order = Order.restore(5, 7, List.of(new OrderLine(42, "Dune", 1500, 1)),
                OrderStatus.CONFIRMED, "pay-9", null, null);

        assertEquals(5, order.getId());
        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertEquals("pay-9", order.getPaymentReference());
        assertThrows(InvalidTransitionException.class, order::markReserved);
    }

    @Test
    void restoreNeedsAStatus() {
        assertThrows(IllegalArgumentException.class, () -> Order.restore(5, 7,
                List.of(new OrderLine(42, "Dune", 1500, 1)), null, null, null, null));
    }

    @Test
    void failedOrderIsFinal() {
        Order order = newOrder();
        order.markFailed(FailureCode.OUT_OF_STOCK, "OUT_OF_STOCK");

        assertThrows(InvalidTransitionException.class, order::markReserved);
        assertThrows(InvalidTransitionException.class, () -> order.markConfirmed("pay-123"));
        assertEquals(OrderStatus.FAILED, order.getStatus());
    }

    @Test
    void unresolvedUntilConfirmedOrFailed() {
        assertTrue(newOrder().isUnresolved());
        assertTrue(reservedOrder().isUnresolved());

        Order unknown = reservedOrder();
        unknown.markOutcomeUnknown();
        assertTrue(unknown.isUnresolved());

        Order confirmed = reservedOrder();
        confirmed.markConfirmed("pay-123");
        assertFalse(confirmed.isUnresolved());

        Order failed = newOrder();
        failed.markFailed(FailureCode.OUT_OF_STOCK, "Not enough stock.");
        assertFalse(failed.isUnresolved());
    }
}
