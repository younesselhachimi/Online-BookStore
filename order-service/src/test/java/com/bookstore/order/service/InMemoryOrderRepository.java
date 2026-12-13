package com.bookstore.order.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.bookstore.order.model.FailureCode;
import com.bookstore.order.model.Order;
import com.bookstore.order.repository.OrderRepository;

public class InMemoryOrderRepository implements OrderRepository {
    private final Map<Long, Order> orders = new LinkedHashMap<>();
    private long lastId = 0;

    @Override
    public long nextId() {
        return ++lastId;
    }

    @Override
    public void create(Order order) {
        if (orders.containsKey(order.getId()))
            throw new IllegalStateException("Order " + order.getId() + " already exists.");
        orders.put(order.getId(), copy(order));
    }

    @Override
    public void updateStatus(Order order) {
        if (!orders.containsKey(order.getId()))
            throw new IllegalStateException("Order " + order.getId() + " does not exist.");
        orders.put(order.getId(), copy(order));
    }

    @Override
    public Optional<Order> findById(long orderId) {
        Order order = orders.get(orderId);
        return order == null ? Optional.empty() : Optional.of(copy(order));
    }

    private static Order copy(Order order) {
        return Order.restore(order.getId(), order.getCustomerId(), order.getLines(), order.getStatus(),
                order.getPaymentReference(), order.getFailureReason(), order.getFailureCode());
    }

    @Override
    public List<Order> findByCustomer(long customerId) {
        List<Order> result = new ArrayList<>();
        for (Order order : orders.values())
            if (order.isOwnedBy(customerId))
                result.add(order);
        result.sort(Comparator.comparingLong(Order::getId).reversed());
        return result;
    }

    @Override
    public List<Order> findAll() {
        List<Order> result = new ArrayList<>(orders.values());
        result.sort(Comparator.comparingLong(Order::getId).reversed());
        return result;
    }
}
