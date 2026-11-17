package com.bookstore.inventory.repository;

import com.bookstore.inventory.model.StockItem;

public interface StockRepository {
    StockItem findStock(long bookId);
    StockItem updateStock(long bookId, int onHand);
}
