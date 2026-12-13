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
import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.CartViewModel;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.view.AdminMenuView;
import com.bookstore.client.view.Headings;

import java.util.Objects;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableObjectValue;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Label;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;

public final class Navigator {
    private static final double WIDTH = 1200;
    private static final double HEIGHT = 780;
    private static final double MIN_WIDTH = 960;
    private static final double MIN_HEIGHT = 640;
    private static final double TITLE_BAR_ALLOWANCE = 60; // Window frame and title bar.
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
        Label logo = new Label("B");
        logo.getStyleClass().add("brand-logo");
        Label name = Headings.title("Online Bookstore");
        Label tagline = new Label("Your corner of the bookshop. Sign in to browse the shelves and follow your orders.");
        tagline.getStyleClass().add("login-tagline");
        tagline.setWrapText(true);
        VBox brand = new VBox(6, logo, name, tagline);
        brand.setAlignment(Pos.CENTER);
        VBox card = new VBox(4, brand, view);
        card.getStyleClass().addAll("card", "login-card");
        card.setMaxSize(LOGIN_WIDTH, Region.USE_PREF_SIZE);
        StackPane page = new StackPane(card);
        page.getStyleClass().add("login-page");
        show(page);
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
        CustomerMenuController menu = customerBar(controller.selectedBookProperty());
        controller.setOnAddToCart(book -> menu.addSelectedToCart());
        show(withBar(menu, controller.getView()));
        controller.loadCatalog();
    }

    private void cartScreen() {
        CartController controller = new CartController(carts, catalog, session, tokens, cart,
                this::checkoutScreen, this::catalogScreen);
        show(withBar(customerBar(new SimpleObjectProperty<>()), controller.getView()));
        controller.loadCart();
    }

    private void checkoutScreen() {
        CheckoutController controller = new CheckoutController(orders, session, tokens, cart,
                this::cartScreen, this::customerOrders);
        show(withBar(customerBar(new SimpleObjectProperty<>()), controller.getView()));
    }

    private void customerOrders() {
        OrdersController controller = OrdersController.forCustomer(orders, session, tokens, this::catalogScreen);
        show(withBar(customerBar(new SimpleObjectProperty<>()), controller.getView()));
        controller.loadOrders();
    }

    /** The customer navigation bar shown on every customer screen. */
    private CustomerMenuController customerBar(ObservableObjectValue<BookResponse> selectedBook) {
        CustomerMenuController menu = new CustomerMenuController(carts, session, tokens,
                selectedBook, this::cartScreen, this::customerOrders);
        menu.setOnSignOut(logout);
        menu.setOnBrowse(this::catalogScreen);
        return menu;
    }

    private static Parent withBar(CustomerMenuController menu, Parent content) {
        return withBar(menu.getView(), content);
    }

    private static Parent withBar(Node bar, Parent content) {
        BorderPane root = new BorderPane(content);
        root.setTop(bar);
        return root;
    }

    private void adminHome() {
        AdminBooksController controller = new AdminBooksController(catalog, session, tokens, logout);
        AdminMenuView bar = adminBar(AdminMenuView.Section.BOOKS);
        bar.getSignOut().setOnAction(event -> controller.requestSignOut()); // Waits for a save in progress.
        show(withBar(bar, controller.getView()));
        controller.loadFormChoices();
    }

    private void adminStock() {
        AdminStockController controller = new AdminStockController(catalog, stock, session, tokens, this::adminHome);
        show(withBar(adminBar(AdminMenuView.Section.STOCK), controller.getView()));
        controller.loadBooks();
    }

    private void adminOrders() {
        OrdersController controller = OrdersController.forAdmin(orders, session, tokens, this::adminHome);
        show(withBar(adminBar(AdminMenuView.Section.ORDERS), controller.getView()));
        controller.loadOrders();
    }

    /** The admin navigation bar shown on every admin screen, with {@code current} highlighted. */
    private AdminMenuView adminBar(AdminMenuView.Section current) {
        AdminMenuView bar = new AdminMenuView(current);
        bar.getBooks().setOnAction(event -> adminHome());
        bar.getStock().setOnAction(event -> adminStock());
        bar.getOrders().setOnAction(event -> adminOrders());
        bar.getSignOut().setOnAction(event -> logout.run());
        return bar;
    }

    private void show(Parent root) {
        if (stage.getScene() == null) {
            // Fit the usable screen area (above the taskbar, after display scaling), so the
            // title bar and its close button stay visible on small or scaled screens.
            Rectangle2D screen = Screen.getPrimary().getVisualBounds();
            double usableHeight = screen.getHeight() - TITLE_BAR_ALLOWANCE;
            Scene scene = new Scene(root,
                    Math.min(WIDTH, screen.getWidth() * 0.95), Math.min(HEIGHT, usableHeight));
            scene.getStylesheets().add(Objects.requireNonNull(
                    Navigator.class.getResource("/styles/bookstore.css"), "Missing stylesheet").toExternalForm());
            stage.setScene(scene);
            stage.setMinWidth(Math.min(MIN_WIDTH, screen.getWidth()));
            stage.setMinHeight(Math.min(MIN_HEIGHT, usableHeight));
            stage.centerOnScreen();
        } else stage.getScene().setRoot(root);
    }
}
