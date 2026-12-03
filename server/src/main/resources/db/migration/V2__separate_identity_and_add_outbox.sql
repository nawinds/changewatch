SELECT pg_advisory_xact_lock(1945210061);

ALTER TABLE monitors DROP CONSTRAINT monitors_owner_id_fkey;

-- On a fresh database V1 may create an empty table after identity has started.
-- A populated legacy table is handed off by the identity migration.
DO $$
BEGIN
    IF to_regclass('public.accounts') IS NOT NULL THEN
        LOCK TABLE public.accounts IN ACCESS EXCLUSIVE MODE;
        IF NOT EXISTS (SELECT 1 FROM public.accounts) THEN
            DROP TABLE public.accounts;
        END IF;
    END IF;
END $$;

CREATE TABLE change_outbox (
    id UUID PRIMARY KEY,
    monitor_id UUID NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX change_outbox_created_idx ON change_outbox (created_at, id);
