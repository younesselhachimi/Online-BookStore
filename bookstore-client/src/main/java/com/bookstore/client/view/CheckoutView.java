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

    private final VBox orderForm;
    private final VBox outcomePanel;

    public CheckoutView() {
        super(14);
        summary.getColumns().setAll(List.of(
                Columns.text("Title", CartLine::title),
                Columns.text("Quantity", line -> Integer.toString(line.quantity())),
                Columns.text("Line total", CartLine::formattedLineTotal)));
        summary.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        summary.setPlaceholder(new Label("Your cart is empty."));
        VBox.setVgrow(summary, Priority.ALWAYS);
        Label note = new Label("The bookstore confirms prices and stock when you place the order.");
        note.setWrapText(true);
        note.getStyleClass().add("muted");
        total.getStyleClass().add("checkout-total");
        placeOrder.setDefaultButton(true);
        placeOrder.getStyleClass().add("big-button");

        orderForm = new VBox(12, summary, total, note, placeOrder);
        VBox.setVgrow(orderForm, Priority.ALWAYS);

        // Result of the order: hidden until the order is placed.
        outcomeTitle.getStyleClass().add("outcome-title");
        outcomeTitle.setWrapText(true);
        outcomeMessage.getStyleClass().add("outcome-message");
        outcomeMessage.setWrapText(true);
        outcomePanel = new VBox(10, outcomeTitle, outcomeMessage, new HBox(8, history, backToCart));
        outcomePanel.getStyleClass().add("outcome-panel");
        outcomePanel.setVisible(false);
        outcomePanel.setManaged(false);

        getChildren().addAll(Headings.title("Checkout"), outcomePanel, orderForm);
        setPadding(new Insets(24));
    }

    /**
     * Shows the order result. kind is a style suffix (confirmed, failed, unresolved, in-progress…);
     * a confirmed order replaces the order form, which then has nothing left to submit.
     */
    public void showOutcome(String kind, boolean hideOrderForm) {
        outcomePanel.getStyleClass().removeIf(style -> style.startsWith("outcome-panel-"));
        outcomePanel.getStyleClass().add("outcome-panel-" + kind);
        outcomePanel.setVisible(true);
        outcomePanel.setManaged(true);
        orderForm.setVisible(!hideOrderForm);
        orderForm.setManaged(!hideOrderForm);
    }

    public TableView<CartLine> getSummary() { return summary; }
    public Label getTotal() { return total; }
    public Button getPlaceOrder() { return placeOrder; }
    public Label getOutcomeTitle() { return outcomeTitle; }
    public Label getOutcomeMessage() { return outcomeMessage; }
    public Button getBackToCart() { return backToCart; }
    public Button getHistory() { return history; }
}
