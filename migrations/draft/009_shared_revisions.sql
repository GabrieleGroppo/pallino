-- DRAFT, phase 1 and 2 (docs/IMPLEMENTING.md). Not applied: only the files directly in migrations/ are embedded.
-- Move it there, unchanged or corrected, together with the code that needs it; once applied anywhere it is frozen.
--
-- Content belongs to the space, not to an account: whoever is a member sees it and changes it. Three things follow.

-- 1. One revision counter for the whole server. A row has one revision and, in a shared space, several accounts
-- read it, each with its own cursor: with a counter per account the cursor and the row would count differently.
-- users.revision stays as the account's head: the last revision that concerns it.
-- Cursors issued so far stay valid: the counter starts from the highest of them.
CREATE TABLE sync_counter (
 one boolean PRIMARY KEY DEFAULT true CHECK (one),
 revision bigint NOT NULL CHECK (revision >= 0)
);
INSERT INTO sync_counter(revision) SELECT coalesce(max(revision), 0) FROM users;

-- 2. A membership remembers the revision it was born at: the pull sends a row of a space when the row OR the
-- caller's membership is newer than the cursor, so whoever enters receives the whole space, and no row is rewritten.
-- The memberships of today are of owners, who already have their spaces: revision 0.
ALTER TABLE space_memberships
 ADD COLUMN revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0),
 ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();

-- 3. A space is gone for one account at a time: the owner deleted it (every member gets a row), the owner removed
-- a member, a member left. The key becomes (space, account).
ALTER TABLE space_tombstones RENAME COLUMN owner_id TO user_id;
ALTER TABLE space_tombstones RENAME CONSTRAINT space_tombstones_owner_id_fkey TO space_tombstones_user_id_fkey;
ALTER TABLE space_tombstones DROP CONSTRAINT space_tombstones_pkey;
ALTER TABLE space_tombstones ADD PRIMARY KEY (id, user_id);
ALTER TABLE space_tombstones ADD COLUMN reason text NOT NULL DEFAULT 'deleted'
 CHECK (reason IN ('deleted', 'removed', 'left'));
ALTER INDEX tombstones_owner RENAME TO tombstones_user;

-- Projects: who created one no longer decides who sees it, and deleting that account must not take the project
-- out of a space that is somebody else's.
ALTER TABLE projects RENAME COLUMN owner_id TO created_by;
ALTER TABLE projects ALTER COLUMN created_by DROP NOT NULL;
ALTER TABLE projects DROP CONSTRAINT projects_owner_id_fkey;
ALTER TABLE projects ADD CONSTRAINT projects_created_by_fkey
 FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
DROP INDEX projects_changes;
CREATE INDEX projects_changes ON projects(space_id, revision);

-- An alias names a project; who may see it is decided by where that project is.
ALTER TABLE project_aliases DROP COLUMN owner_id;

-- The tombstone of a record is in the space the record was last in, or left. space_id is not a foreign key: the
-- tombstone outlives the space, and keeps the ID from being used again by who could not see the record.
-- Those written before this migration know only their account: they stay visible to it alone (legacy_user_id).
ALTER TABLE content_tombstones DROP CONSTRAINT content_tombstones_pkey;
ALTER TABLE content_tombstones DROP CONSTRAINT content_tombstones_kind_check;
ALTER TABLE content_tombstones ADD CONSTRAINT content_tombstones_kind_check CHECK (kind IN ('project', 'note', 'task'));
ALTER TABLE content_tombstones RENAME COLUMN owner_id TO legacy_user_id;
ALTER TABLE content_tombstones RENAME CONSTRAINT content_tombstones_owner_id_fkey TO content_tombstones_legacy_user_id_fkey;
ALTER TABLE content_tombstones ALTER COLUMN legacy_user_id DROP NOT NULL;
ALTER TABLE content_tombstones ADD COLUMN space_id uuid;
ALTER TABLE content_tombstones ADD CONSTRAINT content_tombstones_place
 CHECK ((space_id IS NULL) <> (legacy_user_id IS NULL));
CREATE UNIQUE INDEX content_tombstones_in_space ON content_tombstones(kind, id, space_id) WHERE space_id IS NOT NULL;
CREATE UNIQUE INDEX content_tombstones_legacy ON content_tombstones(kind, id) WHERE space_id IS NULL;
DROP INDEX tombstone_changes;
CREATE INDEX tombstone_changes ON content_tombstones(space_id, revision) WHERE space_id IS NOT NULL;
CREATE INDEX tombstone_legacy_changes ON content_tombstones(legacy_user_id, revision) WHERE space_id IS NULL;
CREATE INDEX tombstone_ids ON content_tombstones(kind, id);
