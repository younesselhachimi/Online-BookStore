package com.bookstore.client.view;

import com.bookstore.client.model.*;
import javafx.util.StringConverter;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/**
 * Owns controls and layout; the controller supplies actions.
 *
 * Two clear modes: "New book" (one main action: Create book) and "Edit book" (one main
 * action: Save changes). The cover field explains what it accepts and shows a preview.
 */
public final class AdminBooksView extends VBox {
    private static final double FIELD_WIDTH = 420;

    private final ComboBox<BookResponse> books = new ComboBox<>();
    private final ComboBox<AuthorResponse> authors = new ComboBox<>();
    private final ComboBox<CategoryResponse> categories = new ComboBox<>();
    private final TextField title = new TextField();
    private final TextField price = new TextField();
    private final TextField cover = new TextField();
    private final Button addAuthor = new Button("+ Add author");
    private final Button addCategory = new Button("+ Add category");
    private final Button newBook = new Button("New book");
    private final Button create = new Button("Create book");
    private final Button update = new Button("Save changes");
    private final Button cancel = new Button("Cancel");
    private final Button previewCover = new Button("Preview");
    private final Button reload = new Button("Reload");
    private final Button signOut = new Button("Sign out");   // Sign-out is in the admin bar.
    private final Label formHeading = new Label("New book");
    private final CoverView coverPreview = new CoverView();
    private final Label status = new Label();
    private final VBox form;

    public AdminBooksView() {
        create.getStyleClass().add("primary");
        update.getStyleClass().add("primary");
        addAuthor.getStyleClass().add("link-button");
        addCategory.getStyleClass().add("link-button");
        previewCover.getStyleClass().add("link-button");

        // ---------- Book picker: edit an existing book, or start a new one ----------
        books.setPromptText("Select a book to edit");
        books.setPrefWidth(FIELD_WIDTH);
        books.setConverter(new StringConverter<>() {
            @Override public String toString(BookResponse book) {
                return book == null ? "" : book.id() + " — " + book.title();
            }
            @Override public BookResponse fromString(String text) {
                throw new UnsupportedOperationException("Book selection is not editable");
            }
        });
        Label pickLabel = new Label("Edit an existing book");
        pickLabel.getStyleClass().add("filter-label");
        HBox picker = new HBox(10, pickLabel, books, newBook, reload);
        picker.setAlignment(Pos.CENTER_LEFT);

        // ---------- Form ----------
        formHeading.getStyleClass().add("form-heading");
        authors.setPromptText("Select an author");
        categories.setPromptText("Select a category");
        authors.setPrefWidth(FIELD_WIDTH);
        categories.setPrefWidth(FIELD_WIDTH);
        title.setPrefWidth(FIELD_WIDTH);
        price.setPromptText("Example: 120.50");
        price.setMaxWidth(160);
        cover.setPromptText("https://… or covers/my-book.jpg");
        cover.setPrefWidth(FIELD_WIDTH);
        Label coverHint = new Label("A web image link (http or https), or a path to an image packaged with the app."
                + " Leave empty for a lettered cover.");
        coverHint.getStyleClass().add("muted");
        coverHint.setWrapText(true);
        coverHint.setMaxWidth(FIELD_WIDTH);

        GridPane fields = new GridPane();
        fields.setHgap(14);
        fields.setVgap(10);
        fields.addRow(0, label("Title"), title);
        fields.addRow(1, label("Author"), new HBox(8, authors, addAuthor));
        fields.addRow(2, label("Category"), new HBox(8, categories, addCategory));
        fields.addRow(3, label("Price (MAD)"), price);
        fields.addRow(4, label("Cover image"), new VBox(4, new HBox(8, cover, previewCover), coverHint));
        Region gap = new Region();
        gap.setMinHeight(4);
        fields.add(gap, 1, 5);
        HBox actions = new HBox(10, cancel, create, update);
        actions.setAlignment(Pos.CENTER_LEFT);
        fields.add(actions, 1, 6);
        for (Button button : new Button[]{create, update}) {
            button.managedProperty().bind(button.visibleProperty()); // Only the mode's action takes space.
        }

        // Cover preview beside the fields.
        coverPreview.getStyleClass().add("cover-preview");
        Label previewTitle = label("Cover preview");
        VBox previewBox = new VBox(6, previewTitle, coverPreview);

        HBox formBody = new HBox(32, fields, previewBox);
        form = new VBox(12, picker, new Separator(), formHeading, formBody);
        form.getStyleClass().add("card");
        form.setPadding(new Insets(20));

        status.setWrapText(true);
        status.getStyleClass().add("catalog-status");
        VBox page = new VBox(16, Headings.title("Manage books"), status, form);
        page.setPadding(new Insets(24, 28, 24, 28));
        ScrollPane scroll = new ScrollPane(page);    // Small screens: the form scrolls, never cut off.
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("page-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().add(scroll);
        setEditing(null);
    }

    private static Label label(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("form-label");
        return label;
    }

    /** Shows the "New book" mode (book is null) or the "Edit book" mode for {@code book}. */
    public void setEditing(BookResponse book) {
        boolean editing = book != null;
        formHeading.setText(editing ? "Edit book #" + book.id() + " — " + book.title() : "New book");
        create.setVisible(!editing);
        update.setVisible(editing);
        cancel.setText(editing ? "Cancel editing" : "Clear form");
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
    public Button getCancel() { return cancel; }
    public Button getPreviewCover() { return previewCover; }
    public CoverView getCoverPreview() { return coverPreview; }
    public Button getReload() { return reload; }
    public Button getSignOut() { return signOut; }
    public Label getStatus() { return status; }

    public void setFormDisabled(boolean disabled) { form.setDisable(disabled); }
}
