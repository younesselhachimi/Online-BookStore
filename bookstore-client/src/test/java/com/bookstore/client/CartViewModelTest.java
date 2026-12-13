package com.bookstore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.CartItemResponse;
import com.bookstore.client.model.CartLine;
import com.bookstore.client.model.CartResponse;
import com.bookstore.client.model.CartViewModel;

class CartViewModelTest {
    private static final BookResponse DUNE = book(7, "Dune", 1250);
    private static final BookResponse EMMA = book(9, "Emma", 800);

    private final CartViewModel cart = new CartViewModel();

    @Test
    void newCartIsEmpty() {
        assertTrue(cart.emptyProperty().get());
        assertEquals(0, cart.totalInCentimesProperty().get());
        assertEquals("0.00 MAD", cart.formattedTotalProperty().get());
    }

    @Test
    void linesUseCatalogTitlesAndPrices() {
        cart.show(cartOf(item(7, 2), item(9, 1)), Map.of(7L, DUNE, 9L, EMMA));

        CartLine first = cart.getLines().get(0);
        assertEquals("Dune", first.title());
        assertEquals("12.50 MAD", first.formattedUnitPrice());
        assertEquals("25.00 MAD", first.formattedLineTotal());
        assertEquals(2, cart.getLines().size());
    }

    @Test
    void totalsFollowTheCart() {
        cart.show(cartOf(item(7, 2), item(9, 1)), Map.of(7L, DUNE, 9L, EMMA));

        assertEquals(3300, cart.totalInCentimesProperty().get());
        assertEquals("33.00 MAD", cart.formattedTotalProperty().get());
        assertEquals(3, cart.itemCountProperty().get());
        assertFalse(cart.emptyProperty().get());
    }

    @Test
    void listenersSeeEveryChange() {
        List<Number> totals = new ArrayList<>();
        cart.totalInCentimesProperty().addListener((observable, before, after) -> totals.add(after));

        cart.show(cartOf(item(7, 1)), Map.of(7L, DUNE));
        cart.show(cartOf(item(7, 3)), Map.of(7L, DUNE));
        cart.clear();

        assertEquals(List.of(1250L, 3750L, 0L), totals);
        assertTrue(cart.emptyProperty().get());
    }

    @Test
    void missingBookIsShownButNotPriced() {
        cart.show(cartOf(item(7, 1), item(42, 2)), Map.of(7L, DUNE));

        CartLine missing = cart.getLines().get(1);
        assertFalse(missing.available());
        assertEquals("Unavailable book #42", missing.title());
        assertEquals("-", missing.formattedLineTotal());
        assertEquals(1250, cart.totalInCentimesProperty().get());
        assertEquals(3, cart.itemCountProperty().get());
        assertTrue(cart.hasUnavailableBooksProperty().get());
    }

    @Test
    void wrongBookIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> cart.show(cartOf(item(7, 1)), Map.of(7L, EMMA)));
    }

    @Test
    void linesCannotBeChangedFromOutside() {
        cart.show(cartOf(item(7, 1)), Map.of(7L, DUNE));

        assertThrows(UnsupportedOperationException.class, () -> cart.getLines().clear());
    }

    private static CartResponse cartOf(CartItemResponse... items) {
        return new CartResponse(1, List.of(items));
    }

    private static CartItemResponse item(long bookId, int quantity) {
        return new CartItemResponse(bookId, quantity);
    }

    private static BookResponse book(long id, String title, long price) {
        return new BookResponse(id, title, 1, "Author", 1, "Category", price, null);
    }
}
