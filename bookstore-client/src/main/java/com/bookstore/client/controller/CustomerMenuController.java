package com.bookstore.client.controller;

import com.bookstore.client.api.CartClient;
import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.CartItemResponse;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.view.CustomerMenuView;

import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableObjectValue;
import javafx.scene.Parent;

public final class CustomerMenuController {
    private final CartClient carts;
    private final LoginCalls calls;
    private final ObservableObjectValue<BookResponse> selectedBook;
    private final CustomerMenuView view = new CustomerMenuView();
    private final BackgroundRunner runner = new BackgroundRunner("bookstore-add-to-cart");

    public CustomerMenuController(CartClient carts, ClientSession session, SessionTokens tokens, ObservableObjectValue<BookResponse> selectedBook,
                                  Runnable openCart, Runnable openOrders) {
        this.carts = carts;
        this.calls = new LoginCalls(session, tokens);
        this.selectedBook = selectedBook;

        view.getAddToCart().disableProperty().bind(runner.busyProperty()
                .or(Bindings.isNull(selectedBook)));
        view.getCart().disableProperty().bind(runner.busyProperty());
        view.getOrders().disableProperty().bind(runner.busyProperty());
        view.getAddToCart().setOnAction(event -> addSelectedBook());
        view.getCart().setOnAction(event -> leave(openCart));
        view.getOrders().setOnAction(event -> leave(openOrders));
    }

    public Parent getView() {
        return view;
    }

    /** Adds the selected book (used by the catalogue cards); ignored while a request runs. */
    public void addSelectedToCart() {
        view.getAddToCart().fire();
    }

    public void setOnSignOut(Runnable signOut) {
        view.getSignOut().setOnAction(event -> leave(signOut));
    }

    public void setOnBrowse(Runnable browse) {
        view.getBrowse().disableProperty().bind(runner.busyProperty());
        view.getBrowse().setOnAction(event -> leave(browse));
    }

    private void addSelectedBook() {
        BookResponse book = selectedBook.getValue();
        if (book == null)
            return;
        int quantity;
        try {
            view.getQuantity().commitValue();
            quantity = view.getQuantity().getValue();
        } catch (RuntimeException e) {
            view.getStatus().setText("Enter a quantity between 1 and 99.");
            return;
        }
        boolean started = runner.run(() -> calls.call(token -> carts.addToCart(book.id(), quantity, token)), cart -> {
            int inCart = cart.items().stream()
                    .filter(item -> item.bookId() == book.id())
                    .mapToInt(CartItemResponse::quantity)
                    .sum();
            view.getStatus().setText(book.title() + " added. You have " + inCart + " in your cart.");
        }, error -> view.getStatus().setText(ErrorMessages.describe(error)));
        if (started)
            view.getStatus().setText("Adding " + book.title() + "…");
    }

    private void leave(Runnable destination) {
        runner.close();
        destination.run();
    }
}
