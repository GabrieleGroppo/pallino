-- Consumed refresh digests exist only to detect replay. Sliding renewal keeps a
-- session alive indefinitely, so record issuance and prune old consumed rows.
ALTER TABLE refresh_tokens ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();
CREATE INDEX refresh_consumed_created ON refresh_tokens(created_at) WHERE consumed;
