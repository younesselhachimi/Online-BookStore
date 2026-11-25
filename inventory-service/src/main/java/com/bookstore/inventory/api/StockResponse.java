package com.bookstore.inventory.api;

public record StockResponse(long bookId, int onHand, int available) { }
