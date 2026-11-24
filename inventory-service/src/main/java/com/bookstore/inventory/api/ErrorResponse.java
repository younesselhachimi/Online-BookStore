package com.bookstore.inventory.api;

public record ErrorResponse(String code, String message, String correlationId) { }
