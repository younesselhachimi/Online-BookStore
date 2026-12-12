package com.bookstore.auth.repository;

import com.bookstore.auth.model.Session;

public interface TokenRepository {

    // Saves a session; an existing token hash must not be overwritten.
    void save(Session session);

    // Returns null when the token hash is unknown.
    Session findByTokenHash(String tokenHash);
}
