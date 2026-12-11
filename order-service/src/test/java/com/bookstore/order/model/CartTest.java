package com.bookstore.order.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class CartTest {

    @Test
    void newCartIsEmpty() {
        Cart cart = new Cart(7);

        assertTrue(cart.isEmpty());
        assertEquals(7, cart.getCustomerId());
    }

    @Test
    void invalidCustomerRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Cart(0));
    }

    @Test
    void addItemCreatesLine() {
        Cart cart = new Cart(7);

        cart.addItem(42, 2);

        List<CartItem> items = cart.getItems();
        assertEquals(1, items.size());
        assertEquals(42, items.get(0).getBookId());
        assertEquals(2, items.get(0).getQuantity());
    }

    @Test
    void addingSameBookAgainIncreasesQuantity() {
        Cart cart = new Cart(7);

        cart.addItem(42, 2);
        cart.addItem(42, 3);

        assertEquals(1, cart.getItems().size());
        assertEquals(5, cart.getItems().get(0).getQuantity());
    }

    @Test
    void itemsKeepTheOrderTheyWereAdded() {
        Cart cart = new Cart(7);

        cart.addItem(43, 1);
        cart.addItem(7, 1);
        cart.addItem(42, 1);

        List<CartItem> items = cart.getItems();
        assertEquals(43, items.get(0).getBookId());
        assertEquals(7, items.get(1).getBookId());
        assertEquals(42, items.get(2).getBookId());
    }

    @Test
    void invalidQuantityRejected() {
        Cart cart = new Cart(7);

        assertThrows(IllegalArgumentException.class, () -> cart.addItem(42, 0));
        assertThrows(IllegalArgumentException.class, () -> cart.addItem(42, -1));
        assertTrue(cart.isEmpty());
    }

    @Test
    void negativeAddOnExistingLineRejected() {
        Cart cart = new Cart(7);
        cart.addItem(42, 3);

        assertThrows(IllegalArgumentException.class, () -> cart.addItem(42, -1));
        assertEquals(3, cart.getItems().get(0).getQuantity());
    }

    @Test
    void updateQuantityReplacesIt() {
        Cart cart = new Cart(7);
        cart.addItem(42, 2);

        cart.updateQuantity(42, 4);

        assertEquals(4, cart.getItems().get(0).getQuantity());
    }

    @Test
    void updateToZeroRejected() {
        Cart cart = new Cart(7);
        cart.addItem(42, 2);

        assertThrows(IllegalArgumentException.class, () -> cart.updateQuantity(42, 0));
        assertEquals(2, cart.getItems().get(0).getQuantity());
    }

    @Test
    void updateMissingBookRejected() {
        Cart cart = new Cart(7);

        assertThrows(IllegalArgumentException.class, () -> cart.updateQuantity(42, 1));
    }

    @Test
    void removeItemTakesBookOut() {
        Cart cart = new Cart(7);
        cart.addItem(42, 2);
        cart.addItem(43, 1);

        cart.removeItem(42);

        assertEquals(1, cart.getItems().size());
        assertEquals(43, cart.getItems().get(0).getBookId());
    }

    @Test
    void removeMissingBookRejected() {
        Cart cart = new Cart(7);

        assertThrows(IllegalArgumentException.class, () -> cart.removeItem(42));
    }

    @Test
    void itemsCannotBeChangedFromOutside() {
        Cart cart = new Cart(7);
        cart.addItem(42, 2);

        List<CartItem> items = cart.getItems();

        assertThrows(UnsupportedOperationException.class, items::clear);
        assertEquals(1, cart.getItems().size());
    }
}
