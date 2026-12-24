-- The icon and colour a member chose for a space, for themselves: in the apps the two are one choice, the palette.
-- The owner's is the space's own palette, so an owner has none here. NULL is a member who never chose, and sees the
-- owner's. look_updated_at is when they chose, on their device: the latest choice wins, as for the space itself, but
-- apart from it.
--
-- They live on the membership, so they go with it when the member leaves or is removed. Nullable columns with no
-- default: PostgreSQL adds them without rewriting the table, and an earlier server still runs on it.
ALTER TABLE space_memberships
 ADD COLUMN look_palette integer CHECK (look_palette BETWEEN 0 AND 7),
 ADD COLUMN look_updated_at timestamptz,
 ADD CONSTRAINT space_memberships_look CHECK ((look_palette IS NULL) = (look_updated_at IS NULL));
