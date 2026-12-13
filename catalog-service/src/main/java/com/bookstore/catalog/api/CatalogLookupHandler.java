package com.bookstore.catalog.api;

import com.bookstore.catalog.service.AuthorService;
import com.bookstore.catalog.service.CategoryService;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.List;

public class CatalogLookupHandler implements HttpHandler {

    private final AuthorService authors;
    private final CategoryService categories;
    private final Gson gson;

    public CatalogLookupHandler(AuthorService authors, CategoryService categories, Gson gson) {
        this.authors = authors;
        this.categories = categories;
        this.gson = gson;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        CatalogErrors.beginRequest(exchange);
        try {
            String path = exchange.getRequestURI().getPath();
            if (!path.equals("/authors") && !path.equals("/categories")) {
                CatalogErrors.send(exchange, gson, 404, "Route not found");
                return;
            }
            if (!exchange.getRequestMethod().equals("GET")) {
                exchange.getResponseHeaders().set("Allow", "GET");
                CatalogErrors.send(exchange, gson, 405, "Method not allowed");
                return;
            }
            if (path.equals("/authors")) {
                List<AuthorResponse> response = authors.listAuthors()
                        .stream().map(AuthorResponse::from).toList();
                CatalogResponses.sendJson(exchange, gson, 200, response);
            } else {
                List<CategoryResponse> response = categories.listCategories()
                        .stream().map(CategoryResponse::from).toList();
                CatalogResponses.sendJson(exchange, gson, 200, response);
            }
        } catch (RuntimeException exception) {
            CatalogErrors.failure(exchange, gson, exception, "Could not read catalog selections");
        } finally {
            exchange.close();
        }
    }

}
