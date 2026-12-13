package com.bookstore.client.api;

import java.io.IOException;

import com.bookstore.client.model.StockResponse;

public interface StockClient {
    StockResponse getStock(long bookId, String token) throws IOException, InterruptedException;
    StockResponse updateStock(long bookId, int onHand, String token) throws IOException, InterruptedException;
}
