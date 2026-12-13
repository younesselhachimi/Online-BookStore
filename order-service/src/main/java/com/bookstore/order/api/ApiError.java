package com.bookstore.order.api;

import com.bookstore.order.exception.BookNotFoundException;
import com.bookstore.order.exception.CheckoutInProgressException;
import com.bookstore.order.exception.EmptyCartException;
import com.bookstore.order.exception.ForbiddenException;
import com.bookstore.order.exception.InvalidTransitionException;
import com.bookstore.order.exception.OrderNotFoundException;
import com.bookstore.order.exception.ServiceUnavailableException;
import com.bookstore.order.exception.UnauthorizedException;
import com.google.gson.JsonParseException;

record ApiError(int status, String code, String message) {

    static ApiError from(RuntimeException e) {
        if (e instanceof UnauthorizedException)
            return new ApiError(401, "UNAUTHORIZED", e.getMessage());
        if (e instanceof ForbiddenException)
            return new ApiError(403, "FORBIDDEN", e.getMessage());
        if (e instanceof RouteNotFoundException)
            return new ApiError(404, "NOT_FOUND", e.getMessage());
        if (e instanceof BookNotFoundException)
            return new ApiError(404, "BOOK_NOT_FOUND", e.getMessage());
        if (e instanceof OrderNotFoundException)
            return new ApiError(404, "ORDER_NOT_FOUND", e.getMessage());
        if (e instanceof MethodNotAllowedException)
            return new ApiError(405, "METHOD_NOT_ALLOWED", e.getMessage());
        if (e instanceof EmptyCartException)
            return new ApiError(409, "EMPTY_CART", e.getMessage());
        if (e instanceof CheckoutInProgressException)
            return new ApiError(409, "CHECKOUT_IN_PROGRESS", e.getMessage());
        if (e instanceof InvalidTransitionException)
            return new ApiError(409, "CONFLICT", e.getMessage());
        if (e instanceof JsonParseException)
            return new ApiError(400, "INVALID_INPUT", "The body is not valid JSON.");
        if (e instanceof IllegalArgumentException)
            return new ApiError(400, "INVALID_INPUT", e.getMessage());
        if (e instanceof ServiceUnavailableException)
            return new ApiError(503, "SERVICE_UNAVAILABLE", "A required service is unavailable. Try again later.");
        return new ApiError(500, "INTERNAL_ERROR", "Unexpected error.");
    }
}
