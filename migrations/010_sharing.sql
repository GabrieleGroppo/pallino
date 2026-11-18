-- A single-use link to join a space. Only the SHA-256 of its secret is kept: the link can't be read again, and a
-- copy of this table opens no space.
CREATE TABLE space_invitations (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 digest bytea NOT NULL UNIQUE CHECK (octet_length(digest) = 32),
 created_by uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 created_at timestamptz NOT NULL DEFAULT now(),
 expires_at timestamptz NOT NULL DEFAULT now() + interval '7 days',
 -- Who used it: kept after that account is deleted as "used", without the name.
 accepted_by uuid REFERENCES users(id) ON DELETE SET NULL,
 accepted_at timestamptz,
 revoked boolean NOT NULL DEFAULT false,
 CHECK (accepted_at IS NOT NULL OR accepted_by IS NULL)
);
CREATE INDEX invitations_space ON space_invitations(space_id, created_at DESC);

-- A space deleted by its owner leaves a tombstone for every member. Only the owner's own devices may bring it back
-- with a later copy; for the others its ID stays taken. The tombstones of today are all of owners.
ALTER TABLE space_tombstones ADD COLUMN owned boolean NOT NULL DEFAULT true;
