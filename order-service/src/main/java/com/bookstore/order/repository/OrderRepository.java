package com.bookstore.order.repository;

import java.util.List;
import java.util.Optional;

import com.bookstore.order.model.Order;

public interface OrderRepository {

    long nextId();

    void create(Order order);

    void updateStatus(Order order);

    Optional<Order> findById(long orderId);

    List<Order> findByCustomer(long customerId);

    List<Order> findAll();
}
