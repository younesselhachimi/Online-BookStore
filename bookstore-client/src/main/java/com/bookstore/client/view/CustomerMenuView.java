package com.bookstore.client.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Customer navigation bar: brand on the left; status, orders, cart and sign-out on the right.
 * Books are added from the catalogue cards, which trigger the (hidden) add-to-cart control
 * with its quantity of 1; quantities are changed in the cart.
 */
public final class CustomerMenuView extends HBox {
    private final Spinner<Integer> quantity = new Spinner<>(1, 99, 1);
    private final Button addToCart = new Button("Add to cart");
    private final Button browse = new Button("Browse books");
    private final Button cart = new Button("Cart");
    private final Button orders = new Button("My orders");
    private final Button signOut = new Button("Sign out");
    private final Label status = new Label();

    public CustomerMenuView() {
        super(10);
        getStyleClass().add("nav-bar");
        setAlignment(Pos.CENTER_LEFT);
        setPadding(new Insets(12, 24, 12, 24));

        Label logo = new Label("B");
        logo.getStyleClass().add("brand-logo");
        Label name = new Label("Online Bookstore");
        name.getStyleClass().add("brand-name");
        HBox brand = new HBox(10, logo, name);
        brand.setAlignment(Pos.CENTER_LEFT);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        quantity.setEditable(true);
        quantity.setPrefWidth(80);
        for (var hidden : new javafx.scene.Node[]{quantity, addToCart}) {
            hidden.setVisible(false);
            hidden.setManaged(false);
        }
        status.getStyleClass().add("nav-status");
        browse.getStyleClass().add("nav-button");
        orders.getStyleClass().add("nav-button");
        signOut.getStyleClass().add("nav-button");
        cart.getStyleClass().add("nav-cart");

        getChildren().addAll(brand, spacer, status, quantity, addToCart, browse, orders, cart, signOut);
    }

    public Spinner<Integer> getQuantity() { return quantity; }
    public Button getAddToCart() { return addToCart; }
    public Button getBrowse() { return browse; }
    public Button getCart() { return cart; }
    public Button getOrders() { return orders; }
    public Button getSignOut() { return signOut; }
    public Label getStatus() { return status; }
}
