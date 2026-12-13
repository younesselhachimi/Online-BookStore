package com.bookstore.order.api;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.bookstore.order.model.AuthenticatedUser;
import com.bookstore.order.model.Order;
import com.bookstore.order.model.OrderStatus;
import com.bookstore.order.service.CheckoutService;
import com.bookstore.order.service.OrderQueryService;
import com.google.gson.Gson;

public class OrderHandler extends JsonHandler {
    private static final Pattern ONE_ORDER = Pattern.compile("/orders/(\\d+)");

    private final CheckoutService checkout;
    private final OrderQueryService queries;

    public OrderHandler(CheckoutService checkout, OrderQueryService queries, Gson gson) {
        super(gson);
        this.checkout = checkout;
        this.queries = queries;
    }

    @Override
    protected void route(JsonExchange exchange) throws IOException {
        AuthenticatedUser user = exchange.user();
        String path = exchange.path();
        if (path.equals("/orders")) {
            switch (exchange.method()) {
                case "POST" -> checkout(exchange, user);
                case "GET" -> exchange.send(200, OrderResponse.from(queries.history(user)));
                default -> throw new MethodNotAllowedException("GET, POST");
            }
        } else if (path.equals("/admin/orders")) {
            requireMethod(exchange, "GET");
            exchange.send(200, OrderResponse.from(queries.allOrders(user)));
        } else {
            Matcher one = ONE_ORDER.matcher(path);
            if (!one.matches())
                throw new RouteNotFoundException();
            requireMethod(exchange, "GET");
            exchange.send(200, OrderResponse.from(queries.findOrder(user, Long.parseLong(one.group(1)))));
        }
    }

    private void checkout(JsonExchange exchange, AuthenticatedUser user) throws IOException {
        Order order = checkout.checkout(user.userId());
        int status = order.getStatus() == OrderStatus.OUTCOME_UNKNOWN ? 202 : 201;
        exchange.header("Location", "/orders/" + order.getId());
        exchange.send(status, OrderResponse.from(order));
    }
}
