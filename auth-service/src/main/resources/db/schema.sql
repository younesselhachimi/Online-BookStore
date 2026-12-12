-- Initial schema for a separate, empty Auth database.
CREATE TABLE users (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email TEXT NOT NULL CHECK (email <> '' AND email = LOWER(BTRIM(email))),
    hash_algorithm TEXT NOT NULL CHECK (hash_algorithm = 'PBKDF2WithHmacSHA256'),
    hash_iterations INTEGER NOT NULL CHECK (hash_iterations > 0),
    hash_key_length INTEGER NOT NULL CHECK (hash_key_length > 0 AND hash_key_length % 8 = 0),
    password_salt TEXT NOT NULL CHECK (password_salt <> ''),
    password_hash TEXT NOT NULL CHECK (password_hash <> ''),
    role TEXT NOT NULL CHECK (role IN ('CUSTOMER', 'ADMIN')),
    CONSTRAINT users_email_unique UNIQUE (email)
);

CREATE TABLE sessions (
    token_hash TEXT PRIMARY KEY CHECK (token_hash ~ '^[A-Za-z0-9_-]{43}$'),
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX sessions_user_id_idx ON sessions(user_id);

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
