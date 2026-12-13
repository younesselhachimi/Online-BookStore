package com.bookstore.order.api;

class RouteNotFoundException extends RuntimeException {
    RouteNotFoundException() {
        super("No such route.");
    }
}
