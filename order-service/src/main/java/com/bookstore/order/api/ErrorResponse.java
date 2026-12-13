package com.bookstore.order.api;

public record ErrorResponse(String code, String message, String correlationId) { }
