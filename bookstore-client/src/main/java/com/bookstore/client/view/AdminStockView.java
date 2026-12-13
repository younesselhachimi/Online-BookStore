package com.bookstore.client.view;

import java.util.List;

import com.bookstore.client.model.BookResponse;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public final class AdminStockView extends VBox {
    private final TableView<BookResponse> books = new TableView<>();
    private final Label selected = new Label("Select a book to see its stock.");
    private final Label levels = new Label();
    private final Spinner<Integer> onHand = new Spinner<>(0, 100_000, 0);
    private final Button save = new Button("Save stock");
    private final Button reload = new Button("Reload books");
    private final Button back = new Button("Back");
    private final Label status = new Label();

    public AdminStockView() {
        super(12);
        books.getColumns().setAll(List.of(
                Columns.text("Title", BookResponse::title),
                Columns.text("Author", BookResponse::authorName),
                Columns.text("Category", BookResponse::categoryName)));
        books.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        books.setPlaceholder(new Label("No books loaded."));
        onHand.setEditable(true);
        save.getStyleClass().add("primary");
        selected.setStyle("-fx-font-weight: bold;");
        levels.setWrapText(true);
        status.setWrapText(true);
        VBox editor = new VBox(10, selected, levels, new HBox(8, new Label("Copies on hand"), onHand), save);
        editor.setPrefWidth(300);
        HBox content = new HBox(16, books, editor);
        HBox.setHgrow(books, Priority.ALWAYS);
        VBox.setVgrow(content, Priority.ALWAYS);
        getChildren().addAll(Headings.title("Stock"), content, new HBox(8, back, reload), status);
        setPadding(new Insets(24));
    }

    public TableView<BookResponse> getBooks() { return books; }
    public Label getSelected() { return selected; }
    public Label getLevels() { return levels; }
    public Spinner<Integer> getOnHand() { return onHand; }
    public Button getSave() { return save; }
    public Button getReload() { return reload; }
    public Button getBack() { return back; }
    public Label getStatus() { return status; }
}
