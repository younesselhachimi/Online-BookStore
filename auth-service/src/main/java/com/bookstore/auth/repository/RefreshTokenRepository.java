package com.bookstore.auth.repository;

import com.bookstore.auth.model.RefreshSession;
import com.bookstore.auth.model.Session;
import java.time.Instant;

public interface RefreshTokenRepository {
    void create(Session access, RefreshSession refresh);
    RefreshSession findRefresh(String tokenHash);
    // Atomically consumes the old token and saves its replacements.
    // Reuse revokes the entire login session, including its access tokens.
    boolean rotate(String oldHash, Session access, RefreshSession refresh, Instant now);
    void revoke(String tokenHash);
}
