package com.bookstore.client.controller;

import com.bookstore.client.adapter.CentimePrice;
import com.bookstore.client.adapter.MadPriceAdapter;
import com.bookstore.client.api.CatalogApi;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.*;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class AdminBooksController {
    private final CatalogApi catalog;
    private final ClientSession session;
    private final ComboBox<BookResponse> books = new ComboBox<>();
    private final ComboBox<AuthorResponse> authors = new ComboBox<>();
    private final ComboBox<CategoryResponse> categories = new ComboBox<>();
    private final TextField title = new TextField();
    private final TextField price = new TextField();
    private final TextField cover = new TextField();
    private final Button newBook = new Button("New book");
    private final Button create = new Button("Create");
    private final Button update = new Button("Save changes");
    private final Button reload = new Button("Reload");
    private final Button signOut = new Button("Sign out");
    private final Label status = new Label();
    private final VBox form;
    private final VBox view;
    private boolean busy;
    private boolean active = true;

    public AdminBooksController(CatalogApi catalog, ClientSession session, BiConsumer<Button, Label> logout) {
        this.catalog = catalog;
        this.session = session;
        books.setPromptText("Select a book to edit");
        authors.setPromptText("Select an author");
        categories.setPromptText("Select a category");
        books.setMaxWidth(Double.MAX_VALUE);
        authors.setMaxWidth(Double.MAX_VALUE);
        categories.setMaxWidth(Double.MAX_VALUE);
        price.setPromptText("Example: 120.50");
        cover.setPromptText("Optional cover reference");
        books.setConverter(new StringConverter<>() {
            @Override public String toString(BookResponse book) {
                return book == null ? "" : book.id() + " — " + book.title();
            }
            @Override public BookResponse fromString(String text) {
                throw new UnsupportedOperationException("Book selection is not editable");
            }
        });
        books.valueProperty().addListener((observable, previous, selected) -> {
            if (selected != null) fillForm(selected);
            updateButtons();
        });
        newBook.setOnAction(event -> clearForm());
        create.setOnAction(event -> save(false));
        update.setOnAction(event -> save(true));
        reload.setOnAction(event -> loadFormChoices());
        signOut.setOnAction(event -> { active = false; logout.accept(signOut, status); });
        status.setWrapText(true);
        form = new VBox(8, books, new HBox(8, newBook, reload), new Label("Title"), title,
                new Label("Author"), authors, new Label("Category"), categories,
                new Label("Price (MAD)"), price, new Label("Cover reference"), cover, new HBox(8, create, update));
        view = new VBox(12, new Label("Manage books"), form, signOut, status);
        view.setPadding(new Insets(24));
        updateButtons();
    }

    public Parent getView() { return view; }

    public void loadFormChoices() {
        if (busy || !active) return;
        BookResponse selected = books.getValue();
        long selectedId = selected == null ? 0 : selected.id();
        runRequest(() -> new FormChoices(catalog.listBooks(null), catalog.listAuthors(), catalog.listCategories()), choices -> {
            books.getItems().setAll(choices.books());
            authors.getItems().setAll(choices.authors());
            categories.getItems().setAll(choices.categories());
            BookResponse previous = choices.books().stream().filter(book -> book.id() == selectedId).findFirst().orElse(null);
            if (previous == null) clearForm();
            else { books.setValue(previous); fillForm(previous); }
            updateButtons();
            status.setText(choices.authors().isEmpty() || choices.categories().isEmpty()
                    ? "Authors and categories must be available before a book can be saved." : "Book form loaded.");
        }, "Loading books, authors and categories…", false);
    }

    private void fillForm(BookResponse book) {
        title.setText(book.title());
        price.setText(book.formattedPrice());
        cover.setText(book.coverReference() == null ? "" : book.coverReference());
        authors.setValue(authors.getItems().stream().filter(author -> author.id() == book.authorId()).findFirst().orElse(null));
        categories.setValue(categories.getItems().stream().filter(category -> category.id() == book.categoryId()).findFirst().orElse(null));
    }

    private void clearForm() {
        books.setValue(null);
        title.clear();
        price.clear();
        cover.clear();
        authors.setValue(null);
        categories.setValue(null);
        status.setText("Enter the new book information.");
        updateButtons();
    }

    private void save(boolean editing) {
        if (busy || !active) return;
        BookInput input;
        long bookId;
        String token;
        try {
            if (!session.isAdmin()) throw new IllegalArgumentException("An administrator session is required");
            AuthorResponse author = authors.getValue();
            CategoryResponse category = categories.getValue();
            BookResponse selected = books.getValue();
            if (author == null || category == null) throw new IllegalArgumentException("Select an author and a category");
            if (editing && selected == null) throw new IllegalArgumentException("Select a book to edit");
            CentimePrice enteredPrice = new MadPriceAdapter(new BigDecimal(price.getText().strip()));
            input = new BookInput(title.getText(), author.id(), category.id(), enteredPrice.getCentimes(), cover.getText());
            bookId = editing ? selected.id() : 0;
            token = session.getToken(); // Capture session data on the JavaFX thread.
            if (token == null || token.isBlank()) throw new IllegalArgumentException("Sign in before saving a book");
        } catch (NumberFormatException exception) {
            status.setText("Enter a valid MAD price, such as 120.50.");
            return;
        } catch (IllegalArgumentException exception) {
            status.setText(exception.getMessage());
            return;
        }
        runRequest(() -> editing ? catalog.editBook(bookId, input, token) : catalog.addBook(input, token), saved -> {
            books.getItems().removeIf(existing -> existing.id() == saved.id());
            books.getItems().add(saved);
            books.setValue(saved);
            fillForm(saved);
            updateButtons();
            status.setText("Book " + saved.id() + " saved successfully.");
        }, "Saving book…", true);
    }

    private void setBusy(boolean value, boolean writing) {
        busy = value;
        form.setDisable(value);
        signOut.setDisable(value && writing); // Do not leave while a save may still be committing.
        updateButtons();
    }

    private void updateButtons() {
        boolean choices = !authors.getItems().isEmpty() && !categories.getItems().isEmpty();
        create.setDisable(busy || !choices || books.getValue() != null);
        update.setDisable(busy || !choices || books.getValue() == null);
    }

    private <T> void runRequest(Callable<T> operation, Consumer<T> success, String loadingMessage, boolean writing) {
        setBusy(true, writing);
        status.setText(loadingMessage);
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return operation.call(); }
        };
        task.setOnSucceeded(event -> {
            if (!active) return;
            setBusy(false, writing);
            success.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            if (!active) return;
            setBusy(false, writing);
            status.setText(errorMessage(task.getException(), writing));
        });
        Thread worker = new Thread(task, "bookstore-admin-books");
        worker.setDaemon(true);
        worker.start();
    }

    private static String errorMessage(Throwable error, boolean writing) {
        if (error instanceof GatewayException gatewayError) {
            switch (gatewayError.getStatusCode()) {
                case 400: return "Invalid book information. Reload and check the selected author/category.";
                case 401: return "Your session expired. Sign out and sign in again.";
                case 403: return "Your account cannot manage books.";
                case 404: return "This book no longer exists. Reload the list.";
            }
        }
        if (writing) return "The save could not be confirmed. Reload and check before submitting again.";
        if (error instanceof IOException) return "Could not reach Catalog through Gateway.";
        return "Could not complete the request.";
    }

    private record FormChoices(List<BookResponse> books, List<AuthorResponse> authors, List<CategoryResponse> categories) { }
}
