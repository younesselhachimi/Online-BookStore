package com.bookstore.client.model;

import java.util.List;
import java.util.Map;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyLongProperty;
import javafx.beans.property.ReadOnlyLongWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;

public final class CartViewModel {
    private final ObservableList<CartLine> lines = FXCollections.observableArrayList();
    private final ObservableList<CartLine> readOnlyLines = FXCollections.unmodifiableObservableList(lines);
    private final ReadOnlyLongWrapper totalInCentimes = new ReadOnlyLongWrapper();
    private final ReadOnlyStringWrapper formattedTotal = new ReadOnlyStringWrapper(MadAmount.format(0));
    private final ReadOnlyIntegerWrapper itemCount = new ReadOnlyIntegerWrapper();
    private final ReadOnlyBooleanWrapper empty = new ReadOnlyBooleanWrapper(true);
    private final ReadOnlyBooleanWrapper hasUnavailableBooks = new ReadOnlyBooleanWrapper();

    public CartViewModel() {
        lines.addListener((ListChangeListener<CartLine>) change -> recalculate());
    }

    public void show(CartResponse cart, Map<Long, BookResponse> books) {
        List<CartLine> updated = cart.items().stream()
                .map(item -> CartLine.of(item, books.get(item.bookId())))
                .toList();
        lines.setAll(updated);
    }

    public void clear() {
        lines.clear();
    }

    public ObservableList<CartLine> getLines() {
        return readOnlyLines;
    }

    public ReadOnlyLongProperty totalInCentimesProperty() {
        return totalInCentimes.getReadOnlyProperty();
    }

    public ReadOnlyStringProperty formattedTotalProperty() {
        return formattedTotal.getReadOnlyProperty();
    }

    public ReadOnlyIntegerProperty itemCountProperty() {
        return itemCount.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty emptyProperty() {
        return empty.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty hasUnavailableBooksProperty() {
        return hasUnavailableBooks.getReadOnlyProperty();
    }

    private void recalculate() {
        long total = 0;
        int count = 0;
        boolean unavailable = false;
        for (CartLine line : lines) {
            count += line.quantity();
            if (line.available())
                total += line.lineTotalInCentimes();
            else
                unavailable = true;
        }
        totalInCentimes.set(total);
        formattedTotal.set(MadAmount.format(total));
        itemCount.set(count);
        empty.set(lines.isEmpty());
        hasUnavailableBooks.set(unavailable);
    }
}
