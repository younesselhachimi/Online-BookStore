package com.bookstore.client.api;

import com.bookstore.client.model.*;
import java.io.IOException;
import java.util.List;

/** Catalog operations supplied to controllers; tests can provide an in-memory implementation. */
public interface CatalogClient {
    List<BookResponse> listBooks(String title) throws IOException, InterruptedException;
    List<BookResponse> listBooks(String title, Long authorId, Long categoryId) throws IOException, InterruptedException;
    BookResponse getBook(long id) throws IOException, InterruptedException;
    List<AuthorResponse> listAuthors() throws IOException, InterruptedException;
    List<CategoryResponse> listCategories() throws IOException, InterruptedException;
    AuthorCreationResponse addAuthor(AuthorInput input, String token) throws IOException, InterruptedException;
    CategoryResponse addCategory(String name, String token) throws IOException, InterruptedException;
    BookResponse addBook(BookInput input, String token) throws IOException, InterruptedException;
    BookResponse editBook(long id, BookInput input, String token) throws IOException, InterruptedException;
}
