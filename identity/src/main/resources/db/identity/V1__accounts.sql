-- Serialize legacy table handoff with the monitoring migration.
SELECT pg_advisory_xact_lock(1945210061);

DO $$
BEGIN
    IF to_regclass('public.accounts') IS NOT NULL THEN
        ALTER TABLE public.accounts SET SCHEMA identity;
    ELSE
        CREATE TABLE identity.accounts (
            id UUID PRIMARY KEY,
            name VARCHAR(100) NOT NULL,
            token_hash CHAR(64) NOT NULL UNIQUE,
            created_at TIMESTAMPTZ NOT NULL DEFAULT now()
        );
    END IF;
END $$;
