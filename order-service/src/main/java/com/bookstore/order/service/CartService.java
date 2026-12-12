package com.bookstore.order.service;

import com.bookstore.order.client.CatalogClient;
import com.bookstore.order.exception.BookNotFoundException;
import com.bookstore.order.model.Cart;
import com.bookstore.order.repository.CartRepository;

public class CartService {
    private final CartRepository carts;
    private final CatalogClient catalog;

    public CartService(CartRepository carts, CatalogClient catalog) {
        this.carts = carts;
        this.catalog = catalog;
    }

    public Cart getCart(long customerId) {
        return carts.findByCustomer(customerId).orElseGet(() -> new Cart(customerId));
    }

    public Cart addItem(long customerId, long bookId, int quantity) {
        if (catalog.findBook(bookId).isEmpty())
            throw new BookNotFoundException("Book " + bookId + " does not exist.");

        Cart cart = getCart(customerId);
        cart.addItem(bookId, quantity);
        carts.save(cart);
        return cart;
    }

    public Cart updateQuantity(long customerId, long bookId, int quantity) {
        Cart cart = getCart(customerId);
        cart.updateQuantity(bookId, quantity);
        carts.save(cart);
        return cart;
    }

    public Cart removeItem(long customerId, long bookId) {
        Cart cart = getCart(customerId);
        cart.removeItem(bookId);
        carts.save(cart);
        return cart;
    }
}
