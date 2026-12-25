CREATE TABLE zbank_donation (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    bank_request_id UUID NOT NULL UNIQUE,
    amount_kopecks BIGINT NOT NULL CHECK (amount_kopecks BETWEEN 1 AND 100000000000000),
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'DECLINED')),
    operation_id UUID,
    error_code TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE UNIQUE INDEX zbank_donation_one_pending_per_account
    ON zbank_donation (owner_id) WHERE status = 'PENDING';

CREATE INDEX zbank_donation_latest
    ON zbank_donation (owner_id, created_at DESC);
