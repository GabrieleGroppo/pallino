ALTER TABLE users ADD COLUMN username text;
UPDATE users SET username='u_' || replace(id::text,'-','');
ALTER TABLE users ALTER COLUMN username SET NOT NULL;
ALTER TABLE users ADD CONSTRAINT users_username_key UNIQUE(username);
ALTER TABLE users ADD CONSTRAINT users_username_check CHECK(username ~ '^[a-z0-9_]{3,40}$');

CREATE TABLE spaces (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 owner_id uuid NOT NULL REFERENCES users(id),
 name text NOT NULL CHECK(length(btrim(name)) BETWEEN 1 AND 100),
 palette integer NOT NULL CHECK(palette BETWEEN 0 AND 7),
 prompt text NOT NULL DEFAULT '' CHECK(length(prompt)<=10000),
 version bigint NOT NULL DEFAULT 1
);
CREATE TABLE space_memberships (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 user_id uuid REFERENCES users(id),
 name text NOT NULL CHECK(length(btrim(name)) BETWEEN 1 AND 100),
 role text NOT NULL CHECK(role IN ('owner','member')),
 UNIQUE(space_id,user_id),
 CHECK(role <> 'owner' OR user_id IS NOT NULL)
);
CREATE UNIQUE INDEX space_one_owner ON space_memberships(space_id) WHERE role='owner';
CREATE INDEX memberships_user ON space_memberships(user_id);
CREATE TABLE auth_sessions (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 user_id uuid REFERENCES users(id) ON DELETE CASCADE,
 membership_id uuid REFERENCES space_memberships(id) ON DELETE CASCADE,
 access_hash bytea NOT NULL UNIQUE CHECK(octet_length(access_hash)=32),
 expires_at timestamptz NOT NULL,
 refresh_expires_at timestamptz NOT NULL,
 CHECK((user_id IS NULL) <> (membership_id IS NULL))
);
CREATE INDEX sessions_user ON auth_sessions(user_id);
CREATE INDEX sessions_membership ON auth_sessions(membership_id);
CREATE TABLE refresh_tokens (
 digest bytea PRIMARY KEY CHECK(octet_length(digest)=32),
 session_id uuid NOT NULL REFERENCES auth_sessions(id) ON DELETE CASCADE,
 consumed boolean NOT NULL DEFAULT false
);
CREATE INDEX refresh_session ON refresh_tokens(session_id);
CREATE TABLE space_invitations (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 digest bytea NOT NULL UNIQUE CHECK(octet_length(digest)=32),
 expires_at timestamptz NOT NULL DEFAULT now()+interval '7 days',
 active boolean NOT NULL DEFAULT true,
 recovery_membership_id uuid REFERENCES space_memberships(id) ON DELETE CASCADE
);
CREATE INDEX invitations_space ON space_invitations(space_id);
CREATE TABLE pairings (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 invitation_id uuid NOT NULL REFERENCES space_invitations(id) ON DELETE CASCADE,
 user_id uuid REFERENCES users(id) ON DELETE CASCADE,
 digest bytea NOT NULL UNIQUE CHECK(octet_length(digest)=32),
 code text NOT NULL CHECK(code ~ '^[0-9]{8}$'),
 name text NOT NULL,
 status text NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','approved','rejected','claimed')),
 expires_at timestamptz NOT NULL,
 claim_until timestamptz,
 membership_id uuid REFERENCES space_memberships(id) ON DELETE CASCADE,
 UNIQUE(invitation_id,code)
);
CREATE INDEX pairings_invitation ON pairings(invitation_id);
