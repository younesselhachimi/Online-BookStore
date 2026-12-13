package com.bookstore.client.view;

import java.util.ArrayList;
import java.util.List;

import com.bookstore.client.model.OrderViewModel;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

public final class OrdersView extends VBox {
    private final TableView<OrderViewModel> table = new TableView<>();
    private final Button reload = new Button("Reload");
    private final Button back = new Button("Back");
    private final Label status = new Label();

    public OrdersView(String heading, boolean showCustomer) {
        super(12);
        List<TableColumn<OrderViewModel, String>> columns = new ArrayList<>();
        columns.add(Columns.text("Order #", order -> Long.toString(order.id())));
        if (showCustomer)
            columns.add(Columns.text("Customer", order -> Long.toString(order.customerId())));
        columns.add(Columns.text("Status", OrderViewModel::statusLabel));
        columns.add(Columns.text("Books", OrderViewModel::books));
        columns.add(Columns.text("Total", OrderViewModel::formattedTotal));
        columns.add(Columns.text("Details", OrderViewModel::details));
        table.getColumns().setAll(columns);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("No orders loaded."));
        VBox.setVgrow(table, Priority.ALWAYS);
        status.setWrapText(true);
        getChildren().addAll(Headings.title(heading), table, new HBox(8, back, reload), status);
        setPadding(new Insets(24));
    }

    public TableView<OrderViewModel> getTable() { return table; }
    public Button getReload() { return reload; }
    public Button getBack() { return back; }
    public Label getStatus() { return status; }
}
