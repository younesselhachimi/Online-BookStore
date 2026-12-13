package com.bookstore.client.api;

import static com.bookstore.client.api.ApiArguments.requireBody;
import static com.bookstore.client.api.ApiArguments.requirePositive;
import static com.bookstore.client.api.ApiArguments.requireToken;

import java.io.IOException;

import com.bookstore.client.model.StockResponse;

public final class InventoryApi implements StockClient {
    private record StockUpdate(int onHand) { }

    private final GatewayClient gateway;

    public InventoryApi(GatewayClient gateway) {
        this.gateway = gateway;
    }

    @Override
    public StockResponse getStock(long bookId, String token) throws IOException, InterruptedException {
        requirePositive(bookId, "Book ID");
        requireToken(token);
        return requireBody(gateway.send("GET", "/admin/stock/" + bookId, null, token, StockResponse.class));
    }

    @Override
    public StockResponse updateStock(long bookId, int onHand, String token) throws IOException, InterruptedException {
        requirePositive(bookId, "Book ID");
        if (onHand < 0)
            throw new IllegalArgumentException("Stock cannot be negative");
        requireToken(token);
        return requireBody(gateway.send("PUT", "/admin/stock/" + bookId, new StockUpdate(onHand), token,
                StockResponse.class));
    }
}
