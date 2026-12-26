-- Deleting an account deletes everything that belongs to it: its spaces (and
-- through them memberships), its memberships in other spaces, sessions,
-- refresh tokens and tombstones. Future content tables reference spaces or
-- users with ON DELETE CASCADE too.
ALTER TABLE spaces DROP CONSTRAINT spaces_owner_id_fkey;
ALTER TABLE spaces ADD CONSTRAINT spaces_owner_id_fkey FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE;
ALTER TABLE space_memberships DROP CONSTRAINT space_memberships_user_id_fkey;
ALTER TABLE space_memberships ADD CONSTRAINT space_memberships_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
