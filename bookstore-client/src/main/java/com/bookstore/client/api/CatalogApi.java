package com.bookstore.client.api;

import com.bookstore.client.model.BookResponse;
import com.bookstore.client.model.AuthorResponse;
import com.bookstore.client.model.CategoryResponse;
import com.bookstore.client.model.BookInput;
import com.bookstore.client.model.AuthorInput;
import com.bookstore.client.model.AuthorCreationResponse;
import java.util.Map;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

public final class CatalogApi implements CatalogClient {
    private final GatewayClient gateway;

    public CatalogApi(GatewayClient gateway) { this.gateway = gateway; }

    public List<BookResponse> listBooks(String title) throws IOException, InterruptedException {
        return listBooks(title, null, null);
    }

    public List<BookResponse> listBooks(String title, Long authorId, Long categoryId)
            throws IOException, InterruptedException {
        if (authorId != null && authorId <= 0) throw new IllegalArgumentException("Author ID must be positive");
        if (categoryId != null && categoryId <= 0) throw new IllegalArgumentException("Category ID must be positive");
        List<String> parameters = new ArrayList<>();
        if (title != null && !title.isBlank()) {
            parameters.add("title=" + URLEncoder.encode(title.strip(), StandardCharsets.UTF_8));
        }
        if (authorId != null) parameters.add("authorId=" + authorId);
        if (categoryId != null) parameters.add("categoryId=" + categoryId);
        String path = "/books";
        if (!parameters.isEmpty()) path += "?" + String.join("&", parameters);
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

    public AuthorCreationResponse addAuthor(AuthorInput input, String token) throws IOException, InterruptedException {
        if (input == null) throw new IllegalArgumentException("Author information is required");
        requireToken(token);
        AuthorCreationResponse result = gateway.send("POST", "/admin/authors", input, token, AuthorCreationResponse.class);
        if (result == null) throw new IOException("Catalog returned an empty author result");
        return result;
    }

    public CategoryResponse addCategory(String name, String token) throws IOException, InterruptedException {
        if (name == null || name.isBlank() || name.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Enter a category name");
        }
        requireToken(token);
        CategoryResponse result = gateway.send("POST", "/admin/categories", Map.of("name", name.strip()), token, CategoryResponse.class);
        if (result == null) throw new IOException("Catalog returned an empty category result");
        return result;
    }

    private static void requireToken(String token) {
        if (token == null || token.isBlank()) throw new IllegalArgumentException("Sign in before saving");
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
