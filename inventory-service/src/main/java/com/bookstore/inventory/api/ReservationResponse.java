package com.bookstore.inventory.api;

import com.bookstore.inventory.model.Reservation;

public record ReservationResponse(long orderId, Reservation.Status status) { }
