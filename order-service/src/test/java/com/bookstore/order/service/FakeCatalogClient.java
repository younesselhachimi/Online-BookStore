package com.bookstore.order.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.bookstore.order.client.CatalogBook;
import com.bookstore.order.client.CatalogClient;
import com.bookstore.order.exception.ServiceUnavailableException;

public class FakeCatalogClient implements CatalogClient {
    private final Map<Long, CatalogBook> books = new HashMap<>();
    public boolean down = false;

    public void addBook(long bookId, String title, long priceInCentimes) {
        books.put(bookId, new CatalogBook(bookId, title, priceInCentimes));
    }

    @Override
    public Optional<CatalogBook> findBook(long bookId) {
        if (down)
            throw new ServiceUnavailableException("Catalog is unavailable.");
        return Optional.ofNullable(books.get(bookId));
    }
}
