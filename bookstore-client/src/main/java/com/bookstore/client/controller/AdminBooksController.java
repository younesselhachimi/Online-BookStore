package com.bookstore.client.controller;

import com.bookstore.client.adapter.CentimePrice;
import com.bookstore.client.adapter.MadPriceAdapter;
import com.bookstore.client.api.CatalogClient;
import com.bookstore.client.api.SessionExpiredException;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.view.AdminBooksView;
import com.bookstore.client.view.AdminLookupDialogs;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.*;
import javafx.animation.PauseTransition;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.util.Duration;
import javafx.scene.Parent;
import javafx.scene.control.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class AdminBooksController {
    private final CatalogClient catalog;
    private final ClientSession session;
    private final AdminBooksView view = new AdminBooksView();
    private final ListView<BookResponse> bookList = view.getBookList();
    private final ObservableList<BookResponse> allBooks = view.getAllBooks();
    private final PauseTransition coverPause = new PauseTransition(Duration.millis(500));
    private final ComboBox<AuthorResponse> authors = view.getAuthors();
    private final ComboBox<CategoryResponse> categories = view.getCategories();
    private final TextField title = view.getTitle();
    private final TextField price = view.getPrice();
    private final TextField cover = view.getCover();
    private final Button newBook = view.getNewBook();
    private final Button create = view.getCreate();
    private final Button update = view.getUpdate();
    private final Button reload = view.getReload();
    private final Button signOut = view.getSignOut();
    private final Label status = view.getStatus();
    private final SessionTokens tokens;
    private final Runnable logout;
    private final long loginGeneration; // The login this screen was opened for.
    private BookResponse editing;
    private boolean busy;
    private boolean active = true;

    public AdminBooksController(CatalogClient catalog, ClientSession session, SessionTokens tokens, Runnable logout) {
        this.catalog = catalog;
        this.session = session;
        this.tokens = tokens;
        this.logout = logout;
        this.loginGeneration = Objects.requireNonNull(session.snapshot(),
                "Sign in before opening the admin screen").generation();
        bookList.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected != null && selected != editing) startEditing(selected);
        });
        view.getCancel().setOnAction(event -> clearForm());
        coverPause.setOnFinished(event -> previewCover());
        cover.textProperty().addListener((observable, before, text) -> coverPause.playFromStart());
        cover.setOnAction(event -> previewCover());
        view.getAddAuthor().setOnAction(event -> addAuthor());
        view.getAddCategory().setOnAction(event -> addCategory());
        newBook.setOnAction(event -> clearForm());
        create.setOnAction(event -> save(false));
        update.setOnAction(event -> save(true));
        reload.setOnAction(event -> loadFormChoices());
        signOut.setOnAction(event -> {
            active = false;
            signOut.setDisable(true);
            status.setText("Signing out...");
            logout.run();
        });
        updateButtons();
    }

    public Parent getView() { return view; }

    /** Signs out like the screen's own sign-out, which waits while a save may still be committing. */
    public void requestSignOut() { signOut.fire(); }

    private void previewCover() {
        String reference = cover.getText();
        if (reference == null || reference.isBlank())
            view.getCoverPreview().showHint(editing == null
                    ? "Paste a cover link to preview it here."
                    : "This book has no cover yet.");
        else
            view.getCoverPreview().setReference(reference);
    }

    private void startEditing(BookResponse book) {
        editing = book;
        view.setEditing(book);
        fillForm(book);
        status.setText("");
        updateButtons();
    }

    private void showInList(BookResponse book) {
        if (book == null) bookList.getSelectionModel().clearSelection();
        else {
            bookList.getSelectionModel().select(book);
            bookList.scrollTo(book);
        }
    }

    public void loadFormChoices() {
        if (busy || !active) return;
        long selectedId = editing == null ? 0 : editing.id();
        runRequest(() -> new FormChoices(catalog.listBooks(null), catalog.listAuthors(), catalog.listCategories()), choices -> {
            allBooks.setAll(choices.books());
            authors.getItems().setAll(choices.authors());
            categories.getItems().setAll(choices.categories());
            BookResponse previous = choices.books().stream().filter(book -> book.id() == selectedId).findFirst().orElse(null);
            if (previous == null) clearForm();
            else { startEditing(previous); showInList(previous); }
            updateButtons();
            status.setText(choices.authors().isEmpty() || choices.categories().isEmpty()
                    ? "Authors and categories must be available before a book can be saved." : "");
        }, "Loading books, authors and categories…", false);
    }

    private void addAuthor() {
        if (busy || !active || !session.isAdmin()) return;
        AdminLookupDialogs.author(view.getScene().getWindow()).ifPresent(this::saveAuthor);
    }

    private void saveAuthor(AuthorInput input) {
        runRequest(() -> tokens.call(loginGeneration, token -> catalog.addAuthor(input, token)), result -> {
            AuthorResponse selected = result.selectedAuthor();
            if (selected != null) {
                selectAuthor(selected);
                status.setText(result.createdAuthor() != null ? "Author created and selected." : "Existing author reused and selected.");
            } else {
                status.setText("Choose which author to use.");
                AdminLookupDialogs.chooseAuthor(view.getScene().getWindow(), result.matches(), !input.differentPerson())
                        .ifPresent(choice -> {
                            if (choice.author() == null) saveAuthor(input.asDifferentPerson());
                            else { selectAuthor(choice.author()); status.setText("Author selected by ID."); }
                        });
            }
        }, "Saving author...", true);
    }

    private void selectAuthor(AuthorResponse author) {
        authors.getItems().removeIf(existing -> existing.id() == author.id());
        authors.getItems().add(author);
        authors.setValue(author);
        updateButtons();
    }

    private void addCategory() {
        if (busy || !active || !session.isAdmin()) return;
        AdminLookupDialogs.category(view.getScene().getWindow()).ifPresent(name -> {
            if (name.isBlank() || name.indexOf('\0') >= 0) { status.setText("Enter a valid category name."); return; }
            runRequest(() -> tokens.call(loginGeneration, token -> catalog.addCategory(name, token)), saved -> {
                categories.getItems().removeIf(existing -> existing.id() == saved.id());
                categories.getItems().add(saved);
                categories.setValue(saved);
                updateButtons();
                status.setText("Category created and selected.");
            }, "Saving category...", true);
        });
    }

    private void fillForm(BookResponse book) {
        title.setText(book.title());
        price.setText(book.formattedPrice());
        cover.setText(book.coverReference() == null ? "" : book.coverReference());
        previewCover();
        authors.setValue(authors.getItems().stream().filter(author -> author.id() == book.authorId()).findFirst().orElse(null));
        categories.setValue(categories.getItems().stream().filter(category -> category.id() == book.categoryId()).findFirst().orElse(null));
    }

    private void clearForm() {
        editing = null;
        view.setEditing(null);
        showInList(null);
        title.clear();
        price.clear();
        cover.clear();
        coverPause.stop();
        previewCover();
        authors.setValue(null);
        categories.setValue(null);
        status.setText("");
        updateButtons();
    }

    private void save(boolean editing) {
        if (busy || !active) return;
        BookInput input;
        long bookId;
        try {
            if (!session.isAdmin()) throw new IllegalArgumentException("An administrator session is required");
            AuthorResponse author = authors.getValue();
            CategoryResponse category = categories.getValue();
            BookResponse selected = this.editing;
            if (author == null || category == null) throw new IllegalArgumentException("Select an author and a category");
            if (editing && selected == null) throw new IllegalArgumentException("Select a book to edit");
            CentimePrice enteredPrice = new MadPriceAdapter(new BigDecimal(price.getText().strip()));
            input = new BookInput(title.getText(), author.id(), category.id(), enteredPrice.getCentimes(), cover.getText());
            bookId = editing ? selected.id() : 0;
        } catch (NumberFormatException exception) {
            status.setText("Enter a valid MAD price, such as 120.50.");
            return;
        } catch (IllegalArgumentException exception) {
            status.setText(exception.getMessage());
            return;
        }
        runRequest(() -> tokens.call(loginGeneration, token -> editing
                ? catalog.editBook(bookId, input, token)
                : catalog.addBook(input, token)), saved -> {
            allBooks.removeIf(existing -> existing.id() == saved.id());
            allBooks.add(saved);
            startEditing(saved);
            showInList(saved);
            status.setText(editing ? "Changes saved." : "Book created.");
        }, "Saving book…", true);
    }

    private void setBusy(boolean value, boolean writing) {
        busy = value;
        view.setFormDisabled(value);
        signOut.setDisable(value && writing); // Do not leave while a save may still be committing.
        updateButtons();
    }

    private void updateButtons() {
        boolean choices = !authors.getItems().isEmpty() && !categories.getItems().isEmpty();
        create.setDisable(busy || !choices || editing != null);
        update.setDisable(busy || !choices || editing == null);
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
            Throwable failure = task.getException();
            if (failure instanceof SessionExpiredException expired) {
                active = false;
                status.setText(expired.getMessage());
                if (session.endedLogin(expired.getLoginGeneration())) {
                    logout.run();
                } else {
                    // This screen belongs to an older login: it must not modify or sign out the current session.
                    view.setFormDisabled(true);
                    signOut.setDisable(true);
                }
                return;
            }
            status.setText(errorMessage(failure, writing));
        });
        Thread worker = new Thread(task, "bookstore-admin-books");
        worker.setDaemon(true);
        worker.start();
    }

    private static String errorMessage(Throwable error, boolean writing) {
        if (error instanceof GatewayException gatewayError) {
            switch (gatewayError.getStatusCode()) {
                case 400: return "Invalid information. Check the name, birth date or book fields.";
                case 401: return "Your session expired. Sign out and sign in again.";
                case 403: return "Your account cannot manage books.";
                case 404: return "This book no longer exists. Reload the list.";
                case 409: return "This category already exists. Reload and select it from the category list.";
            }
        }
        if (writing) return "The save could not be confirmed. Reload and check before submitting again.";
        if (error instanceof IOException) return "Could not reach Catalog through Gateway.";
        return "Could not complete the request.";
    }

    private record FormChoices(List<BookResponse> books, List<AuthorResponse> authors, List<CategoryResponse> categories) { }
}
