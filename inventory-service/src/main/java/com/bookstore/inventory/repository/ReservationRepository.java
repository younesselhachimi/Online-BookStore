package com.bookstore.inventory.repository;

import java.util.List;

import com.bookstore.inventory.model.Reservation;
import com.bookstore.inventory.model.StockRequest;

public interface ReservationRepository {
    Reservation reserve(long orderId, List<StockRequest> requests);
    Reservation confirm(long orderId);
    Reservation release(long orderId);
}
