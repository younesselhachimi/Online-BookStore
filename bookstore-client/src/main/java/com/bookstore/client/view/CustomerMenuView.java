package com.bookstore.client.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;

public final class CustomerMenuView extends HBox {
    private final Spinner<Integer> quantity = new Spinner<>(1, 99, 1);
    private final Button addToCart = new Button("Add to cart");
    private final Button cart = new Button("My cart");
    private final Button orders = new Button("My orders");
    private final Label status = new Label();

    public CustomerMenuView() {
        super(8);
        quantity.setEditable(true);
        addToCart.getStyleClass().add("primary");
        getStyleClass().add("top-bar");
        quantity.setPrefWidth(80);
        setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(new Label("Quantity"), quantity, addToCart, cart, orders, status);
        setPadding(new Insets(12, 24, 0, 24));
    }

    public Spinner<Integer> getQuantity() { return quantity; }
    public Button getAddToCart() { return addToCart; }
    public Button getCart() { return cart; }
    public Button getOrders() { return orders; }
    public Label getStatus() { return status; }
}
