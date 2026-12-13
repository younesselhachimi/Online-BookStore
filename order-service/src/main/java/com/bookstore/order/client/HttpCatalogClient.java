package com.bookstore.order.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;

public class HttpCatalogClient implements CatalogClient {
    public HttpCatalogClient(HttpClient http, String baseUrl, Duration timeout) {
    }

    @Override
    public Optional<CatalogBook> findBook(long bookId) {
        throw new UnsupportedOperationException();
    }
}
