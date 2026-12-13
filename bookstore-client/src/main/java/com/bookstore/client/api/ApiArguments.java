package com.bookstore.client.api;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

final class ApiArguments {
    private ApiArguments() {
    }

    static void requireToken(String token) {
        if (token == null || token.isBlank())
            throw new IllegalArgumentException("Sign in first");
    }

    static void requirePositive(long value, String name) {
        if (value <= 0)
            throw new IllegalArgumentException(name + " must be positive");
    }

    static <T> T requireBody(T value) throws IOException {
        if (value == null)
            throw new IOException("Gateway returned an empty response");
        return value;
    }

    static <T> List<T> requireList(T[] values) throws IOException {
        requireBody(values);
        List<T> list = Arrays.asList(values);
        if (list.contains(null))
            throw new IOException("Gateway returned an invalid list");
        return List.copyOf(list);
    }
}
