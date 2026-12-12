package com.bookstore.order.service;

import com.bookstore.order.client.CatalogClient;
import com.bookstore.order.client.InventoryClient;
import com.bookstore.order.client.PaymentClient;
import com.bookstore.order.model.Order;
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
        throw new UnsupportedOperationException("Checkout is not implemented yet.");
    }
}
