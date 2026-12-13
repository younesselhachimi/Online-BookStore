package com.bookstore.client.controller;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;

import com.bookstore.client.api.CartClient;
import com.bookstore.client.api.CatalogClient;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.CartItemResponse;
import com.bookstore.client.model.CartLine;
import com.bookstore.client.model.CartResponse;
import com.bookstore.client.model.CartViewModel;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.view.CartView;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.scene.Parent;

public final class CartController {
    private record LoadedCart(CartResponse cart, Map<Long, BookResponse> books) { }

    private final CartClient carts;
    private final CatalogClient catalog;
    private final LoginCalls calls;
    private final CartViewModel cart;
    private final CartView view = new CartView();
    private final BackgroundRunner runner = new BackgroundRunner("bookstore-cart");

    public CartController(CartClient carts, CatalogClient catalog, ClientSession session, SessionTokens tokens, CartViewModel cart,
                          Runnable openCheckout, Runnable back) {
        this.carts = carts;
        this.catalog = catalog;
        this.calls = new LoginCalls(session, tokens);
        this.cart = cart;

        view.getTable().setItems(cart.getLines());
        view.getTotal().textProperty().bind(Bindings.concat("Total: ", cart.formattedTotalProperty()));
        view.getWarning().visibleProperty().bind(cart.hasUnavailableBooksProperty());
        view.getWarning().managedProperty().bind(cart.hasUnavailableBooksProperty());

        BooleanBinding noSelection = view.getTable().getSelectionModel().selectedItemProperty().isNull();
        view.getTable().disableProperty().bind(runner.busyProperty());
        view.getUpdate().disableProperty().bind(runner.busyProperty().or(noSelection));
        view.getQuantity().disableProperty().bind(runner.busyProperty().or(noSelection));
        view.getRemove().disableProperty().bind(runner.busyProperty().or(noSelection));
        view.getReload().disableProperty().bind(runner.busyProperty());
        view.getCheckout().disableProperty().bind(runner.busyProperty()
                .or(cart.emptyProperty()).or(cart.hasUnavailableBooksProperty()));

        view.getTable().getSelectionModel().selectedItemProperty().addListener((observable, before, selected) -> {
            if (selected != null)
                view.getQuantity().getValueFactory().setValue(selected.quantity());
        });
        view.getUpdate().setOnAction(event -> updateQuantity());
        view.getRemove().setOnAction(event -> removeSelected());
        view.getReload().setOnAction(event -> loadCart());
        view.getCheckout().setOnAction(event -> {
            runner.close();
            openCheckout.run();
        });
        view.getBack().setOnAction(event -> {
            runner.close();
            back.run();
        });
    }

    public Parent getView() {
        return view;
    }

    public void loadCart() {
        send(() -> calls.call(carts::getCart), "Loading your cart…");
    }

    private void updateQuantity() {
        CartLine selected = view.getTable().getSelectionModel().getSelectedItem();
        if (selected == null)
            return;
        int quantity;
        try {
            view.getQuantity().commitValue();
            quantity = view.getQuantity().getValue();
        } catch (RuntimeException e) {
            view.getStatus().setText("Enter a quantity between 1 and 99.");
            return;
        }
        long bookId = selected.bookId();
        send(() -> calls.call(token -> carts.updateQuantity(bookId, quantity, token)), "Updating the quantity…");
    }

    private void removeSelected() {
        CartLine selected = view.getTable().getSelectionModel().getSelectedItem();
        if (selected == null)
            return;
        long bookId = selected.bookId();
        send(() -> calls.call(token -> carts.removeFromCart(bookId, token)), "Removing " + selected.title() + "…");
    }

    private void send(Callable<CartResponse> request, String message) {
        boolean started = runner.run(() -> withBooks(request.call()), loaded -> {
            cart.show(loaded.cart(), loaded.books());
            view.getStatus().setText(cart.emptyProperty().get() ? "Your cart is empty." : "");
        }, error -> view.getStatus().setText(ErrorMessages.describe(error)));
        if (started)
            view.getStatus().setText(message);
    }

    private LoadedCart withBooks(CartResponse response) throws IOException, InterruptedException {
        Map<Long, BookResponse> books = new HashMap<>();
        for (CartItemResponse item : response.items()) {
            try {
                books.put(item.bookId(), catalog.getBook(item.bookId()));
            } catch (GatewayException e) {
                if (e.getStatusCode() != 404)
                    throw e;
            }
        }
        return new LoadedCart(response, books);
    }
}
