package com.bookstore.order.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bookstore.order.model.FailureCode;
import com.bookstore.order.model.Order;
import com.bookstore.order.model.OrderLine;
import com.bookstore.order.model.OrderStatus;

class PostgreSqlOrderRepositoryIT extends OrderTestDatabase {
    private PostgreSqlOrderRepository repo;

    @BeforeEach
    void setUp() throws SQLException {
        repo = new PostgreSqlOrderRepository(reset());
    }

    private Order place(long customerId) {
        Order order = new Order(repo.nextId(), customerId, List.of(
                new OrderLine(43, "Emma", 900, 1),
                new OrderLine(42, "Dune", 1500, 2)));
        repo.create(order);
        return order;
    }

    @Test
    void nextIdIsUnique() {
        assertNotEquals(repo.nextId(), repo.nextId());
    }

    @Test
    void createAndFindKeepsLinesAndSnapshot() {
        Order placed = place(7);

        Order found = repo.findById(placed.getId()).orElseThrow();

        assertEquals(7, found.getCustomerId());
        assertEquals(OrderStatus.PENDING, found.getStatus());
        assertNull(found.getPaymentReference());
        assertEquals(2, found.getLines().size());
        assertEquals(43, found.getLines().get(0).getBookId());
        assertEquals("Dune", found.getLines().get(1).getTitle());
        assertEquals(1500, found.getLines().get(1).getUnitPriceInCentimes());
        assertEquals(3900, found.totalInCentimes());
    }

    @Test
    void unknownOrderIsEmpty() {
        assertTrue(repo.findById(999).isEmpty());
    }

    @Test
    void confirmedProgressSurvivesReload() {
        Order order = place(7);
        order.markReserved();
        repo.updateStatus(order);
        order.markConfirmed("pay-1");
        repo.updateStatus(order);

        Order found = repo.findById(order.getId()).orElseThrow();

        assertEquals(OrderStatus.CONFIRMED, found.getStatus());
        assertEquals("pay-1", found.getPaymentReference());
    }

    @Test
    void failureReasonSurvivesReload() {
        Order order = place(7);
        order.markFailed(FailureCode.OUT_OF_STOCK, "OUT_OF_STOCK");
        repo.updateStatus(order);

        Order found = repo.findById(order.getId()).orElseThrow();

        assertEquals(OrderStatus.FAILED, found.getStatus());
        assertEquals("OUT_OF_STOCK", found.getFailureReason());
        assertEquals(FailureCode.OUT_OF_STOCK, found.getFailureCode());
    }

    @Test
    void historyShowsOnlyOwnOrdersNewestFirst() {
        Order first = place(7);
        place(8);
        Order second = place(7);

        List<Order> history = repo.findByCustomer(7);

        assertEquals(2, history.size());
        assertEquals(second.getId(), history.get(0).getId());
        assertEquals(first.getId(), history.get(1).getId());
        assertEquals(2, history.get(0).getLines().size());
    }

    @Test
    void findAllListsEveryOrderNewestFirst() {
        Order first = place(7);
        Order second = place(8);

        List<Order> all = repo.findAll();

        assertEquals(2, all.size());
        assertEquals(second.getId(), all.get(0).getId());
        assertEquals(first.getId(), all.get(1).getId());
    }

    @Test
    void sameOrderTwiceRejected() {
        Order order = place(7);

        assertThrows(IllegalStateException.class, () -> repo.create(order));
        assertEquals(1, repo.findAll().size());
    }

    @Test
    void updatingUnknownOrderRejected() {
        Order neverSaved = new Order(999, 7, List.of(new OrderLine(42, "Dune", 1500, 1)));

        assertThrows(IllegalStateException.class, () -> repo.updateStatus(neverSaved));
    }
}
