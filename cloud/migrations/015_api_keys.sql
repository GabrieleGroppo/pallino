-- An API key: a credential an account makes for a program that acts for it (an MCP server, a script), within its
-- grants. Only the SHA-256 of its secret is kept, as for an invitation: the secret can't be read again, and a copy
-- of this table opens nothing. A revoked key is deleted.
CREATE TABLE api_keys (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
 digest bytea NOT NULL UNIQUE CHECK (octet_length(digest) = 32),
 created_at timestamptz NOT NULL DEFAULT now(),
 -- NULL: it does not expire.
 expires_at timestamptz,
 -- Moved at most once a minute: a key in use does not write at every request.
 last_used_at timestamptz
);
CREATE INDEX api_keys_user ON api_keys(user_id, created_at DESC);

-- What a key may do with one kind of content in one space. It hangs on the account's membership, not on the space:
-- when the account leaves the space or is removed from it the grant goes with the membership, and joining again
-- does not bring it back.
CREATE TABLE api_key_grants (
 key_id uuid NOT NULL REFERENCES api_keys(id) ON DELETE CASCADE,
 membership_id uuid NOT NULL REFERENCES space_memberships(id) ON DELETE CASCADE,
 kind text NOT NULL CHECK (kind IN ('project', 'note', 'task')),
 actions text[] NOT NULL CHECK (cardinality(actions) > 0),
 PRIMARY KEY (key_id, membership_id, kind)
);
CREATE INDEX api_key_grants_membership ON api_key_grants(membership_id);
