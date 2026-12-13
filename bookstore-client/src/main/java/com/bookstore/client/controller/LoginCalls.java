package com.bookstore.client.controller;

import java.io.IOException;
import java.util.Objects;

import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.model.ClientSession;

final class LoginCalls {
    private final SessionTokens tokens;
    private final long generation;

    LoginCalls(ClientSession session, SessionTokens tokens) {
        this.tokens = Objects.requireNonNull(tokens);
        this.generation = Objects.requireNonNull(session.snapshot(), "Sign in first").generation();
    }

    <T> T call(SessionTokens.TokenCall<T> request) throws IOException, InterruptedException {
        return tokens.call(generation, request);
    }
}
