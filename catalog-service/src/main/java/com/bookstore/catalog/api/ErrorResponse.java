package com.bookstore.catalog.api;

public record ErrorResponse(String code, String message, String correlationId) {
}
