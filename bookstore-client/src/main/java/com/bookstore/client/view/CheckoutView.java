package com.bookstore.client.view;

import java.util.List;

import com.bookstore.client.model.CartLine;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public final class CheckoutView extends VBox {
    private final TableView<CartLine> summary = new TableView<>();
    private final Label total = new Label();
    private final Button placeOrder = new Button("Place order");
    private final Label outcomeTitle = new Label();
    private final Label outcomeMessage = new Label();
    private final Button backToCart = new Button("Back to cart");
    private final Button history = new Button("My orders");

    public CheckoutView() {
        super(12);
        summary.getColumns().setAll(List.of(
                Columns.text("Title", CartLine::title),
                Columns.text("Quantity", line -> Integer.toString(line.quantity())),
                Columns.text("Line total", CartLine::formattedLineTotal)));
        summary.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        summary.setPlaceholder(new Label("Your cart is empty."));
        VBox.setVgrow(summary, Priority.ALWAYS);
        Label note = new Label("The bookstore confirms prices and stock when you place the order.");
        note.setWrapText(true);
        total.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        outcomeTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");
        outcomeMessage.setWrapText(true);
        placeOrder.setDefaultButton(true);
        getChildren().addAll(Headings.title("Checkout"), summary, total, note, placeOrder,
                outcomeTitle, outcomeMessage, new HBox(8, backToCart, history));
        setPadding(new Insets(24));
    }

    public TableView<CartLine> getSummary() { return summary; }
    public Label getTotal() { return total; }
    public Button getPlaceOrder() { return placeOrder; }
    public Label getOutcomeTitle() { return outcomeTitle; }
    public Label getOutcomeMessage() { return outcomeMessage; }
    public Button getBackToCart() { return backToCart; }
    public Button getHistory() { return history; }
}
