package com.bookstore.order.client;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

public class HttpCatalogClient implements CatalogClient {
    private record BookResponse(long id, String title, long priceInCentimes) { }

    private final JsonHttp json;

    public HttpCatalogClient(HttpClient http, String baseUrl, Duration timeout) {
        this.json = new JsonHttp(http, baseUrl, timeout);
    }

    @Override
    public Optional<CatalogBook> findBook(long bookId) {
        HttpResponse<String> response = json.get("/books/" + bookId);
        if (response.statusCode() == 404)
            return Optional.empty();
        json.requireOk(response);
        BookResponse book = json.read(response, BookResponse.class);
        if (book.title() == null)
            throw json.unexpected(response);
        return Optional.of(new CatalogBook(book.id(), book.title(), book.priceInCentimes()));
    }
}
