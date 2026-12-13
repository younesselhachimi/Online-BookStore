package com.bookstore.client.view;

import com.bookstore.client.model.*;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ListChangeListener;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Owns controls and layout; the controller supplies actions. */
public final class CatalogView extends VBox {
    private final TextField search = new TextField();
    private final ComboBox<AuthorResponse> authors = new ComboBox<>();
    private final ComboBox<CategoryResponse> categories = new ComboBox<>();
    private final Button clearFilters = new Button("Clear filters");
    private final CoverView cover = new CoverView();
    private final Button searchButton = new Button("Search");
    private final Button reload = new Button("Reload");
    private final Button details = new Button("View details");
    private final Button signOut = new Button("Sign out");
    private final Label status = new Label();
    private final TableView<BookResponse> table = new TableView<>();

    public CatalogView() {
        super(12);
        search.setPromptText("Search by book title");
        authors.setPromptText("All authors");
        categories.setPromptText("All categories");
        authors.setConverter(NameOnly.of(AuthorResponse::name));
        categories.setConverter(NameOnly.of(CategoryResponse::name));
        authors.setPrefWidth(300);
        categories.setPrefWidth(200);
        HBox.setHgrow(search, Priority.ALWAYS);
        TableColumn<BookResponse, String> price = column("Price (MAD)", BookResponse::formattedPrice);
        price.setComparator((first, second) -> new BigDecimal(first).compareTo(new BigDecimal(second)));
        table.getColumns().setAll(List.of(column("Title", BookResponse::title),
                column("Author", BookResponse::authorName), column("Category", BookResponse::categoryName), price));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("No books loaded."));
        table.getItems().addListener((ListChangeListener<BookResponse>) change ->
                CoverView.preload(table.getItems().stream().map(BookResponse::coverReference).toList()));
        status.setWrapText(true);
        HBox content = new HBox(16, table, cover);
        HBox.setHgrow(table, Priority.ALWAYS);
        VBox.setVgrow(content, Priority.ALWAYS);
        getChildren().addAll(Headings.title("Book catalog"), new HBox(8, search, searchButton, reload),
                new HBox(8, authors, categories, clearFilters), content, new HBox(8, details, signOut), status);
        setPadding(new Insets(24));
    }

    public TextField getSearch() { return search; }
    public ComboBox<AuthorResponse> getAuthors() { return authors; }
    public ComboBox<CategoryResponse> getCategories() { return categories; }
    public Button getClearFilters() { return clearFilters; }
    public CoverView getCover() { return cover; }
    public Button getSearchButton() { return searchButton; }
    public Button getReload() { return reload; }
    public Button getDetails() { return details; }
    public Button getSignOut() { return signOut; }
    public Label getStatus() { return status; }
    public TableView<BookResponse> getTable() { return table; }

    private TableColumn<BookResponse, String> column(String heading, Function<BookResponse, String> value) {
        TableColumn<BookResponse, String> column = new TableColumn<>(heading);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        return column;
    }

}
