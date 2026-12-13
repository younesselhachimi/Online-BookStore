package com.bookstore.order;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.util.Map;
import java.util.concurrent.Executors;

import javax.sql.DataSource;

import org.postgresql.ds.PGSimpleDataSource;

import com.bookstore.order.api.CartHandler;
import com.bookstore.order.api.HealthHandler;
import com.bookstore.order.api.NotFoundHandler;
import com.bookstore.order.api.OrderHandler;
import com.bookstore.order.api.PaymentHandler;
import com.bookstore.order.client.CatalogClient;
import com.bookstore.order.client.HttpCatalogClient;
import com.bookstore.order.client.HttpInventoryClient;
import com.bookstore.order.client.HttpPaymentClient;
import com.bookstore.order.client.InventoryClient;
import com.bookstore.order.client.PaymentClient;
import com.bookstore.order.payment.SimulatedPaymentService;
import com.bookstore.order.repository.CartRepository;
import com.bookstore.order.repository.OrderRepository;
import com.bookstore.order.repository.PostgreSqlCartRepository;
import com.bookstore.order.repository.PostgreSqlOrderRepository;
import com.bookstore.order.service.CartService;
import com.bookstore.order.service.CheckoutService;
import com.bookstore.order.service.OrderQueryService;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;

public class OrderApplication {
    private static final int THREADS = 16;

    public static void main(String[] args) throws IOException {
        Map<String, String> env = System.getenv();
        PGSimpleDataSource database = new PGSimpleDataSource();
        database.setURL(OrderConfig.required(env, "DB_URL"));
        database.setUser(OrderConfig.required(env, "DB_USER"));
        database.setPassword(OrderConfig.required(env, "DB_PASSWORD"));

        HttpServer server = start(database, OrderConfig.fromEnvironment(env));
        System.out.println("Order listening on port " + server.getAddress().getPort());
    }

    public static HttpServer start(DataSource database, OrderConfig config) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(config.port()), 0);
        String paymentUrl = config.paymentUrl() != null
                ? config.paymentUrl()
                : "http://localhost:" + server.getAddress().getPort();

        HttpClient http = HttpClient.newBuilder().connectTimeout(config.timeout()).build();
        Gson gson = new Gson();

        CartRepository carts = new PostgreSqlCartRepository(database);
        OrderRepository orders = new PostgreSqlOrderRepository(database);
        CatalogClient catalog = new HttpCatalogClient(http, config.catalogUrl(), config.timeout());
        InventoryClient inventory = new HttpInventoryClient(http, config.inventoryUrl(), config.timeout());
        PaymentClient payment = new HttpPaymentClient(http, paymentUrl, config.timeout());

        CheckoutService checkout = new CheckoutService(carts, orders, catalog, inventory, payment);
        OrderHandler orderHandler = new OrderHandler(checkout, new OrderQueryService(orders), gson);
        SimulatedPaymentService payments = new SimulatedPaymentService(config.refuseAboveInCentimes());

        server.createContext("/cart", new CartHandler(new CartService(carts, catalog), gson));
        server.createContext("/orders", orderHandler);
        server.createContext("/admin/orders", orderHandler);
        server.createContext("/internal/payments", new PaymentHandler(payments, gson));
        server.createContext("/health", new HealthHandler(database, gson));
        server.createContext("/", new NotFoundHandler(gson));
        server.setExecutor(Executors.newFixedThreadPool(THREADS));
        server.start();
        return server;
    }
}
