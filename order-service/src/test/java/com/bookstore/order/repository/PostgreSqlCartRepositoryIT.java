package com.bookstore.order.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bookstore.order.model.Cart;
import com.bookstore.order.model.CartItem;

class PostgreSqlCartRepositoryIT extends OrderTestDatabase {
    private PostgreSqlCartRepository repo;

    @BeforeEach
    void setUp() throws SQLException {
        repo = new PostgreSqlCartRepository(reset());
    }

    private static Cart cartWith(long customerId, long... bookAndQuantity) {
        Cart cart = new Cart(customerId);
        for (int i = 0; i < bookAndQuantity.length; i += 2)
            cart.addItem(bookAndQuantity[i], (int) bookAndQuantity[i + 1]);
        return cart;
    }

    @Test
    void missingCartIsEmpty() {
        assertTrue(repo.findByCustomer(7).isEmpty());
    }

    @Test
    void saveAndFindKeepsItemsInOrder() {
        repo.save(cartWith(7, 43, 1, 7, 2, 42, 3));

        List<CartItem> items = repo.findByCustomer(7).orElseThrow().getItems();
        assertEquals(3, items.size());
        assertEquals(43, items.get(0).getBookId());
        assertEquals(7, items.get(1).getBookId());
        assertEquals(42, items.get(2).getBookId());
        assertEquals(3, items.get(2).getQuantity());
    }

    @Test
    void saveReplacesPreviousItems() {
        repo.save(cartWith(7, 42, 2, 43, 1));

        repo.save(cartWith(7, 42, 5));

        List<CartItem> items = repo.findByCustomer(7).orElseThrow().getItems();
        assertEquals(1, items.size());
        assertEquals(5, items.get(0).getQuantity());
    }

    @Test
    void emptyCartIsKeptAndEmpty() {
        repo.save(cartWith(7, 42, 2));

        repo.save(new Cart(7));

        Cart cart = repo.findByCustomer(7).orElseThrow();
        assertTrue(cart.isEmpty());
    }

    @Test
    void deleteRemovesCart() {
        repo.save(cartWith(7, 42, 2));

        repo.delete(7);

        assertTrue(repo.findByCustomer(7).isEmpty());
    }

    @Test
    void customersHaveSeparateCarts() {
        repo.save(cartWith(7, 42, 2));
        repo.save(cartWith(8, 43, 1));

        repo.delete(8);

        assertEquals(42, repo.findByCustomer(7).orElseThrow().getItems().get(0).getBookId());
        assertTrue(repo.findByCustomer(8).isEmpty());
    }
}
