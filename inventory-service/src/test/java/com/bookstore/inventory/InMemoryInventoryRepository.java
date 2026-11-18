package com.bookstore.inventory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.bookstore.inventory.exception.DuplicateReservationException;
import com.bookstore.inventory.exception.OutOfStockException;
import com.bookstore.inventory.exception.ReservationNotFoundException;
import com.bookstore.inventory.exception.StockNotFoundException;
import com.bookstore.inventory.model.Reservation;
import com.bookstore.inventory.model.StockItem;
import com.bookstore.inventory.model.StockRequest;
import com.bookstore.inventory.repository.ReservationRepository;
import com.bookstore.inventory.repository.StockRepository;

public class InMemoryInventoryRepository implements  ReservationRepository, StockRepository {
    private final Map<Long, StockItem> stock = new HashMap<>();
    private final Map<Long, Reservation> reservations = new HashMap<>();

    @Override
    public Reservation confirm(long orderId) {
        Reservation r = reservations.get(orderId);
        if (r == null)
            throw new ReservationNotFoundException("No such reservation for order " + orderId);

        r.confirm();

        for (StockRequest request : r.getItems()) {
            adjust(request.getBookId(), -request.getQuantity(), -request.getQuantity());
        }

        return r;
    }

    @Override
    public Reservation release(long orderId) {
       Reservation r = reservations.get(orderId);
        if (r == null)
            throw new ReservationNotFoundException("No such reservation for order " + orderId);

        r.release();

        for (StockRequest request : r.getItems()) {
            adjust(request.getBookId(), 0, -request.getQuantity());
        }
        
        return r;
    }

    @Override
    public Reservation reserve(long orderId, List<StockRequest> requests) {
        if (reservations.containsKey(orderId))
            throw new DuplicateReservationException("Same order cannot be reserved twice.");

        for (StockRequest line : requests) {
            StockItem item = stock.get(line.getBookId());
            if (item == null) 
                throw new StockNotFoundException("No stock found for book " + line.getBookId());
            if (item.available() < line.getQuantity()) 
                throw new OutOfStockException("Book " + item.getBookId() + " is out of stock.");
        }

        for (StockRequest line : requests) {
            adjust(line.getBookId(), 0, +line.getQuantity());
        }

        Reservation r = new Reservation(orderId, requests);
        reservations.put(orderId, r);
        return r;
    }

    @Override
    public StockItem updateStock(long bookId, int onHand) {
        StockItem old = stock.get(bookId);
        StockItem curr;

        if (old == null)
            curr = new StockItem(bookId, onHand, 0);
        else 
            curr = new StockItem(bookId, onHand, old.getHeld());

        stock.put(bookId, curr);
        return curr;
    }

    @Override
    public StockItem findStock(long bookId) {
        StockItem book = stock.get(bookId);
        return book;
    }

    private void adjust(long bookId, int onHandChange, int heldChange) {
        StockItem old = stock.get(bookId);
        StockItem updated = new StockItem(
                    bookId,
                    old.getOnHand() + onHandChange, 
                    old.getHeld() + heldChange
        );

        stock.put(bookId, updated);
    }
}
