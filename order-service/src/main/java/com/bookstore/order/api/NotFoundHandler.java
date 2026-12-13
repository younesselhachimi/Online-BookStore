package com.bookstore.order.api;

import com.google.gson.Gson;

public class NotFoundHandler extends JsonHandler {

    public NotFoundHandler(Gson gson) {
        super(gson);
    }

    @Override
    protected void route(JsonExchange exchange) {
        throw new RouteNotFoundException();
    }
}
