package com.bookstore.client.api;

import java.io.IOException;

import com.bookstore.client.model.CartResponse;

public interface CartClient {
    CartResponse getCart(String token) throws IOException, InterruptedException;
    CartResponse addToCart(long bookId, int quantity, String token) throws IOException, InterruptedException;
    CartResponse updateQuantity(long bookId, int quantity, String token) throws IOException, InterruptedException;
    CartResponse removeFromCart(long bookId, String token) throws IOException, InterruptedException;
}
