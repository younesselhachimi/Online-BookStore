package com.bookstore.order.client;

import java.util.Optional;

public interface CatalogClient {

    Optional<CatalogBook> findBook(long bookId);
}
