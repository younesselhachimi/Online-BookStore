package com.bookstore.client.view;

import java.util.Comparator;
import java.util.Locale;

import com.bookstore.client.model.AuthorResponse;
import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.CategoryResponse;

import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public final class AdminBooksView extends VBox {
    private static final double LIST_WIDTH = 430;

    private final ObservableList<BookResponse> allBooks = FXCollections.observableArrayList();
    private final FilteredList<BookResponse> visibleBooks = new FilteredList<>(allBooks, book -> true);
    private final ListView<BookResponse> bookList = new ListView<>();
    private final TextField search = new TextField();
    private final Label count = new Label();
    private final ComboBox<AuthorResponse> authors = new ComboBox<>();
    private final ComboBox<CategoryResponse> categories = new ComboBox<>();
    private final TextField title = new TextField();
    private final TextField price = new TextField();
    private final TextField cover = new TextField();
    private final Button addAuthor = new Button("+ Add author");
    private final Button addCategory = new Button("+ Add category");
    private final Button newBook = new Button("+ New book");
    private final Button create = new Button("Create book");
    private final Button update = new Button("Save changes");
    private final Button cancel = new Button("Clear");
    private final Button reload = new Button("Refresh");
    private final Button signOut = new Button("Sign out");
    private final Label formHeading = new Label("New book");
    private final Label formMode = new Label("NEW");
    private final CoverView coverPreview = new CoverView(150, 214);
    private final Label status = new Label();
    private final VBox listPanel;
    private final VBox editor;

    public AdminBooksView() {
        super(16);
        listPanel = buildList();
        editor = buildEditor();
        HBox.setHgrow(editor, Priority.ALWAYS);
        HBox content = new HBox(20, listPanel, editor);
        content.setAlignment(Pos.TOP_LEFT);
        VBox.setVgrow(content, Priority.ALWAYS);
        getChildren().addAll(Headings.title("Manage books"), content);
        setPadding(new Insets(24, 28, 24, 28));
        setEditing(null);
    }

    private VBox buildList() {
        newBook.getStyleClass().add("primary");
        reload.getStyleClass().add("link-button");
        search.setPromptText("Search by title or author");
        search.textProperty().addListener((observable, before, text) -> {
            String query = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
            visibleBooks.setPredicate(book -> query.isEmpty()
                    || book.title().toLowerCase(Locale.ROOT).contains(query)
                    || book.authorName().toLowerCase(Locale.ROOT).contains(query));
        });
        SortedList<BookResponse> sorted = new SortedList<>(visibleBooks,
                Comparator.comparing((BookResponse book) -> book.title().toLowerCase(Locale.ROOT)));
        bookList.setItems(sorted);
        bookList.setCellFactory(list -> new AdminBookRow());
        bookList.setPlaceholder(new Label("No books match."));
        bookList.getStyleClass().add("admin-book-list");
        VBox.setVgrow(bookList, Priority.ALWAYS);

        count.getStyleClass().add("muted");
        count.textProperty().bind(Bindings.createStringBinding(
                () -> visibleBooks.size() == allBooks.size()
                        ? allBooks.size() + " books"
                        : visibleBooks.size() + " of " + allBooks.size() + " books",
                visibleBooks, allBooks));

        Label heading = new Label("Books");
        heading.getStyleClass().add("form-heading");
        Region push = new Region();
        HBox.setHgrow(push, Priority.ALWAYS);
        HBox header = new HBox(10, heading, push, newBook);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(search, Priority.ALWAYS);
        Region footerPush = new Region();
        HBox.setHgrow(footerPush, Priority.ALWAYS);
        HBox footer = new HBox(8, count, footerPush, reload);
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox panel = new VBox(12, header, search, bookList, footer);
        panel.getStyleClass().addAll("card", "admin-panel");
        panel.setPadding(new Insets(18));
        panel.setPrefWidth(LIST_WIDTH);
        panel.setMinWidth(340);
        return panel;
    }

    private VBox buildEditor() {
        create.getStyleClass().add("primary");
        update.getStyleClass().add("primary");
        addAuthor.getStyleClass().add("link-button");
        addCategory.getStyleClass().add("link-button");
        create.managedProperty().bind(create.visibleProperty());
        update.managedProperty().bind(update.visibleProperty());

        formHeading.getStyleClass().add("form-heading");
        formHeading.setWrapText(true);
        formMode.getStyleClass().add("mode-badge");
        HBox headingRow = new HBox(10, formMode, formHeading);
        headingRow.setAlignment(Pos.CENTER_LEFT);

        authors.setPromptText("Select an author");
        categories.setPromptText("Select a category");
        authors.setMaxWidth(Double.MAX_VALUE);
        categories.setMaxWidth(Double.MAX_VALUE);
        addAuthor.setMinWidth(Region.USE_PREF_SIZE);
        addCategory.setMinWidth(Region.USE_PREF_SIZE);
        price.setPromptText("120.50");
        price.setPrefColumnCount(8);
        price.setMaxWidth(150);
        cover.setPromptText("https://… or covers/my-book.jpg");
        Label coverHint = new Label("A web image link, or an image packaged with the app. Leave empty for a lettered cover.");
        coverHint.getStyleClass().add("muted");
        coverHint.setWrapText(true);

        GridPane fields = new GridPane();
        fields.setHgap(14);
        fields.setVgap(12);
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints inputs = new ColumnConstraints();
        inputs.setHgrow(Priority.ALWAYS);
        inputs.setFillWidth(true);
        ColumnConstraints links = new ColumnConstraints();
        links.setMinWidth(Region.USE_PREF_SIZE);
        fields.getColumnConstraints().addAll(labels, inputs, links);
        HBox priceRow = new HBox(10, price, muted("MAD"));
        priceRow.setAlignment(Pos.CENTER_LEFT);
        fields.addRow(0, label("Title"), title);
        fields.addRow(1, label("Author"), authors, addAuthor);
        fields.addRow(2, label("Category"), categories, addCategory);
        fields.addRow(3, label("Price"), priceRow);
        fields.addRow(4, label("Cover link"), cover);
        fields.add(coverHint, 1, 5, 2, 1);
        GridPane.setMargin(coverHint, new Insets(-6, 0, 0, 0));
        for (Node node : fields.getChildren())
            GridPane.setValignment(node, VPos.CENTER);
        HBox.setHgrow(fields, Priority.ALWAYS);

        coverPreview.getStyleClass().add("cover-preview");
        VBox previewBox = new VBox(6, label("Cover preview"), coverPreview);
        previewBox.setAlignment(Pos.TOP_LEFT);
        HBox body = new HBox(28, fields, previewBox);
        body.setAlignment(Pos.TOP_LEFT);

        status.getStyleClass().add("muted");
        status.setWrapText(true);
        HBox.setHgrow(status, Priority.ALWAYS);
        status.setMaxWidth(Double.MAX_VALUE);
        HBox actions = new HBox(10, status, cancel, create, update);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getStyleClass().add("editor-actions");

        VBox box = new VBox(20, headingRow, body, actions);
        box.getStyleClass().addAll("card", "admin-panel");
        box.setPadding(new Insets(22));
        box.setMaxHeight(Region.USE_PREF_SIZE);
        return box;
    }

    private static Label label(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("form-label");
        return label;
    }

    private static Label muted(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("muted");
        return label;
    }

    public void setEditing(BookResponse book) {
        boolean editing = book != null;
        formMode.setText(editing ? "EDIT" : "NEW");
        formHeading.setText(editing ? book.title() : "New book");
        create.setVisible(!editing);
        update.setVisible(editing);
        cancel.setText(editing ? "Cancel" : "Clear");
    }

    public ObservableList<BookResponse> getAllBooks() { return allBooks; }
    public ListView<BookResponse> getBookList() { return bookList; }
    public TextField getSearch() { return search; }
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
    public CoverView getCoverPreview() { return coverPreview; }
    public Button getReload() { return reload; }
    public Button getSignOut() { return signOut; }
    public Label getStatus() { return status; }

    public void setFormDisabled(boolean disabled) {
        editor.setDisable(disabled);
        listPanel.setDisable(disabled);
    }
}
