package com.bookstore.inventory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import com.bookstore.inventory.api.InventoryHandler;
import com.bookstore.inventory.repository.MySqlInventoryRepository;
import com.bookstore.inventory.service.InventoryService;
import com.google.gson.Gson;
import com.mysql.cj.jdbc.MysqlDataSource;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public class InventoryApplication {
    public static void main(String[] args) throws IOException {
        MysqlDataSource ds = new MysqlDataSource();
        ds.setURL(env("DB_URL", "jdbc:mysql://localhost:3306/inventory"));
        ds.setUser(env("DB_USER", "root"));
        ds.setPassword(env("DB_PASSWORD", "root"));

        int port = Integer.parseInt(env("PORT", "8082"));
        start(ds, port);
    }

    public static HttpServer start(DataSource ds, int port) throws IOException {
        MySqlInventoryRepository repo = new  MySqlInventoryRepository(ds);
        InventoryService service = new InventoryService(repo, repo);
        InventoryHandler handler = new InventoryHandler(service, new Gson());

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/admin/stock", handler);
        server.createContext("/internal/reservations", handler);
        server.createContext("/health", ex -> health(ex, ds));
        server.start();

        return server;
    }

    private static void health(HttpExchange ex, DataSource ds) throws IOException {
        int status;

        try (Connection conn = ds.getConnection()) {
            status = 200;
        } catch(SQLException e) {
            status = 503;
        }

        ex.sendResponseHeaders(status, -1);
        ex.close();
    }
    private static String env(String key, String fallback) {
        return System.getenv(key) == null ? fallback : System.getenv(key);
    }
}
