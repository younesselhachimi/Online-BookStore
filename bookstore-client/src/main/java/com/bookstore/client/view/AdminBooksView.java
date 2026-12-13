package com.bookstore.client.view;

import com.bookstore.client.model.*;
import javafx.util.StringConverter;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Owns controls and layout; the controller supplies actions. */
public final class AdminBooksView extends VBox {
    private final ComboBox<BookResponse> books = new ComboBox<>();
    private final ComboBox<AuthorResponse> authors = new ComboBox<>();
    private final ComboBox<CategoryResponse> categories = new ComboBox<>();
    private final TextField title = new TextField();
    private final TextField price = new TextField();
    private final TextField cover = new TextField();
    private final Button addAuthor = new Button("Add author");
    private final Button addCategory = new Button("Add category");
    private final Button newBook = new Button("New book");
    private final Button create = new Button("Create");
    private final Button update = new Button("Save changes");
    private final Button reload = new Button("Reload");
    private final Button signOut = new Button("Sign out");
    private final Label status = new Label();
    private final VBox form;

    public AdminBooksView() {
        super(12);
        create.getStyleClass().add("primary");
        update.getStyleClass().add("primary");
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
        status.setWrapText(true);
        form = new VBox(8, books, new HBox(8, newBook, reload), new Label("Title"), title,
                new Label("Author"), new HBox(8, authors, addAuthor), new Label("Category"), new HBox(8, categories, addCategory),
                new Label("Price (MAD)"), price, new Label("Cover reference"), cover, new HBox(8, create, update));
        getChildren().addAll(Headings.title("Manage books"), form, signOut, status);
        setPadding(new Insets(24));
    }

    public ComboBox<BookResponse> getBooks() { return books; }
    public ComboBox<AuthorResponse> getAuthors() { return authors; }
    public ComboBox<CategoryResponse> getCategories() { return categories; }
    public TextField getTitle() { return title; }
    public TextField getPrice() { return price; }
    public TextField getCover() { return cover; }
    public Button getAddAuthor() { return addAuthor; }
    public Button getAddCategory() { return addCategory; }
    public Button getNewBook() { return newBook; }
    public Button getCreate() { return create; }
    public Button getUpdate() { return update; }
    public Button getReload() { return reload; }
    public Button getSignOut() { return signOut; }
    public Label getStatus() { return status; }

    public void setFormDisabled(boolean disabled) { form.setDisable(disabled); }
}
