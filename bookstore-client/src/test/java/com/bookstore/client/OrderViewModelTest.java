package com.bookstore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.bookstore.client.model.OrderLineResponse;
import com.bookstore.client.model.OrderResponse;
import com.bookstore.client.model.OrderViewModel;

class OrderViewModelTest {

    @Test
    void confirmedOrderShowsBooksTotalAndPayment() {
        OrderViewModel row = OrderViewModel.from(order("CONFIRMED", "PAY-5", null));

        assertEquals(5, row.id());
        assertEquals(1, row.customerId());
        assertEquals("Confirmed", row.statusLabel());
        assertEquals("Dune × 2, Emma × 1", row.books());
        assertEquals("33.00 MAD", row.formattedTotal());
        assertEquals("Payment PAY-5", row.details());
    }

    @Test
    void failedOrderShowsTheReason() {
        OrderViewModel row = OrderViewModel.from(order("FAILED", null, "Payment refused."));

        assertEquals("Failed", row.statusLabel());
        assertEquals("Payment refused.", row.details());
    }

    @ParameterizedTest
    @CsvSource({"OUTCOME_UNKNOWN, Not confirmed yet", "PENDING, Processing", "RESERVED, Processing"})
    void unfinishedOrdersAreNotShownAsDone(String status, String label) {
        assertEquals(label, OrderViewModel.from(order(status, null, null)).statusLabel());
    }

    @Test
    void unknownOutcomeWarnsAgainstPayingAgain() {
        assertTrue(OrderViewModel.from(order("OUTCOME_UNKNOWN", null, null)).details().contains("Do not pay again"));
    }

    @Test
    void listKeepsTheServerOrder() {
        List<OrderViewModel> rows = OrderViewModel.from(List.of(order("CONFIRMED", "PAY-5", null),
                new OrderResponse(4, 1, "FAILED", 800, null, "Not enough stock.", "OUT_OF_STOCK",
                        List.of(new OrderLineResponse(9, "Emma", 800, 1)))));

        assertEquals(List.of(5L, 4L), rows.stream().map(OrderViewModel::id).toList());
    }

    private static OrderResponse order(String status, String reference, String reason) {
        return new OrderResponse(5, 1, status, 3300, reference, reason, null, List.of(
                new OrderLineResponse(7, "Dune", 1250, 2),
                new OrderLineResponse(9, "Emma", 800, 1)));
    }
}
