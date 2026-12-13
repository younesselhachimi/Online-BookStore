package com.bookstore.client.navigation;

import com.bookstore.client.api.CartClient;
import com.bookstore.client.api.CatalogClient;
import com.bookstore.client.api.OrderClient;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.api.StockClient;
import com.bookstore.client.controller.AdminBooksController;
import com.bookstore.client.controller.AdminStockController;
import com.bookstore.client.controller.CartController;
import com.bookstore.client.controller.CatalogController;
import com.bookstore.client.controller.CheckoutController;
import com.bookstore.client.controller.CustomerMenuController;
import com.bookstore.client.controller.OrdersController;
import com.bookstore.client.model.CartViewModel;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.view.AdminMenuView;
import com.bookstore.client.view.Headings;

import java.util.Objects;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public final class Navigator {
    private static final double WIDTH = 1200;
    private static final double HEIGHT = 780;
    private static final double MIN_WIDTH = 960;
    private static final double MIN_HEIGHT = 640;
    private static final double LOGIN_WIDTH = 460;

    private final Stage stage;
    private final CatalogClient catalog;
    private final CartClient carts;
    private final OrderClient orders;
    private final StockClient stock;
    private final ClientSession session;
    private final SessionTokens tokens;
    private CartViewModel cart = new CartViewModel();
    private Runnable logout = () -> { };

    public Navigator(Stage stage, CatalogClient catalog, CartClient carts, OrderClient orders, StockClient stock,
                     ClientSession session, SessionTokens tokens) {
        this.stage = stage;
        this.catalog = catalog;
        this.carts = carts;
        this.orders = orders;
        this.stock = stock;
        this.session = session;
        this.tokens = tokens;
    }

    public void showLogin(Parent view) {
        VBox card = new VBox(4, Headings.title("Online Bookstore"), view);
        card.getStyleClass().add("card");
        card.setMaxSize(LOGIN_WIDTH, Region.USE_PREF_SIZE);
        show(new StackPane(card));
    }

    public void showCatalog(Runnable logout) {
        this.logout = logout;
        cart = new CartViewModel();
        catalogScreen();
    }

    public void showAdminHome(Runnable logout) {
        this.logout = logout;
        adminHome();
    }

    private void catalogScreen() {
        CatalogController controller = new CatalogController(catalog, logout);
        CustomerMenuController menu = new CustomerMenuController(carts, session, tokens,
                controller.selectedBookProperty(), this::cartScreen, this::customerOrders);
        BorderPane root = new BorderPane(controller.getView());
        root.setTop(menu.getView());
        show(root);
        controller.loadCatalog();
    }

    private void cartScreen() {
        CartController controller = new CartController(carts, catalog, session, tokens, cart,
                this::checkoutScreen, this::catalogScreen);
        show(controller.getView());
        controller.loadCart();
    }

    private void checkoutScreen() {
        CheckoutController controller = new CheckoutController(orders, session, tokens, cart,
                this::cartScreen, this::customerOrders);
        show(controller.getView());
    }

    private void customerOrders() {
        OrdersController controller = OrdersController.forCustomer(orders, session, tokens, this::catalogScreen);
        show(controller.getView());
        controller.loadOrders();
    }

    private void adminHome() {
        AdminBooksController controller = new AdminBooksController(catalog, session, tokens, logout);
        AdminMenuView menu = new AdminMenuView();
        menu.getStock().setOnAction(event -> adminStock());
        menu.getOrders().setOnAction(event -> adminOrders());
        BorderPane root = new BorderPane(controller.getView());
        root.setTop(menu);
        show(root);
        controller.loadFormChoices();
    }

    private void adminStock() {
        AdminStockController controller = new AdminStockController(catalog, stock, session, tokens, this::adminHome);
        show(controller.getView());
        controller.loadBooks();
    }

    private void adminOrders() {
        OrdersController controller = OrdersController.forAdmin(orders, session, tokens, this::adminHome);
        show(controller.getView());
        controller.loadOrders();
    }

    private void show(Parent root) {
        if (stage.getScene() == null) {
            Scene scene = new Scene(root, WIDTH, HEIGHT);
            scene.getStylesheets().add(Objects.requireNonNull(
                    Navigator.class.getResource("/styles/bookstore.css"), "Missing stylesheet").toExternalForm());
            stage.setScene(scene);
            stage.setMinWidth(MIN_WIDTH);
            stage.setMinHeight(MIN_HEIGHT);
        } else stage.getScene().setRoot(root);
    }
}
