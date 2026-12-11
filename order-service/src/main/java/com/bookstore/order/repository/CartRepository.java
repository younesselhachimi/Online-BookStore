package com.bookstore.order.repository;

import java.util.Optional;

import com.bookstore.order.model.Cart;

public interface CartRepository {

    Optional<Cart> findByCustomer(long customerId);

    void save(Cart cart);

    void delete(long customerId);
}
