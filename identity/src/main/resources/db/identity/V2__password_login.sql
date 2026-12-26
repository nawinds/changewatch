ALTER TABLE identity.accounts
    ALTER COLUMN token_hash DROP NOT NULL,
    ADD COLUMN login VARCHAR(32) UNIQUE,
    ADD COLUMN password_hash TEXT,
    ADD CONSTRAINT account_password_pair CHECK ((login IS NULL) = (password_hash IS NULL)),
    ADD CONSTRAINT account_has_credentials CHECK (token_hash IS NOT NULL OR login IS NOT NULL);

CREATE TABLE identity.login_sessions (
    token_hash CHAR(64) PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES identity.accounts(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX login_sessions_account_expiration_idx ON identity.login_sessions (account_id, expires_at);
