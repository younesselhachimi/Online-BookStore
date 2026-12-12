package com.bookstore.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bookstore.order.exception.BookNotFoundException;
import com.bookstore.order.model.Cart;

class CartServiceTest {
    private InMemoryCartRepository carts;
    private CartService service;

    @BeforeEach
    void setUp() {
        carts = new InMemoryCartRepository();
        FakeCatalogClient catalog = new FakeCatalogClient();
        catalog.addBook(42, "Dune", 1500);
        catalog.addBook(43, "Emma", 900);
        service = new CartService(carts, catalog);
    }

    @Test
    void newCustomerGetsEmptyCart() {
        Cart cart = service.getCart(7);

        assertTrue(cart.isEmpty());
        assertEquals(7, cart.getCustomerId());
    }

    @Test
    void addItemIsSaved() {
        service.addItem(7, 42, 2);

        Cart saved = carts.findByCustomer(7).orElseThrow();
        assertEquals(1, saved.getItems().size());
        assertEquals(42, saved.getItems().get(0).getBookId());
        assertEquals(2, saved.getItems().get(0).getQuantity());
    }

    @Test
    void addingSameBookTwiceIncreasesSavedQuantity() {
        service.addItem(7, 42, 2);
        service.addItem(7, 42, 3);

        assertEquals(5, service.getCart(7).getItems().get(0).getQuantity());
    }

    @Test
    void unknownBookRejected() {
        assertThrows(BookNotFoundException.class, () -> service.addItem(7, 999, 1));
        assertTrue(carts.findByCustomer(7).isEmpty());
    }

    @Test
    void invalidQuantityRejectedAndNothingSaved() {
        assertThrows(IllegalArgumentException.class, () -> service.addItem(7, 42, 0));
        assertTrue(carts.findByCustomer(7).isEmpty());
    }

    @Test
    void updateQuantityIsSaved() {
        service.addItem(7, 42, 2);

        service.updateQuantity(7, 42, 4);

        assertEquals(4, service.getCart(7).getItems().get(0).getQuantity());
    }

    @Test
    void updateBookNotInCartRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.updateQuantity(7, 42, 1));
    }

    @Test
    void removeItemIsSaved() {
        service.addItem(7, 42, 2);
        service.addItem(7, 43, 1);

        service.removeItem(7, 42);

        Cart cart = service.getCart(7);
        assertEquals(1, cart.getItems().size());
        assertEquals(43, cart.getItems().get(0).getBookId());
    }

    @Test
    void customersHaveSeparateCarts() {
        service.addItem(7, 42, 2);
        service.addItem(8, 43, 1);

        service.removeItem(8, 43);

        assertEquals(1, service.getCart(7).getItems().size());
        assertTrue(service.getCart(8).isEmpty());
    }

    @Test
    void customerCannotRemoveFromAnotherCart() {
        service.addItem(7, 42, 2);

        assertThrows(IllegalArgumentException.class, () -> service.removeItem(8, 42));
        assertEquals(1, service.getCart(7).getItems().size());
    }
}
