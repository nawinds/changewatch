CREATE TABLE push_installations (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    firebase_installation_id VARCHAR(256) NOT NULL,
    refreshed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX push_installations_owner_idx ON push_installations (owner_id, refreshed_at);

CREATE TABLE push_deliveries (
    change_id UUID NOT NULL REFERENCES changes(id) ON DELETE CASCADE,
    installation_id UUID NOT NULL REFERENCES push_installations(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    attempts INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (change_id, installation_id)
);

CREATE INDEX push_deliveries_due_idx ON push_deliveries (next_attempt_at);
CREATE INDEX push_deliveries_installation_idx ON push_deliveries (installation_id);

CREATE FUNCTION queue_change_push() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO push_deliveries (change_id, installation_id)
    SELECT NEW.id, installation.id
    FROM monitors AS monitor
    JOIN push_installations AS installation ON installation.owner_id = monitor.owner_id
    WHERE monitor.id = NEW.monitor_id
      AND installation.refreshed_at >= now() - INTERVAL '60 days';
    RETURN NEW;
END;
$$;

CREATE TRIGGER queue_change_push AFTER INSERT ON changes
    FOR EACH ROW WHEN (NEW.matches_rule)
    EXECUTE FUNCTION queue_change_push();
