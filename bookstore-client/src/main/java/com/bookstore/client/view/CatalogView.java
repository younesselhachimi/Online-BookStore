package com.bookstore.client.view;

import com.bookstore.client.model.*;
import javafx.animation.FadeTransition;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ListChangeListener;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.*;
import javafx.util.Duration;

/**
 * Owns controls and layout; the controller supplies actions.
 *
 * Layout: a hero banner with the search, category and author filters, a section
 * header with the book count, then the books as a card grid (or a table with a cover preview).
 */
public final class CatalogView extends VBox {
    private final TextField search = new TextField();
    private final ComboBox<AuthorResponse> authors = new ComboBox<>();
    private final ComboBox<CategoryResponse> categories = new ComboBox<>();
    private final Button clearFilters = new Button("Clear filters");
    private final CoverView cover = new CoverView();
    private final Button searchButton = new Button("Search");
    private final Button reload = new Button("Reload");
    private final Button details = new Button("View details");             // List mode; cards have a link.
    private final Button listAdd = new Button("Add to cart");              // List mode; cards have a button.
    private final Button signOut = new Button("Sign out");                 // Sign-out is in the top bar.
    private final Label status = new Label();
    private final TableView<BookResponse> table = new TableView<>();
    private final FlowPane grid = new FlowPane(18, 18);
    private final Label gridPlaceholder = new Label("No books loaded.");
    private final ToggleButton gridMode = new ToggleButton("Grid");
    private final ToggleButton listMode = new ToggleButton("List");
    private final Label sectionTitle = new Label("All books");
    private Consumer<BookResponse> onAddToCart;

    /** Mouse-wheel distance multiplier: JavaFX's default page scrolling is very slow. */
    private static final double WHEEL_SPEED = 3;

    public CatalogView() {
        getStyleClass().add("catalog-page");

        // ---------- Table (List mode) ----------
        TableColumn<BookResponse, String> price = column("Price (MAD)", BookResponse::formattedPrice);
        price.setComparator((first, second) -> new BigDecimal(first).compareTo(new BigDecimal(second)));
        table.getColumns().setAll(List.of(column("Title", BookResponse::title),
                column("Author", BookResponse::authorName), column("Category", BookResponse::categoryName), price));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("No books loaded."));
        table.setPrefHeight(520); // The page scrolls; the table keeps a fixed height and scrolls inside.
        table.getItems().addListener((ListChangeListener<BookResponse>) change ->
                CoverView.preload(table.getItems().stream().map(BookResponse::coverReference).toList()));

        // ---------- Hero banner with the search ----------
        Label heroEyebrow = new Label("FROM OUR SHELVES");
        heroEyebrow.getStyleClass().add("hero-eyebrow");
        Label heroTitle = new Label("Stories worth staying up for.");
        heroTitle.getStyleClass().add("hero-title");
        Label heroSubtitle = new Label("Look a book up by its title, or narrow the shelves by category and author.");
        heroSubtitle.getStyleClass().add("hero-subtitle");
        search.setPromptText("Which book are you looking for?");
        search.getStyleClass().add("hero-search");
        searchButton.getStyleClass().add("hero-button");
        searchButton.setDefaultButton(false);
        HBox searchRow = new HBox(10, search, searchButton);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(search, Priority.ALWAYS);
        searchRow.setMaxWidth(760);
        VBox hero = new VBox(6, heroEyebrow, heroTitle, heroSubtitle, searchRow);
        VBox.setMargin(searchRow, new Insets(6, 0, 0, 0));
        hero.getStyleClass().add("hero");

        // ---------- Filters: category, author, or both ----------
        categories.setPromptText("All categories");
        categories.setConverter(NameOnly.of(CategoryResponse::name));
        categories.setPrefWidth(220);
        authors.setPromptText("All authors");
        authors.setConverter(NameOnly.of(AuthorResponse::name));
        authors.setPrefWidth(240);
        categories.valueProperty().addListener((observable, before, after) ->
                sectionTitle.setText(after == null ? "All books" : after.name()));
        clearFilters.getStyleClass().add("link-button");
        Label filterLabel = new Label("Filter by");
        filterLabel.getStyleClass().add("filter-label");
        HBox filters = new HBox(10, filterLabel, categories, authors, clearFilters);
        filters.setAlignment(Pos.CENTER_LEFT);

        // ---------- Section header: name, count, view switch ----------
        sectionTitle.getStyleClass().add("section-title");
        status.getStyleClass().add("catalog-status"); // Book count, loading message or error.
        status.setWrapText(true);
        VBox titleBlock = new VBox(2, sectionTitle, status);
        ToggleGroup mode = new ToggleGroup();
        gridMode.setToggleGroup(mode);
        listMode.setToggleGroup(mode);
        gridMode.getStyleClass().add("view-toggle");
        listMode.getStyleClass().add("view-toggle");
        gridMode.setSelected(true);
        mode.selectedToggleProperty().addListener((observable, before, after) -> {
            if (after == null) before.setSelected(true); // Keep one mode selected.
        });
        HBox viewSwitch = new HBox(gridMode, listMode);
        viewSwitch.getStyleClass().add("view-switch");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        // Reloading is done with "Browse books" in the top bar, so no Reload button here.
        HBox sectionHeader = new HBox(10, titleBlock, spacer, viewSwitch);
        sectionHeader.setAlignment(Pos.CENTER_LEFT);

        // ---------- Card grid (Grid mode), driven by the table's items and selection ----------
        grid.setAlignment(Pos.TOP_CENTER);
        grid.setPadding(new Insets(4, 4, 16, 4));
        gridPlaceholder.getStyleClass().add("empty-state");
        StackPane gridArea = new StackPane(grid, gridPlaceholder);
        gridArea.setMinHeight(220);
        table.getItems().addListener((ListChangeListener<BookResponse>) change -> rebuildCards());
        table.placeholderProperty().addListener((observable, before, after) ->
                gridPlaceholder.setText(after instanceof Label label ? label.getText() : ""));
        table.getSelectionModel().selectedItemProperty().addListener((observable, before, selected) ->
                grid.getChildren().forEach(node -> ((BookCard) node).setSelected(((BookCard) node).book() == selected)));

        // List mode: the same actions as the cards, under the table, for the selected book.
        details.getStyleClass().add("primary");
        listAdd.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        listAdd.setVisible(false);                     // Shown once an add-to-cart action exists.
        listAdd.managedProperty().bind(listAdd.visibleProperty());
        listAdd.setOnAction(event -> {
            BookResponse selected = table.getSelectionModel().getSelectedItem();
            if (selected != null && onAddToCart != null) onAddToCart.accept(selected);
        });
        Label listHint = new Label("Select a book, then:");
        listHint.getStyleClass().add("muted");
        HBox listActions = new HBox(10, listHint, details, listAdd);
        listActions.setAlignment(Pos.CENTER_LEFT);
        VBox listArea = new VBox(10, table, listActions);

        gridArea.visibleProperty().bind(gridMode.selectedProperty());
        gridArea.managedProperty().bind(gridMode.selectedProperty());
        listArea.visibleProperty().bind(listMode.selectedProperty());
        listArea.managedProperty().bind(listMode.selectedProperty());
        cover.visibleProperty().bind(listMode.selectedProperty()); // Cards already show covers.
        cover.managedProperty().bind(listMode.selectedProperty());
        HBox content = new HBox(16, gridArea, listArea, cover);
        HBox.setHgrow(gridArea, Priority.ALWAYS);
        HBox.setHgrow(listArea, Priority.ALWAYS);

        VBox body = new VBox(14, filters, sectionHeader, content);
        body.setPadding(new Insets(18, 28, 24, 28));

        // One scroll for the whole page, like a shop website: the banner scrolls away with the books.
        VBox page = new VBox(hero, body);
        ScrollPane pageScroll = new ScrollPane(page);
        pageScroll.setFitToWidth(true);
        pageScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pageScroll.getStyleClass().add("page-scroll");
        pageScroll.addEventFilter(ScrollEvent.SCROLL, event -> fasterWheel(pageScroll, page, event));
        VBox.setVgrow(pageScroll, Priority.ALWAYS);
        getChildren().add(pageScroll);
    }

    /** Scrolls the page further per wheel notch; the table (List mode) keeps its own scrolling. */
    private void fasterWheel(ScrollPane pageScroll, Region page, ScrollEvent event) {
        if (event.getDeltaY() == 0) return;
        if (listMode.isSelected() && table.localToScene(table.getBoundsInLocal())
                .contains(event.getSceneX(), event.getSceneY())) return;
        double range = page.getHeight() - pageScroll.getViewportBounds().getHeight();
        if (range <= 0) return;
        double value = pageScroll.getVvalue() - event.getDeltaY() * WHEEL_SPEED / range;
        pageScroll.setVvalue(Math.max(0, Math.min(1, value)));
        event.consume();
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

    /** Shows an "Add to cart" button on each card. The book is selected before the action runs. */
    public void setOnAddToCart(Consumer<BookResponse> action) {
        onAddToCart = action;
        listAdd.setVisible(action != null);
        rebuildCards();
    }

    /**
     * While a search runs, the current books stay on screen, dimmed, instead of disappearing:
     * the page does not flicker and keeps its place.
     */
    public void setLoading(boolean loading) {
        grid.setOpacity(loading ? 0.45 : 1);
        grid.setDisable(loading);
    }

    // ---------- Cards ----------

    private void rebuildCards() {
        BookResponse selected = table.getSelectionModel().getSelectedItem();
        List<BookCard> cards = table.getItems().stream().map(book -> new BookCard(book,
                onAddToCart == null ? null : () -> {
                    table.getSelectionModel().select(book);
                    onAddToCart.accept(book);
                },
                () -> {
                    table.getSelectionModel().select(book);
                    if (!details.isDisabled()) details.fire();
                })).toList();
        for (int i = 0; i < cards.size(); i++) {
            BookCard card = cards.get(i);
            card.setSelected(card.book() == selected);
            card.setOnMouseClicked(event -> {
                table.getSelectionModel().select(card.book()); // Same selection as the table.
                if (event.getClickCount() == 2 && !details.isDisabled()) details.fire();
            });
            card.setOpacity(0); // Staggered fade-in.
            FadeTransition fade = new FadeTransition(Duration.millis(220), card);
            fade.setToValue(1);
            fade.setDelay(Duration.millis(Math.min(i, 12) * 30L));
            fade.play();
        }
        grid.getChildren().setAll(cards);
        gridPlaceholder.setVisible(cards.isEmpty());
    }

    private TableColumn<BookResponse, String> column(String heading, Function<BookResponse, String> value) {
        TableColumn<BookResponse, String> column = new TableColumn<>(heading);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        return column;
    }
}
