-- Sharing is postponed (docs/proposals/shared-spaces.md). Spaces keep the
-- membership model: exactly one owner membership per space for now.
DROP TABLE pairings;
DROP TABLE space_invitations;
-- Cascades to standalone sessions and their refresh tokens.
DELETE FROM space_memberships WHERE role<>'owner';
-- Dropping the column also drops the subject CHECK and sessions_membership.
ALTER TABLE auth_sessions DROP COLUMN membership_id;
ALTER TABLE auth_sessions ALTER COLUMN user_id SET NOT NULL;
ALTER TABLE space_memberships ALTER COLUMN user_id SET NOT NULL;
