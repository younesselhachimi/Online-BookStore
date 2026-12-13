package com.bookstore.order.api;

import java.util.Set;

import com.bookstore.order.exception.UnauthorizedException;
import com.bookstore.order.model.AuthenticatedUser;
import com.sun.net.httpserver.Headers;

final class IdentityHeaders {
    private static final Set<String> ROLES = Set.of("CUSTOMER", "ADMIN");

    private IdentityHeaders() {
    }

    static AuthenticatedUser read(Headers headers) {
        String userId = headers.getFirst("X-User-Id");
        String role = headers.getFirst("X-User-Role");
        if (userId == null || role == null || !ROLES.contains(role))
            throw new UnauthorizedException("Authentication required.");
        try {
            return new AuthenticatedUser(Long.parseLong(userId), "ADMIN".equals(role));
        } catch (IllegalArgumentException e) {
            throw new UnauthorizedException("Authentication required.");
        }
    }
}
