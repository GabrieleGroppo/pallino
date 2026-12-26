-- The history an account's revisions belong to. A client sends it with its cursor; after the database is restored
-- from a backup the operator rotates it (migrate rotate-epochs), and clients start again from zero instead of
-- holding a cursor the restored server never issued.
ALTER TABLE users ADD COLUMN sync_epoch uuid NOT NULL DEFAULT gen_random_uuid();
