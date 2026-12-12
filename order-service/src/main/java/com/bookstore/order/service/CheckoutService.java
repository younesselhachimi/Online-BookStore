package com.bookstore.order.service;

import java.util.ArrayList;
import java.util.List;

import com.bookstore.order.client.CatalogBook;
import com.bookstore.order.client.CatalogClient;
import com.bookstore.order.client.InventoryClient;
import com.bookstore.order.client.PaymentClient;
import com.bookstore.order.client.PaymentResult;
import com.bookstore.order.client.PaymentStatus;
import com.bookstore.order.client.ReservationStatus;
import com.bookstore.order.exception.BookNotFoundException;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.model.Cart;
import com.bookstore.order.model.CartItem;
import com.bookstore.order.model.Order;
import com.bookstore.order.model.OrderLine;
import com.bookstore.order.repository.CartRepository;
import com.bookstore.order.repository.OrderRepository;

public class CheckoutService {
    private final CartRepository carts;
    private final OrderRepository orders;
    private final CatalogClient catalog;
    private final InventoryClient inventory;
    private final PaymentClient payment;

    public CheckoutService(CartRepository carts, OrderRepository orders, CatalogClient catalog,
                           InventoryClient inventory, PaymentClient payment) {
        this.carts = carts;
        this.orders = orders;
        this.catalog = catalog;
        this.inventory = inventory;
        this.payment = payment;
    }

    public Order checkout(long customerId) {
        Cart cart = carts.findByCustomer(customerId)
                .filter(found -> !found.isEmpty())
                .orElseThrow(() -> new EmptyCartException("The cart of customer " + customerId + " is empty."));

        Order order = new Order(orders.nextId(), customerId, priceLines(cart));
        orders.create(order);

        ReservationStatus reservation = inventory.reserve(order.getId(), order.getLines());
        if (reservation == ReservationStatus.OUT_OF_STOCK)
            return fail(order, "Not enough stock.");
        if (reservation == ReservationStatus.UNKNOWN)
            return markUnknown(order);

        order.markReserved();
        orders.updateStatus(order);

        PaymentResult result = payment.pay(order.getId(), order.totalInCentimes());
        if (result.status() == PaymentStatus.REFUSED) {
            inventory.release(order.getId());
            return fail(order, "Payment refused.");
        }
        if (result.status() == PaymentStatus.UNKNOWN)
            return markUnknown(order);

        inventory.confirm(order.getId());
        order.markConfirmed(result.reference());
        orders.updateStatus(order);
        carts.delete(customerId);
        return order;
    }

    private List<OrderLine> priceLines(Cart cart) {
        List<OrderLine> lines = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            CatalogBook book = catalog.findBook(item.getBookId())
                    .orElseThrow(() -> new BookNotFoundException("Book " + item.getBookId() + " does not exist."));
            lines.add(new OrderLine(book.bookId(), book.title(), book.priceInCentimes(), item.getQuantity()));
        }
        return lines;
    }

    private Order fail(Order order, String reason) {
        order.markFailed(reason);
        orders.updateStatus(order);
        return order;
    }

    private Order markUnknown(Order order) {
        order.markOutcomeUnknown();
        orders.updateStatus(order);
        return order;
    }
}
