package com.bookstore.client.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/** Admin navigation bar shown on every admin screen: Books · Stock · Orders · Sign out. */
public final class AdminMenuView extends HBox {
    /** The admin screen a bar belongs to; its button is highlighted. */
    public enum Section { BOOKS, STOCK, ORDERS }

    private final Button books = new Button("Books");
    private final Button stock = new Button("Stock");
    private final Button orders = new Button("Orders");
    private final Button signOut = new Button("Sign out");

    public AdminMenuView(Section current) {
        super(10);
        getStyleClass().add("nav-bar");
        setAlignment(Pos.CENTER_LEFT);
        setPadding(new Insets(12, 24, 12, 24));

        Label logo = new Label("B");
        logo.getStyleClass().add("brand-logo");
        Label name = new Label("Online Bookstore");
        name.getStyleClass().add("brand-name");
        Label role = new Label("ADMIN");
        role.getStyleClass().add("nav-role");
        HBox brand = new HBox(10, logo, name, role);
        brand.setAlignment(Pos.CENTER_LEFT);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        for (Button button : new Button[]{books, stock, orders, signOut}) button.getStyleClass().add("nav-button");
        Button active = switch (current) {
            case BOOKS -> books;
            case STOCK -> stock;
            case ORDERS -> orders;
        };
        active.getStyleClass().add("current");

        getChildren().addAll(brand, spacer, books, stock, orders, signOut);
    }

    public Button getBooks() { return books; }
    public Button getStock() { return stock; }
    public Button getOrders() { return orders; }
    public Button getSignOut() { return signOut; }
}
