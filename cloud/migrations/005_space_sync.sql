-- Synchronization keeps the latest change of each space. Existing spaces
-- count as changed now; deletions leave a tombstone for the other devices.
ALTER TABLE spaces ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now();
CREATE TABLE space_tombstones (
 id uuid PRIMARY KEY,
 owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 deleted_at timestamptz NOT NULL
);
CREATE INDEX tombstones_owner ON space_tombstones(owner_id);
