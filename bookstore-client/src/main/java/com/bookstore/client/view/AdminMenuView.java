package com.bookstore.client.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

public final class AdminMenuView extends HBox {
    private final Button stock = new Button("Stock");
    private final Button orders = new Button("All orders");

    public AdminMenuView() {
        super(8);
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("top-bar");
        getChildren().addAll(stock, orders);
        setPadding(new Insets(12, 24, 0, 24));
    }

    public Button getStock() { return stock; }
    public Button getOrders() { return orders; }
}
