package com.bookstore.client.api;

import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.AuthorResponse;
import com.bookstore.client.model.CategoryResponse;
import com.bookstore.client.model.BookInput;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class CatalogApi {
    private final GatewayClient gateway;

    public CatalogApi(GatewayClient gateway) { this.gateway = gateway; }

    public List<BookResponse> listBooks(String title) throws IOException, InterruptedException {
        String path = "/books";
        if (title != null && !title.isBlank()) {
            path += "?title=" + URLEncoder.encode(title.strip(), StandardCharsets.UTF_8);
        }
        return readList(path, BookResponse[].class);
    }

    public BookResponse getBook(long id) throws IOException, InterruptedException {
        if (id <= 0) throw new IllegalArgumentException("Book ID must be positive");
        BookResponse book = gateway.send("GET", "/books/" + id, null, null, BookResponse.class);
        if (book == null) throw new IOException("Catalog returned an empty book response");
        return book;
    }

    public List<AuthorResponse> listAuthors() throws IOException, InterruptedException {
        return readList("/authors", AuthorResponse[].class);
    }

    public List<CategoryResponse> listCategories() throws IOException, InterruptedException {
        return readList("/categories", CategoryResponse[].class);
    }

    public BookResponse addBook(BookInput input, String token) throws IOException, InterruptedException {
        return saveBook("POST", "/admin/books", input, token);
    }

    public BookResponse editBook(long id, BookInput input, String token) throws IOException, InterruptedException {
        if (id <= 0) throw new IllegalArgumentException("Book ID must be positive");
        BookResponse saved = saveBook("PUT", "/admin/books/" + id, input, token);
        if (saved.id() != id) throw new IOException("Catalog returned an unexpected book ID");
        return saved;
    }

    private BookResponse saveBook(String method, String path, BookInput input, String token)
            throws IOException, InterruptedException {
        if (input == null) throw new IllegalArgumentException("Book information is required");
        if (token == null || token.isBlank()) throw new IllegalArgumentException("Sign in before saving a book");
        BookResponse saved = gateway.send(method, path, input, token, BookResponse.class);
        if (saved == null) throw new IOException("Catalog returned an empty save response");
        return saved;
    }

    private <T> List<T> readList(String path, Class<T[]> type) throws IOException, InterruptedException {
        T[] values = gateway.send("GET", path, null, null, type);
        if (values == null) throw new IOException("Catalog returned an empty response");
        for (T value : values) {
            if (value == null) throw new IOException("Catalog returned an invalid list");
        }
        return Arrays.asList(values);
    }
}
