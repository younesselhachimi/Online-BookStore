-- Run once on an existing Auth database, before starting the updated service.
-- Existing users and access tokens are preserved; log in again to obtain a refresh token.
BEGIN;
CREATE TABLE session_families (
    id UUID PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE TABLE refresh_sessions (
    token_hash TEXT PRIMARY KEY CHECK (token_hash ~ '^[A-Za-z0-9_-]{43}$'),
    family_id UUID NOT NULL REFERENCES session_families(id) ON DELETE CASCADE,
    access_token_hash TEXT NOT NULL UNIQUE REFERENCES sessions(token_hash) ON DELETE CASCADE,
    used BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX refresh_sessions_family_idx ON refresh_sessions(family_id);
CREATE INDEX session_families_user_idx ON session_families(user_id);
COMMIT;
