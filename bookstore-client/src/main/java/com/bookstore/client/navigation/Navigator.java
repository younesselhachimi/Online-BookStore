package com.bookstore.client.navigation;

import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import java.util.function.BiConsumer;

public final class Navigator {
    private final Stage stage;

    public Navigator(Stage stage) { this.stage = stage; }
    public void showLogin(Parent view) { show(view); }

    public void showCatalog(BiConsumer<Button, Label> logout) {
        showSignedIn("Signed in as a customer.", logout);
    }

    public void showAdminHome(BiConsumer<Button, Label> logout) {
        showSignedIn("Signed in as staff.", logout);
    }

    private void showSignedIn(String title, BiConsumer<Button, Label> logout) {
        Label status = new Label();
        status.setWrapText(true);
        Button signOut = new Button("Sign out");
        signOut.setOnAction(event -> logout.accept(signOut, status));
        VBox root = new VBox(12, new Label(title), signOut, status);
        root.setPadding(new Insets(24));
        show(root);
    }

    private void show(Parent root) {
        if (stage.getScene() == null) stage.setScene(new Scene(root, 440, 330));
        else stage.getScene().setRoot(root);
    }
}
