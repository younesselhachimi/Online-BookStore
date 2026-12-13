package com.bookstore.order.api;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import com.google.gson.Gson;

public class HealthHandler extends JsonHandler {
    private record HealthResponse(String status) { }

    private static final int CHECK_SECONDS = 2;

    private final DataSource database;

    public HealthHandler(DataSource database, Gson gson) {
        super(gson);
        this.database = database;
    }

    @Override
    protected void route(JsonExchange exchange) throws IOException {
        if (!exchange.path().equals("/health"))
            throw new RouteNotFoundException();
        requireMethod(exchange, "GET");
        if (databaseIsUp())
            exchange.send(200, new HealthResponse("UP"));
        else
            exchange.send(503, new HealthResponse("DOWN"));
    }

    private boolean databaseIsUp() {
        try (Connection connection = database.getConnection()) {
            return connection.isValid(CHECK_SECONDS);
        } catch (SQLException e) {
            return false;
        }
    }
}
