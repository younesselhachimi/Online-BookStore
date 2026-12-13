package com.bookstore.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bookstore.order.client.PaymentResult;
import com.bookstore.order.client.ReservationStatus;
import com.bookstore.order.exception.BookNotFoundException;
import com.bookstore.order.exception.CheckoutInProgressException;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.exception.ServiceUnavailableException;
import com.bookstore.order.model.FailureCode;
import com.bookstore.order.model.Cart;
import com.bookstore.order.model.Order;
import com.bookstore.order.model.OrderLine;
import com.bookstore.order.model.OrderStatus;

class CheckoutServiceTest {
    private static final long CUSTOMER = 7;

    private InMemoryCartRepository carts;
    private InMemoryOrderRepository orders;
    private FakeCatalogClient catalog;
    private FakeInventoryClient inventory;
    private FakePaymentClient payment;
    private CheckoutService service;

    @BeforeEach
    void setUp() {
        carts = new InMemoryCartRepository();
        orders = new InMemoryOrderRepository();
        catalog = new FakeCatalogClient();
        catalog.addBook(42, "Dune", 1500);
        catalog.addBook(43, "Emma", 900);
        inventory = new FakeInventoryClient();
        payment = new FakePaymentClient();
        service = new CheckoutService(carts, orders, catalog, inventory, payment);
    }

    private void fillCart() {
        Cart cart = new Cart(CUSTOMER);
        cart.addItem(42, 2);
        cart.addItem(43, 1);
        carts.save(cart);
    }

    private OrderStatus savedStatus(Order order) {
        return orders.findById(order.getId()).orElseThrow().getStatus();
    }

    @Test
    void emptyCartIsRejected() {
        carts.save(new Cart(CUSTOMER));

        assertThrows(EmptyCartException.class, () -> service.checkout(CUSTOMER));
        assertTrue(orders.findAll().isEmpty());
        assertTrue(inventory.reserved.isEmpty());
    }

    @Test
    void missingCartIsRejected() {
        assertThrows(EmptyCartException.class, () -> service.checkout(CUSTOMER));
        assertTrue(orders.findAll().isEmpty());
        assertTrue(inventory.reserved.isEmpty());
    }

    @Test
    void unknownBookIsRejected() {
        Cart cart = new Cart(CUSTOMER);
        cart.addItem(999, 1);
        carts.save(cart);

        assertThrows(BookNotFoundException.class, () -> service.checkout(CUSTOMER));
        assertTrue(orders.findAll().isEmpty());
        assertTrue(inventory.reserved.isEmpty());
    }

    @Test
    void usesCatalogPrices() {
        fillCart();

        Order order = service.checkout(CUSTOMER);

        OrderLine first = order.getLines().get(0);
        assertEquals(42, first.getBookId());
        assertEquals("Dune", first.getTitle());
        assertEquals(1500, first.getUnitPriceInCentimes());
        assertEquals(2, first.getQuantity());
        assertEquals(900, order.getLines().get(1).getUnitPriceInCentimes());
        assertEquals(3900, payment.lastAmount);
        assertEquals(2, inventory.lastLines.size());
    }

    @Test
    void shortageSkipsPayment() {
        fillCart();
        inventory.nextStatus = ReservationStatus.OUT_OF_STOCK;

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.FAILED, order.getStatus());
        assertEquals(OrderStatus.FAILED, savedStatus(order));
        assertNotNull(order.getFailureReason());
        assertEquals(FailureCode.OUT_OF_STOCK, order.getFailureCode());
        assertEquals(0, payment.calls);
        assertTrue(inventory.released.isEmpty());
        assertTrue(carts.findByCustomer(CUSTOMER).isPresent());
    }

    @Test
    void refusedPaymentReleasesStock() {
        fillCart();
        payment.nextResult = PaymentResult.refused();

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.FAILED, order.getStatus());
        assertEquals(OrderStatus.FAILED, savedStatus(order));
        assertEquals(FailureCode.PAYMENT_REFUSED, order.getFailureCode());
        assertEquals(1, inventory.released.size());
        assertEquals(order.getId(), inventory.released.get(0));
        assertTrue(inventory.confirmed.isEmpty());
        assertTrue(carts.findByCustomer(CUSTOMER).isPresent());
    }

    @Test
    void successConfirmsAndClearsCart() {
        fillCart();

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertEquals(OrderStatus.CONFIRMED, savedStatus(order));
        assertEquals("PAY-1", order.getPaymentReference());
        assertEquals(order.getId(), inventory.confirmed.get(0));
        assertTrue(inventory.released.isEmpty());
        assertTrue(carts.findByCustomer(CUSTOMER).isEmpty());
    }

    @Test
    void unknownReservationIsNotSuccess() {
        fillCart();
        inventory.nextStatus = ReservationStatus.UNKNOWN;

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.OUTCOME_UNKNOWN, order.getStatus());
        assertEquals(OrderStatus.OUTCOME_UNKNOWN, savedStatus(order));
        assertEquals(0, payment.calls);
        assertTrue(carts.findByCustomer(CUSTOMER).isPresent());
    }

    @Test
    void paymentTimeoutDoesNotReportSuccess() {
        fillCart();
        payment.nextResult = PaymentResult.unknown();

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.OUTCOME_UNKNOWN, order.getStatus());
        assertEquals(OrderStatus.OUTCOME_UNKNOWN, savedStatus(order));
        assertEquals(1, payment.calls);
        assertTrue(inventory.released.isEmpty());
        assertTrue(inventory.confirmed.isEmpty());
        assertTrue(carts.findByCustomer(CUSTOMER).isPresent());
    }

    @Test
    void catalogDownCreatesNoOrder() {
        fillCart();
        catalog.down = true;

        assertThrows(ServiceUnavailableException.class, () -> service.checkout(CUSTOMER));
        assertTrue(orders.findAll().isEmpty());
        assertTrue(inventory.reserved.isEmpty());
    }

    @Test
    void inventoryDownDuringReserveIsUnknown() {
        fillCart();
        inventory.reserveDown = true;

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.OUTCOME_UNKNOWN, savedStatus(order));
        assertEquals(0, payment.calls);
    }

    @Test
    void paymentDownIsUnknownAndNotRetried() {
        fillCart();
        payment.down = true;

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.OUTCOME_UNKNOWN, savedStatus(order));
        assertEquals(1, payment.calls);
        assertTrue(inventory.released.isEmpty());
        assertTrue(inventory.confirmed.isEmpty());
    }

    @Test
    void confirmFailureAfterPaymentIsUnknown() {
        fillCart();
        inventory.confirmDown = true;

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.OUTCOME_UNKNOWN, savedStatus(order));
        assertEquals(1, payment.calls);
        assertTrue(inventory.released.isEmpty());
        assertTrue(carts.findByCustomer(CUSTOMER).isPresent());
    }

    @Test
    void releaseFailureStillReportsRefusal() {
        fillCart();
        payment.nextResult = PaymentResult.refused();
        inventory.releaseDown = true;

        Order order = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.FAILED, savedStatus(order));
        assertTrue(order.getFailureReason().contains("release pending"));
        assertEquals(FailureCode.PAYMENT_REFUSED, order.getFailureCode());
    }

    @Test
    void saveFailureAfterReserveStopsBeforePayment() {
        InMemoryOrderRepository brokenOrders = new InMemoryOrderRepository() {
            @Override
            public void updateStatus(Order order) {
                throw new IllegalStateException("Database is unavailable.");
            }
        };
        service = new CheckoutService(carts, brokenOrders, catalog, inventory, payment);
        fillCart();

        assertThrows(IllegalStateException.class, () -> service.checkout(CUSTOMER));
        assertEquals(1, inventory.reserved.size());
        assertEquals(0, payment.calls);
        assertEquals(OrderStatus.PENDING, brokenOrders.findById(1).orElseThrow().getStatus());
    }

    @Test
    void unresolvedOrderBlocksNewCheckout() {
        fillCart();
        inventory.nextStatus = ReservationStatus.UNKNOWN;
        service.checkout(CUSTOMER);
        inventory.nextStatus = ReservationStatus.RESERVED;

        assertThrows(CheckoutInProgressException.class, () -> service.checkout(CUSTOMER));
        assertEquals(1, inventory.reserved.size());
        assertEquals(0, payment.calls);
        assertEquals(1, orders.findAll().size());
    }

    @Test
    void failedOrderAllowsNewCheckout() {
        fillCart();
        inventory.nextStatus = ReservationStatus.OUT_OF_STOCK;
        service.checkout(CUSTOMER);
        inventory.nextStatus = ReservationStatus.RESERVED;

        Order second = service.checkout(CUSTOMER);

        assertEquals(OrderStatus.CONFIRMED, savedStatus(second));
        assertEquals(2, orders.findAll().size());
    }
}
