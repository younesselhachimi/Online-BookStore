package com.bookstore.order.api;

class MethodNotAllowedException extends RuntimeException {
    private final String allowed;

    MethodNotAllowedException(String allowed) {
        super("Allowed methods: " + allowed + ".");
        this.allowed = allowed;
    }

    String allowed() {
        return allowed;
    }
}
