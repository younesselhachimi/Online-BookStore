package com.bookstore.order.service;

import java.util.List;

import com.bookstore.order.exception.ForbiddenException;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.model.AuthenticatedUser;
import com.bookstore.order.model.Order;
import com.bookstore.order.repository.OrderRepository;

public class OrderQueryService {
    private final OrderRepository orders;

    public OrderQueryService(OrderRepository orders) {
        this.orders = orders;
    }

    public List<Order> history(AuthenticatedUser user) {
        return orders.findByCustomer(user.userId());
    }

    public Order findOrder(AuthenticatedUser user, long orderId) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> notFound(orderId));
        if (!user.admin() && !order.isOwnedBy(user.userId()))
            throw notFound(orderId);
        return order;
    }

    public List<Order> allOrders(AuthenticatedUser user) {
        if (!user.admin())
            throw new ForbiddenException("Admin role required.");
        return orders.findAll();
    }

    private static OrderNotFoundException notFound(long orderId) {
        return new OrderNotFoundException("Order " + orderId + " not found.");
    }
}
