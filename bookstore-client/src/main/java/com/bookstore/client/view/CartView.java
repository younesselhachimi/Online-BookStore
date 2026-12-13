package com.bookstore.client.view;

import java.util.List;

import com.bookstore.client.model.CartLine;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public final class CartView extends VBox {
    private final TableView<CartLine> table = new TableView<>();
    private final Spinner<Integer> quantity = new Spinner<>(1, 99, 1);
    private final Button update = new Button("Update quantity");
    private final Button remove = new Button("Remove");
    private final Label total = new Label();
    private final Label warning = new Label("A book in your cart is no longer sold. Remove it before checking out.");
    private final Button back = new Button("Back to catalogue");
    private final Button reload = new Button("Reload");
    private final Button checkout = new Button("Checkout");
    private final Label status = new Label();

    public CartView() {
        super(12);
        table.getColumns().setAll(List.of(
                Columns.text("Title", CartLine::title),
                Columns.text("Unit price", CartLine::formattedUnitPrice),
                Columns.text("Quantity", line -> Integer.toString(line.quantity())),
                Columns.text("Line total", CartLine::formattedLineTotal)));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        VBox.setVgrow(table, Priority.ALWAYS);
        quantity.setEditable(true);
        table.setPlaceholder(new Label("Your cart is empty. Add books from the catalogue."));
        total.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        warning.setStyle("-fx-text-fill: #b00020;");
        warning.setWrapText(true);
        status.setWrapText(true);
        checkout.setDefaultButton(true);
        getChildren().addAll(Headings.title("Your cart"), table,
                new HBox(8, new Label("Copies of the selected book"), quantity, update, remove),
                total, warning, new HBox(8, back, reload, checkout), status);
        setPadding(new Insets(24));
    }

    public TableView<CartLine> getTable() { return table; }
    public Spinner<Integer> getQuantity() { return quantity; }
    public Button getUpdate() { return update; }
    public Button getRemove() { return remove; }
    public Label getTotal() { return total; }
    public Label getWarning() { return warning; }
    public Button getBack() { return back; }
    public Button getReload() { return reload; }
    public Button getCheckout() { return checkout; }
    public Label getStatus() { return status; }
}
