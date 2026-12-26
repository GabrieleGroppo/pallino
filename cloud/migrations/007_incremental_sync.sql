ALTER TABLE users ADD COLUMN revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0);
CREATE TABLE projects (
 id uuid PRIMARY KEY,
 owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 name text NOT NULL CHECK(length(btrim(name)) BETWEEN 1 AND 100),
 name_key text NOT NULL,
 updated_at timestamptz NOT NULL,
 revision bigint NOT NULL CHECK(revision > 0),
 UNIQUE(space_id,name_key)
);
CREATE INDEX projects_changes ON projects(owner_id,revision);
CREATE TABLE content_tombstones (
 kind text NOT NULL CHECK(kind='project'),
 id uuid NOT NULL,
 owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 deleted_at timestamptz NOT NULL,
 revision bigint NOT NULL CHECK(revision > 0),
 PRIMARY KEY(kind,id)
);
CREATE INDEX tombstone_changes ON content_tombstones(owner_id,revision);
-- Stable aliases let concurrent same-name creations converge, even after a retry or deletion.
CREATE TABLE project_aliases (
 id uuid PRIMARY KEY,
 owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 target_id uuid NOT NULL
);
CREATE INDEX aliases_owner ON project_aliases(owner_id);
CREATE TABLE push_devices (
 token text PRIMARY KEY CHECK(length(token) BETWEEN 1 AND 4096),
 session_id uuid NOT NULL REFERENCES auth_sessions(id) ON DELETE CASCADE,
 updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX push_devices_session ON push_devices(session_id);
