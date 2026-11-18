package com.bookstore.inventory.service;

import java.util.DuplicateFormatFlagsException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.bookstore.inventory.exception.DuplicateReservationException;
import com.bookstore.inventory.exception.StockNotFoundException;
import com.bookstore.inventory.model.Reservation;
import com.bookstore.inventory.model.StockItem;
import com.bookstore.inventory.model.StockRequest;
import com.bookstore.inventory.repository.ReservationRepository;
import com.bookstore.inventory.repository.StockRepository;

public class InventoryService {
    private final StockRepository stock;
    private final ReservationRepository reservations;

    public InventoryService(StockRepository stock, ReservationRepository reservations) {
        this.stock = stock;
        this.reservations = reservations;
    }

    public StockItem getStock(long bookId) {
        StockItem book = stock.findStock(bookId);
        if (book == null)
            throw new StockNotFoundException("Stock not found for book " + bookId);

        return book;
    }
    public StockItem updateStock(long bookId, int onHand) {
        if (onHand < 0)
            throw new IllegalArgumentException("onHand cannot be negative.");

        return stock.updateStock(bookId, onHand);
    }
    
    
    public Reservation reserve(long orderId, List<StockRequest> lines) {
        if (orderId <= 0)
            throw new IllegalArgumentException("OrderId cannot be negative.");
        if (lines == null || lines.isEmpty())
            throw new IllegalArgumentException("Stock requests cannot be undefined or empty.");

        Set<Long> seen = new HashSet<>();
        for (StockRequest line : lines) {
            if (!seen.add(line.getBookId()))
                throw new DuplicateReservationException("Duplicate ids detected.");
        }     

        return reservations.reserve(orderId, lines);
    }

    public Reservation confirmReservation(long orderId) {
        return reservations.confirm(orderId);
    }

    public Reservation releaseReservation(long orderId) {
        return reservations.release(orderId);
    }
}
