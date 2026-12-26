-- A project's icon, as the app has had it since 0.25: the key of one of its icons ("school", "travel"), "" for none.
-- The server keeps the key and never reads it, so an app with icons this server has never heard of can still send
-- them. NULL is a project no client that knows icons has written yet: every project from before this migration,
-- and those made or renamed since by earlier versions, which don't send an icon and keep the one there is. A client
-- that reads NULL keeps the icon it has.
--
-- A nullable column with no default: PostgreSQL adds it without rewriting the table, and the check only reads it.
ALTER TABLE projects ADD COLUMN icon text CHECK (icon ~ '^([a-z][a-z0-9_-]{0,31})?$');
