package com.bookstore.order.api;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.bookstore.order.model.AuthenticatedUser;
import com.bookstore.order.model.Cart;
import com.bookstore.order.service.CartService;
import com.google.gson.Gson;

public class CartHandler extends JsonHandler {
    private static final Pattern ITEM = Pattern.compile("/cart/items/(\\d+)");

    private final CartService carts;

    public CartHandler(CartService carts, Gson gson) {
        super(gson);
        this.carts = carts;
    }

    @Override
    protected void route(JsonExchange exchange) throws IOException {
        AuthenticatedUser user = exchange.user();
        String path = exchange.path();
        if (path.equals("/cart")) {
            requireMethod(exchange, "GET");
            reply(exchange, carts.getCart(user.userId()));
        } else if (path.equals("/cart/items")) {
            requireMethod(exchange, "POST");
            AddCartItemRequest request = exchange.read(AddCartItemRequest.class);
            request.validate();
            reply(exchange, carts.addItem(user.userId(), request.bookId(), request.quantity()));
        } else {
            Matcher item = ITEM.matcher(path);
            if (!item.matches())
                throw new RouteNotFoundException();
            changeItem(exchange, user, Long.parseLong(item.group(1)));
        }
    }

    private void changeItem(JsonExchange exchange, AuthenticatedUser user, long bookId) throws IOException {
        switch (exchange.method()) {
            case "PUT" -> {
                UpdateQuantityRequest request = exchange.read(UpdateQuantityRequest.class);
                request.validate();
                reply(exchange, carts.updateQuantity(user.userId(), bookId, request.quantity()));
            }
            case "DELETE" -> reply(exchange, carts.removeItem(user.userId(), bookId));
            default -> throw new MethodNotAllowedException("PUT, DELETE");
        }
    }

    private static void reply(JsonExchange exchange, Cart cart) throws IOException {
        exchange.send(200, CartResponse.from(cart));
    }
}
