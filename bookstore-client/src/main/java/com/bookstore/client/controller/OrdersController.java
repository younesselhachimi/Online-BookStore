package com.bookstore.client.controller;

import java.io.IOException;
import java.util.List;

import com.bookstore.client.api.OrderClient;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.model.OrderResponse;
import com.bookstore.client.model.OrderViewModel;
import com.bookstore.client.view.OrdersView;

import javafx.scene.Parent;
import javafx.scene.control.Label;

public final class OrdersController {

    @FunctionalInterface
    public interface OrderSource {
        List<OrderResponse> load(String token) throws IOException, InterruptedException;
    }

    private final OrderSource source;
    private final ClientSession session;
    private final OrdersView view;
    private final String emptyMessage;
    private final BackgroundRunner runner = new BackgroundRunner("bookstore-orders");

    private OrdersController(OrdersView view, OrderSource source, ClientSession session,
                             String emptyMessage, Runnable back) {
        this.view = view;
        this.source = source;
        this.session = session;
        this.emptyMessage = emptyMessage;
        view.getReload().disableProperty().bind(runner.busyProperty());
        view.getReload().setOnAction(event -> loadOrders());
        view.getBack().setOnAction(event -> {
            runner.close();
            back.run();
        });
    }

    public static OrdersController forCustomer(OrderClient orders, ClientSession session, Runnable back) {
        return new OrdersController(new OrdersView("My orders", false), orders::history, session,
                "You have no orders yet.", back);
    }

    public static OrdersController forAdmin(OrderClient orders, ClientSession session, Runnable back) {
        return new OrdersController(new OrdersView("All orders", true), orders::allOrders, session,
                "No customer has ordered yet.", back);
    }

    public Parent getView() {
        return view;
    }

    public void loadOrders() {
        String token = session.getToken();
        boolean started = runner.run(() -> OrderViewModel.from(source.load(token)), orders -> {
            view.getTable().getItems().setAll(orders);
            view.getTable().setPlaceholder(new Label(emptyMessage));
            view.getStatus().setText(orders.isEmpty() ? emptyMessage : orders.size() + " order(s).");
        }, error -> {
            view.getTable().setPlaceholder(new Label("Orders could not be loaded."));
            view.getStatus().setText(ErrorMessages.describe(error));
        });
        if (started) {
            view.getTable().setPlaceholder(new Label("Loading orders…"));
            view.getStatus().setText("Loading orders…");
        }
    }
}
