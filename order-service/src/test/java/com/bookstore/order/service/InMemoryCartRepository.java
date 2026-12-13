package com.bookstore.order.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.bookstore.order.model.Cart;
import com.bookstore.order.model.CartItem;
import com.bookstore.order.repository.CartRepository;

public class InMemoryCartRepository implements CartRepository {
    private final Map<Long, Cart> saved = new HashMap<>();

    @Override
    public Optional<Cart> findByCustomer(long customerId) {
        Cart cart = saved.get(customerId);
        return cart == null ? Optional.empty() : Optional.of(copy(cart));
    }

    @Override
    public void save(Cart cart) {
        saved.put(cart.getCustomerId(), copy(cart));
    }

    @Override
    public void delete(long customerId) {
        saved.remove(customerId);
    }

    private static Cart copy(Cart cart) {
        Cart copy = new Cart(cart.getCustomerId());
        for (CartItem item : cart.getItems())
            copy.addItem(item.getBookId(), item.getQuantity());
        return copy;
    }
}
