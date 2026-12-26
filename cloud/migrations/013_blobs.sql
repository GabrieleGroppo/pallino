-- Which space holds which image. The file is named by the SHA-256 of its content and kept once, outside the
-- database (BLOB_DIR); a row here is one space's right to it. Members download the images of the notes they
-- share, so an image belongs to the space and not to who uploaded it.
CREATE TABLE blobs (
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 sha256 bytea NOT NULL CHECK (octet_length(sha256) = 32),
 bytes bigint NOT NULL CHECK (bytes > 0),
 mime text NOT NULL CHECK (mime IN ('image/webp', 'image/png', 'image/jpeg', 'image/gif')),
 created_by uuid REFERENCES users(id) ON DELETE SET NULL,
 created_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY (space_id, sha256)
);
-- The cleanup asks which hashes no space holds any more.
CREATE INDEX blobs_hash ON blobs(sha256);

-- Hashes whose last row may have gone without the cleanup seeing it: the rows of a space that is deleted go with
-- it, and an upload can save its file and then be refused its row. The cleanup asks about each whether a space
-- still holds it, and removes its file when none does.
CREATE TABLE released_blobs (
 sha256 bytea PRIMARY KEY CHECK (octet_length(sha256) = 32)
);
