package com.bookstore.client.controller;

import java.util.Optional;

import com.bookstore.client.api.CatalogClient;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.api.StockClient;
import com.bookstore.client.model.BookResponse;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.model.StockResponse;
import com.bookstore.client.view.AdminStockView;

import javafx.scene.Parent;
import javafx.scene.control.Label;

public final class AdminStockController {
    private final CatalogClient catalog;
    private final StockClient stock;
    private final LoginCalls calls;
    private final AdminStockView view = new AdminStockView();
    private final BackgroundRunner runner = new BackgroundRunner("bookstore-stock");

    public AdminStockController(CatalogClient catalog, StockClient stock, ClientSession session, SessionTokens tokens, Runnable back) {
        this.catalog = catalog;
        this.stock = stock;
        this.calls = new LoginCalls(session, tokens);

        view.getBooks().disableProperty().bind(runner.busyProperty());
        view.getReload().disableProperty().bind(runner.busyProperty());
        view.getSave().disableProperty().bind(runner.busyProperty()
                .or(view.getBooks().getSelectionModel().selectedItemProperty().isNull()));
        view.getBooks().getSelectionModel().selectedItemProperty().addListener((observable, before, book) -> {
            if (book != null)
                loadStock(book);
        });
        view.getSave().setOnAction(event -> saveStock());
        view.getReload().setOnAction(event -> loadBooks());
        view.getBack().setOnAction(event -> {
            runner.close();
            back.run();
        });
    }

    public Parent getView() {
        return view;
    }

    public void loadBooks() {
        boolean started = runner.run(() -> catalog.listBooks(null), books -> {
            view.getBooks().getItems().setAll(books);
            view.getBooks().setPlaceholder(new Label("The catalogue has no books yet."));
            view.getStatus().setText(books.size() + " book(s).");
        }, error -> view.getStatus().setText(ErrorMessages.describe(error)));
        if (started)
            view.getStatus().setText("Loading books…");
    }

    private void loadStock(BookResponse book) {
        view.getSelected().setText(book.title());
        view.getLevels().setText("Loading stock…");
        runner.run(() -> findStock(book.id()), found -> {
            if (found.isPresent())
                show(found.get());
            else {
                view.getLevels().setText("No stock record yet. Save a quantity to create one.");
                view.getOnHand().getValueFactory().setValue(0);
            }
            view.getStatus().setText("");
        }, error -> {
            view.getLevels().setText("");
            view.getStatus().setText(ErrorMessages.describe(error));
        });
    }

    private void saveStock() {
        BookResponse book = view.getBooks().getSelectionModel().getSelectedItem();
        if (book == null)
            return;
        int onHand;
        try {
            view.getOnHand().commitValue();
            onHand = view.getOnHand().getValue();
        } catch (RuntimeException e) {
            view.getStatus().setText("Enter a whole number of copies, 0 or more.");
            return;
        }
        boolean started = runner.run(() -> calls.call(token -> stock.updateStock(book.id(), onHand, token)), saved -> {
            show(saved);
            view.getStatus().setText("Stock of " + book.title() + " saved.");
        }, error -> view.getStatus().setText(rejection(error)));
        if (started)
            view.getStatus().setText("Saving…");
    }

    private Optional<StockResponse> findStock(long bookId) throws Exception {
        try {
            return Optional.of(calls.call(token -> stock.getStock(bookId, token)));
        } catch (GatewayException e) {
            if (e.getStatusCode() == 404)
                return Optional.empty();
            throw e;
        }
    }

    private void show(StockResponse levels) {
        int held = levels.onHand() - levels.available();
        view.getLevels().setText("On hand: " + levels.onHand() + "   Available: " + levels.available()
                + "   Held by open orders: " + held);
        view.getOnHand().getValueFactory().setValue(levels.onHand());
    }

    private static String rejection(Throwable error) {
        if (error instanceof GatewayException gateway && gateway.getStatusCode() == 400)
            return "Rejected: copies on hand cannot be lower than the copies held by open orders.";
        return ErrorMessages.describe(error);
    }
}
