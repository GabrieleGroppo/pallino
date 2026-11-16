-- DRAFT, phase 3 (docs/IMPLEMENTING.md). See the note at the top of 009.
--
-- A note: an envelope the server reads (ID, space, project, instants, revisions), a content it only keeps (data),
-- and its text, a part of its own with its own revision. The ID is unique on the whole server: a member of two
-- spaces must never receive two records with one ID.
CREATE TABLE notes (
 id uuid PRIMARY KEY,
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 -- Not a foreign key: a link is cleared by the code, with a new revision, so that every device learns of it.
 project_id uuid,
 -- The header: space, project and data. updated_at is the author's instant, revision the note's place in the
 -- stream (its last change, of header or text), updated_by who last changed the header.
 updated_at timestamptz NOT NULL,
 revision bigint NOT NULL CHECK (revision > 0),
 updated_by uuid REFERENCES users(id) ON DELETE SET NULL,
 data jsonb NOT NULL CHECK (jsonb_typeof(data) = 'object'),
 -- The text. text_accepted_at is the server's clock when it took this text: it tells a text still being written
 -- from one that deserves a version.
 title text NOT NULL,
 body text NOT NULL,
 text_updated_at timestamptz NOT NULL,
 text_revision bigint NOT NULL CHECK (text_revision > 0 AND text_revision <= revision),
 text_hash bytea NOT NULL CHECK (octet_length(text_hash) = 32),
 text_by uuid REFERENCES users(id) ON DELETE SET NULL,
 text_accepted_at timestamptz NOT NULL DEFAULT now(),
 -- The images the text declares: [{"file","w","h","bytes"}].
 blobs jsonb NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(blobs) = 'array')
);
CREATE INDEX notes_changes ON notes(space_id, revision);
CREATE INDEX notes_project ON notes(project_id) WHERE project_id IS NOT NULL;

-- A text a note had (overwritten) or was sent and never had (lost). It goes with its note.
CREATE TABLE note_versions (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 note_id uuid NOT NULL REFERENCES notes(id) ON DELETE CASCADE,
 title text NOT NULL,
 body text NOT NULL,
 text_hash bytea NOT NULL CHECK (octet_length(text_hash) = 32),
 text_updated_at timestamptz NOT NULL,
 blobs jsonb NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(blobs) = 'array'),
 -- Who wrote it; the name is the one they had in the space then, and stays when they leave or are deleted.
 author_id uuid REFERENCES users(id) ON DELETE SET NULL,
 author_name text NOT NULL DEFAULT '',
 reason text NOT NULL CHECK (reason IN ('overwritten', 'lost')),
 saved_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX note_versions_note ON note_versions(note_id, saved_at DESC, id);
