-- A refresh whose answer never reached the client (a timeout while the server wakes up, a connection cut, the app
-- closed mid-request) is asked again with the same, now consumed, token. Two facts tell that retry from a token
-- used twice: which token a refresh token was made from (previous), and whether the access token of the session's
-- current pair has been used. Rows written before this migration have no previous and count as used, so they keep
-- the earlier behaviour until their next refresh.
ALTER TABLE refresh_tokens ADD COLUMN previous bytea CHECK(previous IS NULL OR octet_length(previous)=32);
ALTER TABLE auth_sessions ADD COLUMN access_used boolean NOT NULL DEFAULT true;
