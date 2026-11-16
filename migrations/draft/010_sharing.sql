-- DRAFT, phase 2 (docs/IMPLEMENTING.md). See the note at the top of 009.
--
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
