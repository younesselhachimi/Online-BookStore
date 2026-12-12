package com.bookstore.catalog;

import com.bookstore.catalog.api.CatalogHandler;
import com.bookstore.catalog.api.AdminBookHandler;
import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.repository.CatalogRepositoryFactory;
import com.bookstore.catalog.repository.postgres.PostgresCatalogRepositoryFactory;
import com.bookstore.catalog.service.BookService;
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
        BookService books = new BookService(factory.createBookRepository(),
                factory.createAuthorRepository(), factory.createCategoryRepository());
        Gson gson = new GsonBuilder().serializeNulls().setStrictness(Strictness.STRICT).create();
        CatalogHandler handler = new CatalogHandler(books, database, gson);

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/health", handler);
        server.createContext("/books", handler);
        server.createContext("/admin/books", new AdminBookHandler(books, gson));
        server.start();
        return server;
    }
}
