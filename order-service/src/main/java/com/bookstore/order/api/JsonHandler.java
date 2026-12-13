package com.bookstore.order.api;

import java.io.IOException;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

abstract class JsonHandler implements HttpHandler {
    private final Gson gson;

    protected JsonHandler(Gson gson) {
        this.gson = gson;
    }

    @Override
    public final void handle(HttpExchange exchange) throws IOException {
        JsonExchange json = new JsonExchange(exchange, gson);
        try {
            route(json);
        } catch (RuntimeException e) {
            if (e instanceof MethodNotAllowedException notAllowed)
                json.header("Allow", notAllowed.allowed());
            ApiError error = ApiError.from(e);
            json.send(error.status(), new ErrorResponse(error.code(), error.message(), json.correlationId()));
        }
    }

    protected abstract void route(JsonExchange exchange) throws IOException;

    protected static void requireMethod(JsonExchange exchange, String allowed) {
        if (!allowed.equals(exchange.method()))
            throw new MethodNotAllowedException(allowed);
    }
}
