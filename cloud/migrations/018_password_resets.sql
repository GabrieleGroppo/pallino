-- A link to choose a new password, sent to the account's address (docs/API.md, "Password dimenticata"). Only the
-- SHA-256 of its secret is kept, as for an invitation: a copy of this table opens no account. The rows of an account
-- go when its password changes, by a link or not, and those past their end with the hourly cleanup. They are also
-- the count of what was sent: an account has only so many at once (auth.ResetLinks).
CREATE TABLE password_resets (
 digest bytea PRIMARY KEY CHECK (octet_length(digest) = 32),
 user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 created_at timestamptz NOT NULL DEFAULT now(),
 expires_at timestamptz NOT NULL
);
CREATE INDEX password_resets_user ON password_resets(user_id);
