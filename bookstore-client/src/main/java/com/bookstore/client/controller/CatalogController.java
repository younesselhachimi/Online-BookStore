package com.bookstore.client.controller;

import com.bookstore.client.api.CatalogApi;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.BookResponse;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public final class CatalogController {
    private final CatalogApi catalog;
    private final TextField search = new TextField();
    private final Button searchButton = new Button("Search");
    private final Button reload = new Button("Reload");
    private final Button details = new Button("View details");
    private final Button signOut = new Button("Sign out");
    private final Label status = new Label();
    private final TableView<BookResponse> table = new TableView<>();
    private final VBox view;
    private boolean busy;
    private boolean active = true;

    public CatalogController(CatalogApi catalog, BiConsumer<Button, Label> logout) {
        this.catalog = catalog;
        search.setPromptText("Search by book title");
        HBox.setHgrow(search, Priority.ALWAYS);
        TableColumn<BookResponse, String> price = column("Price (MAD)", BookResponse::formattedPrice);
        price.setComparator((first, second) -> new BigDecimal(first).compareTo(new BigDecimal(second)));
        table.getColumns().setAll(List.of(column("Title", BookResponse::title),
                column("Author", BookResponse::authorName), column("Category", BookResponse::categoryName), price));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("No books loaded."));
        VBox.setVgrow(table, Priority.ALWAYS);
        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, selected) -> updateDetailsButton());
        searchButton.setOnAction(event -> loadBooks());
        search.setOnAction(event -> loadBooks());
        reload.setOnAction(event -> loadBooks());
        details.setOnAction(event -> showSelectedBook());
        signOut.setOnAction(event -> {
            active = false; // Ignore late catalog responses after leaving this screen.
            logout.accept(signOut, status);
        });
        status.setWrapText(true);
        view = new VBox(12, new Label("Book catalog"), new HBox(8, search, searchButton, reload),
                table, new HBox(8, details, signOut), status);
        view.setPadding(new Insets(24));
        updateDetailsButton();
    }

    public Parent getView() { return view; }

    public void loadBooks() {
        if (busy || !active) return;
        String title = search.getText(); // Capture controls on the JavaFX application thread.
        table.getItems().clear();
        table.setPlaceholder(new Label("Loading books…"));
        runRequest(() -> catalog.listBooks(title), books -> {
            table.getItems().setAll(books);
            if (books.isEmpty()) {
                String message = title.isBlank() ? "The catalog has no books yet." : "No books match this title.";
                table.setPlaceholder(new Label(message));
                status.setText(message);
            } else status.setText(books.size() + " book(s) found.");
        }, "Loading books…");
    }

    private void showSelectedBook() {
        BookResponse selected = table.getSelectionModel().getSelectedItem();
        if (busy || !active || selected == null) return;
        long id = selected.id(); // Titles may be duplicated; fetch the selected ID.
        runRequest(() -> catalog.getBook(id), book -> {
            status.setText("");
            Alert dialog = new Alert(Alert.AlertType.INFORMATION);
            dialog.initOwner(view.getScene().getWindow());
            dialog.setTitle("Book details");
            dialog.setHeaderText(book.title());
            String cover = book.coverReference() == null || book.coverReference().isBlank()
                    ? "Not available" : "Available";
            dialog.setContentText("Book ID: " + book.id() + "\nAuthor: " + book.authorName()
                    + "\nCategory: " + book.categoryName() + "\nPrice: " + book.formattedPrice()
                    + " MAD\nCover: " + cover);
            dialog.showAndWait();
        }, "Loading book details…");
    }

    private TableColumn<BookResponse, String> column(String heading, Function<BookResponse, String> value) {
        TableColumn<BookResponse, String> column = new TableColumn<>(heading);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        return column;
    }

    private <T> void runRequest(Callable<T> operation, Consumer<T> success, String loadingMessage) {
        setBusy(true);
        status.setText(loadingMessage);
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return operation.call(); }
        };
        task.setOnSucceeded(event -> {
            if (!active) return;
            setBusy(false);
            success.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            if (!active) return;
            setBusy(false);
            if (table.getItems().isEmpty()) table.setPlaceholder(new Label("Books could not be loaded."));
            status.setText(errorMessage(task.getException()));
        });
        Thread worker = new Thread(task, "bookstore-catalog");
        worker.setDaemon(true);
        worker.start();
    }

    private void setBusy(boolean value) {
        busy = value;
        search.setDisable(value);
        searchButton.setDisable(value);
        reload.setDisable(value);
        table.setDisable(value);
        updateDetailsButton();
    }

    private void updateDetailsButton() {
        details.setDisable(busy || table.getSelectionModel().getSelectedItem() == null);
    }

    private static String errorMessage(Throwable error) {
        if (error instanceof GatewayException gatewayError) {
            return switch (gatewayError.getStatusCode()) {
                case 400 -> "The search request is invalid.";
                case 404 -> "This book is no longer available. Reload the catalog.";
                case 500, 502, 503, 504 -> "The catalog service is unavailable. Try again shortly.";
                default -> "Could not complete the catalog request.";
            };
        }
        if (error instanceof IOException) return "Could not load the catalog. Check the connection and try again.";
        return "Could not complete the request.";
    }
}
