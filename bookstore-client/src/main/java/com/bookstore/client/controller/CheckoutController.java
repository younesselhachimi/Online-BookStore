package com.bookstore.client.controller;

import com.bookstore.client.api.OrderClient;
import com.bookstore.client.model.CartViewModel;
import com.bookstore.client.model.CheckoutOutcome;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.view.CheckoutView;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Parent;

public final class CheckoutController {
    private final OrderClient orders;
    private final LoginCalls calls;
    private final CartViewModel cart;
    private final CheckoutView view = new CheckoutView();
    private final BackgroundRunner runner = new BackgroundRunner("bookstore-checkout");
    private final BooleanProperty submitted = new SimpleBooleanProperty();

    public CheckoutController(OrderClient orders, ClientSession session, SessionTokens tokens, CartViewModel cart,
                              Runnable backToCart, Runnable openHistory) {
        this.orders = orders;
        this.calls = new LoginCalls(session, tokens);
        this.cart = cart;

        view.getSummary().setItems(cart.getLines());
        view.getTotal().textProperty().bind(Bindings.concat("Total: ", cart.formattedTotalProperty()));
        view.getPlaceOrder().disableProperty().bind(runner.busyProperty().or(submitted)
                .or(cart.emptyProperty()).or(cart.hasUnavailableBooksProperty()));
        view.getBackToCart().disableProperty().bind(runner.busyProperty());
        view.getHistory().disableProperty().bind(runner.busyProperty());

        view.getPlaceOrder().setOnAction(event -> placeOrder());
        view.getBackToCart().setOnAction(event -> backToCart.run());
        view.getHistory().setOnAction(event -> openHistory.run());
    }

    public Parent getView() {
        return view;
    }

    private void placeOrder() {
        boolean started = runner.run(() -> calls.call(orders::checkout),
                order -> show(CheckoutOutcome.from(order)),
                error -> show(CheckoutOutcome.from(error)));
        if (started) {
            submitted.set(true);
            view.getOutcomeTitle().setText("Placing your order…");
            view.getOutcomeTitle().setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");
            view.getOutcomeMessage().setText("Please wait. Do not close the window.");
        }
    }

    private void show(CheckoutOutcome outcome) {
        if (outcome.confirmed())
            cart.clear();
        view.getOutcomeTitle().setText(outcome.title());
        view.getOutcomeTitle().setStyle("-fx-font-weight: bold; -fx-font-size: 15px; -fx-text-fill: "
                + colour(outcome.kind()) + ";");
        view.getOutcomeMessage().setText(outcome.message());
    }

    private static String colour(CheckoutOutcome.Kind kind) {
        return switch (kind) {
            case CONFIRMED -> "#1b7a3a";
            case UNRESOLVED, IN_PROGRESS, UNAVAILABLE -> "#a05a00";
            default -> "#b00020";
        };
    }
}
