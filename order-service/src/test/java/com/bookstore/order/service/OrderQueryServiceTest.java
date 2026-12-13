package com.bookstore.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bookstore.order.exception.ForbiddenException;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.model.FailureCode;
import com.bookstore.order.model.AuthenticatedUser;
import com.bookstore.order.model.Order;
import com.bookstore.order.model.OrderLine;
import com.bookstore.order.model.OrderStatus;

class OrderQueryServiceTest {
    private static final AuthenticatedUser ALICE = new AuthenticatedUser(7, false);
    private static final AuthenticatedUser BOB = new AuthenticatedUser(8, false);
    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1, true);

    private InMemoryOrderRepository orders;
    private OrderQueryService service;

    @BeforeEach
    void setUp() {
        orders = new InMemoryOrderRepository();
        service = new OrderQueryService(orders);

        Order first = place(7);
        first.markReserved();
        first.markConfirmed("pay-1");
        orders.updateStatus(first);

        Order second = place(7);
        second.markFailed(FailureCode.OUT_OF_STOCK, "OUT_OF_STOCK");
        orders.updateStatus(second);

        place(8);
    }

    private Order place(long customerId) {
        Order order = new Order(orders.nextId(), customerId,
                List.of(new OrderLine(42, "Dune", 1500, 1)));
        orders.create(order);
        return order;
    }

    @Test
    void historyShowsOnlyOwnOrdersNewestFirst() {
        List<Order> history = service.history(ALICE);

        assertEquals(2, history.size());
        assertEquals(2, history.get(0).getId());
        assertEquals(1, history.get(1).getId());
    }

    @Test
    void historyKeepsStatuses() {
        List<Order> history = service.history(ALICE);

        assertEquals(OrderStatus.FAILED, history.get(0).getStatus());
        assertEquals(OrderStatus.CONFIRMED, history.get(1).getStatus());
    }

    @Test
    void customerWithoutOrdersHasEmptyHistory() {
        assertTrue(service.history(new AuthenticatedUser(9, false)).isEmpty());
    }

    @Test
    void ownerCanSeeOrderDetail() {
        Order order = service.findOrder(ALICE, 1);

        assertEquals(1, order.getId());
        assertEquals("pay-1", order.getPaymentReference());
    }

    @Test
    void otherCustomerCannotSeeOrder() {
        assertThrows(OrderNotFoundException.class, () -> service.findOrder(BOB, 1));
    }

    @Test
    void unknownOrderNotFound() {
        assertThrows(OrderNotFoundException.class, () -> service.findOrder(ALICE, 999));
    }

    @Test
    void adminCanSeeAnyOrder() {
        assertEquals(3, service.findOrder(ADMIN, 3).getId());
    }

    @Test
    void adminListsAllOrdersNewestFirst() {
        List<Order> all = service.allOrders(ADMIN);

        assertEquals(3, all.size());
        assertEquals(3, all.get(0).getId());
    }

    @Test
    void customerCannotListAllOrders() {
        assertThrows(ForbiddenException.class, () -> service.allOrders(ALICE));
    }

    @Test
    void invalidUserRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AuthenticatedUser(0, false));
    }
}
