package com.bookstore.client.navigation;

import com.bookstore.client.api.CatalogClient;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.controller.CatalogController;
import com.bookstore.client.controller.AdminBooksController;
import com.bookstore.client.model.ClientSession;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class Navigator {
    private final Stage stage;
    private final CatalogClient catalog;
    private final ClientSession session;
    private final SessionTokens tokens;

    public Navigator(Stage stage, CatalogClient catalog, ClientSession session, SessionTokens tokens) {
        this.stage = stage;
        this.catalog = catalog;
        this.session = session;
        this.tokens = tokens;
    }
    public void showLogin(Parent view) { show(view); }

    public void showCatalog(Runnable logout) {
        CatalogController controller = new CatalogController(catalog, logout);
        show(controller.getView());
        stage.setWidth(1100);
        stage.setHeight(650);
        controller.loadCatalog();
    }

    public void showAdminHome(Runnable logout) {
        AdminBooksController controller = new AdminBooksController(catalog, session, tokens, logout);
        show(controller.getView());
        stage.setWidth(780);
        stage.setHeight(680);
        controller.loadFormChoices();
    }

    private void show(Parent root) {
        if (stage.getScene() == null) stage.setScene(new Scene(root, 440, 330));
        else stage.getScene().setRoot(root);
    }
}
