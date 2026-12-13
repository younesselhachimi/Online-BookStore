package com.bookstore.client.controller;

import com.bookstore.client.api.CatalogClient;
import com.bookstore.client.view.CatalogView;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.AuthorResponse;
import com.bookstore.client.model.CategoryResponse;
import com.bookstore.client.view.CoverView;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.concurrent.Task;
import javafx.scene.Parent;
import javafx.scene.control.*;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class CatalogController {
    private final CatalogClient catalog;
    private final CatalogView view = new CatalogView();
    private final TextField search = view.getSearch();
    private final ComboBox<AuthorResponse> authors = view.getAuthors();
    private final ComboBox<CategoryResponse> categories = view.getCategories();
    private final Button clearFilters = view.getClearFilters();
    private final CoverView cover = view.getCover();
    private final Button searchButton = view.getSearchButton();
    private final Button reload = view.getReload();
    private final Button details = view.getDetails();
    private final Button signOut = view.getSignOut();
    private final Label status = view.getStatus();
    private final TableView<BookResponse> table = view.getTable();
    private boolean busy;
    private boolean active = true;
    private boolean updatingFilters;

    public CatalogController(CatalogClient catalog, Runnable logout) {
        this.catalog = catalog;
        table.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, selected) -> {
                    updateDetailsButton();
                    if (selected == null) cover.clear();
                    else cover.setReference(selected.coverReference());
                });
        searchButton.setOnAction(event -> loadBooks());
        search.setOnAction(event -> loadBooks());
        // React to the selected value itself, not to the dropdown's action event: the category
        // dropdown is only a model for the category list and, not being displayed, fires no action.
        authors.valueProperty().addListener((observable, before, after) -> onFilterChanged());
        categories.valueProperty().addListener((observable, before, after) -> onFilterChanged());
        clearFilters.setOnAction(event -> resetFilters());
        reload.setOnAction(event -> loadCatalog());
        details.setOnAction(event -> showSelectedBook());
        signOut.setOnAction(event -> {
            active = false; // Ignore late catalog responses after leaving this screen.
            cover.clear();
            signOut.setDisable(true);
            status.setText("Signing out...");
            logout.run();
        });
        updateDetailsButton();
    }

    public Parent getView() { return view; }

    /** Shows an "Add to cart" button on each card; the book is selected before the action runs. */
    public void setOnAddToCart(Consumer<BookResponse> action) { view.setOnAddToCart(action); }

    public ReadOnlyObjectProperty<BookResponse> selectedBookProperty() {
        return table.getSelectionModel().selectedItemProperty();
    }

    public void loadCatalog() {
        if (busy || !active) return;
        Long previousAuthor = selectedAuthorId();
        Long previousCategory = selectedCategoryId();
        runRequest(() -> new FilterChoices(catalog.listAuthors(), catalog.listCategories()), choices -> {
            updatingFilters = true;
            try {
                authors.getItems().setAll(choices.authors());
                categories.getItems().setAll(choices.categories());
                authors.setValue(choices.authors().stream()
                        .filter(author -> previousAuthor != null && author.id() == previousAuthor).findFirst().orElse(null));
                categories.setValue(choices.categories().stream()
                        .filter(category -> previousCategory != null && category.id() == previousCategory).findFirst().orElse(null));
            } finally { updatingFilters = false; }
            loadBooks();
        }, "Loading filter choices…");
    }

    public void loadBooks() {
        if (busy || !active) return;
        String title = search.getText(); // Capture controls on the JavaFX application thread.
        Long authorId = selectedAuthorId();
        Long categoryId = selectedCategoryId();
        // Keep the current books on screen (dimmed) until the new ones arrive: no flicker.
        if (table.getItems().isEmpty()) table.setPlaceholder(new Label("Loading books…"));
        runRequest(() -> catalog.listBooks(title, authorId, categoryId), books -> {
            table.getItems().setAll(books);
            if (books.isEmpty()) {
                boolean filtered = !title.isBlank() || authorId != null || categoryId != null;
                String message = filtered ? "No books match these filters." : "The catalog has no books yet.";
                table.setPlaceholder(new Label(message));
                status.setText(message);
            } else status.setText(books.size() + " book(s) found.");
        }, "Loading books…");
    }

    private void onFilterChanged() {
        if (!updatingFilters) loadBooks();
    }

    private void resetFilters() {
        updatingFilters = true;
        try {
            search.clear();
            authors.setValue(null);
            categories.setValue(null);
        } finally { updatingFilters = false; }
        loadBooks();
    }

    private Long selectedAuthorId() {
        return authors.getValue() == null ? null : authors.getValue().id();
    }

    private Long selectedCategoryId() {
        return categories.getValue() == null ? null : categories.getValue().id();
    }

    private void showSelectedBook() {
        BookResponse selected = table.getSelectionModel().getSelectedItem();
        if (busy || !active || selected == null) return;
        long id = selected.id(); // Titles may be duplicated; fetch the selected ID.
        runRequest(() -> catalog.getBook(id), book -> {
            status.setText("");
            cover.setReference(book.coverReference());
            Alert dialog = new Alert(Alert.AlertType.INFORMATION);
            dialog.initOwner(view.getScene().getWindow());
            dialog.setTitle("Book details");
            dialog.setHeaderText(book.title());
            String coverAvailability = book.coverReference() == null || book.coverReference().isBlank()
                    ? "Not available" : "Available";
            dialog.setContentText("Book ID: " + book.id() + "\nAuthor: " + book.authorName()
                    + "\nCategory: " + book.categoryName() + "\nPrice: " + book.formattedPrice()
                    + " MAD\nCover: " + coverAvailability);
            dialog.showAndWait();
        }, "Loading book details…");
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
        authors.setDisable(value);
        categories.setDisable(value);
        clearFilters.setDisable(value);
        reload.setDisable(value);
        table.setDisable(value);
        view.setLoading(value);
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

    private record FilterChoices(List<AuthorResponse> authors, List<CategoryResponse> categories) { }
}
