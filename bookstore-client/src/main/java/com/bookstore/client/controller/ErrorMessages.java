package com.bookstore.client.controller;

import java.io.IOException;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.api.SessionExpiredException;

public final class ErrorMessages {
    private ErrorMessages() {
    }

    public static String describe(Throwable error) {
        if (error instanceof SessionExpiredException && error.getMessage() != null)
            return error.getMessage();
        if (error instanceof GatewayException gateway)
            return forStatus(gateway) + reference(gateway);
        if (error instanceof IllegalArgumentException && error.getMessage() != null)
            return error.getMessage() + ".";
        if (error instanceof IOException)
            return "Could not reach the bookstore. Check the connection and try again.";
        return "Something went wrong. Try again.";
    }

    private static String forStatus(GatewayException error) {
        return switch (error.getStatusCode()) {
            case 400 -> "The request was rejected. Check the values and try again.";
            case 401 -> "Your session has expired. Sign in again.";
            case 403 -> "This action needs an administrator account.";
            case 404 -> "This item no longer exists. Reload and try again.";
            case 409 -> "This change conflicts with the current state. Reload and try again.";
            case 500, 502, 503, 504 -> "A bookstore service is unavailable. Try again shortly.";
            default -> "The bookstore could not complete the request.";
        };
    }

    private static String reference(GatewayException error) {
        return error.getCorrelationId() == null ? "" : " Reference: " + error.getCorrelationId() + ".";
    }
}
