package com.bookstore.auth;

import com.bookstore.auth.exception.EmailAlreadyUsedException;
import com.bookstore.auth.model.*;
import com.bookstore.auth.repository.*;

import java.util.HashMap;
import java.util.Map;
import java.time.Instant;

final class AuthTestRepositories {

    static final PasswordHash HASH = new PasswordHash("PBKDF2WithHmacSHA256", 2, 128,
            "c2FsdA==", "rk0Mla9rRtMtCt/5KPBt0A==");

    static final class Users implements UserRepository {
        final Map<Long, User> rows = new HashMap<>();
        boolean rejectInsert;
        private long nextId = 1;

        public User findByEmail(String email) {
            return rows.values().stream().filter(user -> user.email().equals(email))
                    .findFirst().orElse(null);
        }

        public User findById(long id) { return rows.get(id); }

        public User add(String email, PasswordHash hash, Role role) {
            String normalized = User.normalizeEmail(email);
            if (rejectInsert || findByEmail(normalized) != null) {
                throw new EmailAlreadyUsedException();
            }
            User user = new User(nextId, normalized, hash, role);
            rows.put(nextId++, user);
            return user;
        }
    }

    static final class Tokens implements TokenRepository, RefreshTokenRepository {
        final Map<String, Session> rows = new HashMap<>();
        final Map<String, RefreshSession> refreshRows = new HashMap<>();
        final Map<String, String> accessHashes = new HashMap<>();
        boolean failSave;

        public void save(Session session) {
            if (failSave) throw new IllegalStateException("Simulated storage failure");
            if (rows.putIfAbsent(session.tokenHash(), session) != null) {
                throw new IllegalStateException("Duplicate token hash");
            }
        }

        public Session findByTokenHash(String hash) { return rows.get(hash); }

        public void create(Session access, RefreshSession refresh) {
            save(access);
            refreshRows.put(refresh.tokenHash(), refresh);
            accessHashes.put(refresh.tokenHash(), access.tokenHash());
        }

        public RefreshSession findRefresh(String hash) { return refreshRows.get(hash); }

        public boolean rotate(String oldHash, Session access, RefreshSession next, Instant now) {
            RefreshSession old = refreshRows.get(oldHash);
            if (old == null) return false;
            if (old.used()) { revoke(oldHash); return false; }
            if (old.revoked() || !old.expiresAt().isAfter(now)) return false;
            create(access, next);
            refreshRows.put(oldHash, new RefreshSession(oldHash, old.familyId(), old.userId(),
                    old.expiresAt(), true, false));
            return true;
        }

        public void revoke(String hash) {
            RefreshSession old = refreshRows.get(hash);
            if (old == null) return;
            refreshRows.replaceAll((key, row) -> {
                if (!row.familyId().equals(old.familyId())) return row;
                rows.remove(accessHashes.get(key));
                return new RefreshSession(key, row.familyId(), row.userId(), row.expiresAt(), row.used(), true);
            });
        }
    }
}
