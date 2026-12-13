package com.bookstore.client.navigation;

import com.bookstore.client.api.CatalogApi;
import com.bookstore.client.controller.CatalogController;
import com.bookstore.client.controller.AdminBooksController;
import com.bookstore.client.model.ClientSession;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import java.util.function.BiConsumer;

public final class Navigator {
    private final Stage stage;
    private final CatalogApi catalog;
    private final ClientSession session;

    public Navigator(Stage stage, CatalogApi catalog, ClientSession session) {
        this.stage = stage;
        this.catalog = catalog;
        this.session = session;
    }
    public void showLogin(Parent view) { show(view); }

    public void showCatalog(BiConsumer<Button, Label> logout) {
        CatalogController controller = new CatalogController(catalog, logout);
        show(controller.getView());
        stage.setWidth(900);
        stage.setHeight(600);
        controller.loadBooks();
    }

    public void showAdminHome(BiConsumer<Button, Label> logout) {
        AdminBooksController controller = new AdminBooksController(catalog, session, logout);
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
