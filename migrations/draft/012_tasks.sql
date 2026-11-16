-- DRAFT, phase 4 (docs/IMPLEMENTING.md). See the note at the top of 009.
--
-- A task: an envelope (ID, space and the three links the server keeps whole) and a content it only keeps (data:
-- title, dates, priority, recurrence, habit, reminders, who it is for…). One unit: the latest change wins, whole.
CREATE TABLE tasks (
 id uuid PRIMARY KEY,
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 -- Not foreign keys: a link is cleared by the code, with a new revision.
 project_id uuid,
 note_id uuid,
 parent_id uuid CHECK (parent_id <> id),
 updated_at timestamptz NOT NULL,
 revision bigint NOT NULL CHECK (revision > 0),
 updated_by uuid REFERENCES users(id) ON DELETE SET NULL,
 data jsonb NOT NULL CHECK (jsonb_typeof(data) = 'object')
);
CREATE INDEX tasks_changes ON tasks(space_id, revision);
CREATE INDEX tasks_project ON tasks(project_id) WHERE project_id IS NOT NULL;
CREATE INDEX tasks_note ON tasks(note_id) WHERE note_id IS NOT NULL;
CREATE INDEX tasks_parent ON tasks(parent_id) WHERE parent_id IS NOT NULL;
