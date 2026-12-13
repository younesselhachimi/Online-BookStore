package com.bookstore.client.api;

import static com.bookstore.client.api.ApiArguments.requireBody;
import static com.bookstore.client.api.ApiArguments.requireList;
import static com.bookstore.client.api.ApiArguments.requirePositive;
import static com.bookstore.client.api.ApiArguments.requireToken;

import java.io.IOException;
import java.util.List;

import com.bookstore.client.model.CartResponse;
import com.bookstore.client.model.OrderResponse;

public final class OrderApi implements CartClient, OrderClient {
    private record AddItem(long bookId, int quantity) { }
    private record Quantity(int quantity) { }

    private final GatewayClient gateway;

    public OrderApi(GatewayClient gateway) {
        this.gateway = gateway;
    }

    @Override
    public CartResponse getCart(String token) throws IOException, InterruptedException {
        requireToken(token);
        return requireBody(gateway.send("GET", "/cart", null, token, CartResponse.class));
    }

    @Override
    public CartResponse addToCart(long bookId, int quantity, String token) throws IOException, InterruptedException {
        requirePositive(bookId, "Book ID");
        requirePositive(quantity, "Quantity");
        requireToken(token);
        return requireBody(gateway.send("POST", "/cart/items", new AddItem(bookId, quantity), token,
                CartResponse.class));
    }

    @Override
    public CartResponse updateQuantity(long bookId, int quantity, String token)
            throws IOException, InterruptedException {
        requirePositive(bookId, "Book ID");
        requirePositive(quantity, "Quantity");
        requireToken(token);
        return requireBody(gateway.send("PUT", "/cart/items/" + bookId, new Quantity(quantity), token,
                CartResponse.class));
    }

    @Override
    public CartResponse removeFromCart(long bookId, String token) throws IOException, InterruptedException {
        requirePositive(bookId, "Book ID");
        requireToken(token);
        return requireBody(gateway.send("DELETE", "/cart/items/" + bookId, null, token, CartResponse.class));
    }

    @Override
    public OrderResponse checkout(String token) throws IOException, InterruptedException {
        requireToken(token);
        return requireBody(gateway.send("POST", "/orders", null, token, OrderResponse.class));
    }

    @Override
    public List<OrderResponse> history(String token) throws IOException, InterruptedException {
        requireToken(token);
        return requireList(gateway.send("GET", "/orders", null, token, OrderResponse[].class));
    }

    @Override
    public OrderResponse findOrder(long orderId, String token) throws IOException, InterruptedException {
        requirePositive(orderId, "Order ID");
        requireToken(token);
        return requireBody(gateway.send("GET", "/orders/" + orderId, null, token, OrderResponse.class));
    }

    @Override
    public List<OrderResponse> allOrders(String token) throws IOException, InterruptedException {
        requireToken(token);
        return requireList(gateway.send("GET", "/admin/orders", null, token, OrderResponse[].class));
    }
}
