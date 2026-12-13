package com.bookstore.catalog;

import com.bookstore.catalog.api.CatalogHandler;
import com.bookstore.catalog.api.CatalogErrors;
import com.bookstore.catalog.api.AdminBookHandler;
import com.bookstore.catalog.api.AdminLookupHandler;
import com.bookstore.catalog.api.CatalogLookupHandler;
import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.repository.CatalogRepositoryFactory;
import com.bookstore.catalog.repository.AuthorRepository;
import com.bookstore.catalog.repository.CategoryRepository;
import com.bookstore.catalog.repository.postgres.PostgresCatalogRepositoryFactory;
import com.bookstore.catalog.service.BookService;
import com.bookstore.catalog.service.AuthorService;
import com.bookstore.catalog.service.CategoryService;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;

public class CatalogApplication {

    public static void main(String[] args) throws IOException {
        DatabaseConnection database = new DatabaseConnection(
                System.getenv("DB_URL"), System.getenv("DB_USER"), System.getenv("DB_PASSWORD"));
        int port = Integer.parseInt(System.getenv().getOrDefault("CATALOG_PORT", "8081"));

        HttpServer server = start(database, port);
        System.out.println("Catalog listening on port " + server.getAddress().getPort());
    }

    public static HttpServer start(DatabaseConnection database, int port) throws IOException {
        CatalogRepositoryFactory factory = new PostgresCatalogRepositoryFactory(database);
        AuthorRepository authorRepository = factory.createAuthorRepository();
        CategoryRepository categoryRepository = factory.createCategoryRepository();
        BookService books = new BookService(factory.createBookRepository(),
                authorRepository, categoryRepository);
        Gson gson = new GsonBuilder().serializeNulls().setStrictness(Strictness.STRICT).create();
        CatalogHandler handler = new CatalogHandler(books, database, gson);
        AuthorService authors = new AuthorService(authorRepository);
        CategoryService categories = new CategoryService(categoryRepository);
        CatalogLookupHandler lookupHandler = new CatalogLookupHandler(authors, categories, gson);
        AdminLookupHandler adminLookups = new AdminLookupHandler(authors, categories, gson);

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/health", handler);
        server.createContext("/books", handler);
        server.createContext("/admin/books", new AdminBookHandler(books, gson));
        server.createContext("/admin/authors", adminLookups);
        server.createContext("/admin/categories", adminLookups);
        server.createContext("/authors", lookupHandler);
        server.createContext("/categories", lookupHandler);
        server.createContext("/", exchange -> {
            CatalogErrors.beginRequest(exchange);
            try {
                CatalogErrors.send(exchange, gson, 404, "Route not found");
            } finally {
                exchange.close();
            }
        });
        server.start();
        return server;
    }
}
