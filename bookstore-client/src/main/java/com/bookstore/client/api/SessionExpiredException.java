package com.bookstore.client.api;

import java.io.IOException;

/** The login that started a protected operation is no longer usable; the user must sign in again. */
public final class SessionExpiredException extends IOException {
    private static final long serialVersionUID = 1L;
    private final long loginGeneration;

    public SessionExpiredException(long loginGeneration, String message) {
        super(message);
        this.loginGeneration = loginGeneration;
    }

    public long getLoginGeneration() { return loginGeneration; }
}
