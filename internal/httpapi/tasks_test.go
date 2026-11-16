package httpapi_test

import "testing"

// Phase 4: tasks. A task is one unit: the latest change of it wins, whole. The server reads its three links
// (project, note, parent task) and keeps them whole; everything else is `data`.
//
// aTask(space, title) is a new task. The rules a task shares with a note (retry, ID taken, a creation never
// moves, moving between spaces, deletion, validation of the envelope) are tested once more here on tasks, in one
// test, because they are another code path; what is the task's own has tests of its own.

// A task goes up and comes down, with its data as it was.
//
// A task whose data has title, due, time, prio, tags, reminders, a recurrence object, a habit object, who = a
// membership ID, and a field the server never heard of.
//   - "settled", with revision and updated_by; another device receives it with data equal as JSON.
//   - The same request again: the same revision, and the head does not move.
func TestTaskGoesUpAndComesDown(t *testing.T) { phase(t, 4) }

// The latest change of a task wins whole: there are no parts.
//
// Two devices hold a task at revision r. A completes it (data.done = true) at 10:00, from r. B, which has not seen
// that, renames it at 10:05, from r.
//   - B's write is accepted: the task has B's title and done = false. A's completion is gone: this is the known
//     weak point, written down in docs/API.md, and the test states it so that changing it is a decision.
//   - With B's change at 09:55 instead, B's outcome carries the task as A left it.
func TestLatestChangeOfATaskWinsWhole(t *testing.T) { phase(t, 4) }

// What a task shares with a note.
//
//   - "invalid" with reason "updated_at", "base_revision", "data" (not an object, or past Limits.TaskDataBytes),
//     "parent_id" (its own ID), without stopping the other tasks of the request.
//   - 400 for the whole request: an ID or a link that is not a UUID; the same task ID twice.
//   - "invalid_space" for a space the caller is not in; "id_taken" for the ID of a task the caller can't see, and
//     for a creation (base 0) of an ID that lives in another of the caller's spaces.
//   - A task ID equal to a note's ID is fine: IDs are unique per kind.
//   - Deleting: "settled" with `deleted` {kind "task", …}; a deletion older than the task's last change loses;
//     sending the task again from its tombstone's revision brings it back.
//   - Moving a task to another space of the caller: a deletion for who is only in the space it left, the task for
//     who is in both.
func TestTaskFollowsTheRulesOfARecord(t *testing.T) { phase(t, 4) }

// A link to something that is not there is saved empty; the task is saved all the same.
//
// One request each. A task sent with:
//   - a note_id nobody has → "settled", note_id null;
//   - the note_id of a note of ANOTHER space of the caller → null;
//   - a project_id of another space, or unknown → null;
//   - a parent_id unknown, or of a task of another space → null;
//   - a parent_id whose task has a parent of its own → null (two levels: a subtask has no subtasks).
//
// And kept: a note, a project and a parent that are alive in the task's space; and a note and a parent that
// arrive in the SAME request as the task, whatever the order of the lists.
func TestTaskLinksNeedTheirTarget(t *testing.T) { phase(t, 4) }

// What a task points at goes, and the task stays.
//
// A note with two tasks; a task with two subtasks; a project with a task.
//   - The note is deleted: its tasks stay, with note_id null, a NEW revision each, and the SAME updated_at and
//     updated_by; another device receives them.
//   - The parent is deleted: its subtasks stay, as tasks of their own.
//   - The project is deleted: its task stays in the space without a project.
//   - A task's own deletion in the same request as its note's: the task is deleted, not repaired.
func TestTaskStaysWhenWhatItPointsAtGoes(t *testing.T) { phase(t, 4) }

// Three levels become two, the same way whatever the order.
//
// P, T and C are tasks; C is a subtask of T.
//   - T is made a subtask of P: T keeps P as parent and C loses T (the deepest link goes). C has a new revision.
//   - The other order: T is a subtask of P first, then C is sent as a subtask of T: C is saved with no parent.
//   - Two tasks sent as each other's parent in one request: both are saved with no parent.
func TestThreeLevelsOfTasksBecomeTwo(t *testing.T) { phase(t, 4) }

// Links don't cross spaces.
//
// Spaces A and B of one account. In A: a note with a task, and a task with a subtask.
//   - The note moves to B alone: its task stays in A with note_id null.
//   - The note and its task move to B in one request: the link is kept.
//   - The parent moves to B alone: its subtask stays in A with no parent.
//   - A project moves to B: its tasks and notes go with it (TestProjectMovingTakesItsNotes), and a task that went
//     keeps its note only if the note went too.
func TestTaskLinksDontCrossSpaces(t *testing.T) { phase(t, 4) }

// A round sends parents first.
//
// PageRecords = 1. A project, a note in it, a task of the note, a subtask of the task. Then, in this order, the
// subtask is edited, then the task, then the note, then the project: revisions grow from child to parent.
//   - The pages arrive as project, note, task, subtask: by stage, not by revision.
//   - With a second note deleted before the round, its deletion is the last page.
//   - A subtask created during the round, after the tasks' stage went by, together with its new parent: the round
//     may deliver the subtask without its parent; then the subtask's revision is past `until`, which is how a
//     device knows to wait for the next round, where the parent comes first.
func TestRoundSendsParentsFirst(t *testing.T) { phase(t, 4) }

// A space that is deleted takes its tasks, except what the same request moved out.
//
// As TestDeletedSpaceTakesItsNotes, with a task and its subtask: moving only the parent out leaves the subtask to
// be deleted with the space, and the parent alive elsewhere.
func TestDeletedSpaceTakesItsTasks(t *testing.T) { phase(t, 4) }

// Tasks are of the space, and who a task is for is the members' business.
//
// A shared space. The owner creates a task with data.who = the member's membership ID.
//   - The member receives it with who unchanged; it completes it; the owner receives the completion with
//     updated_by = the member's membership.
//   - The member leaves the space: the task's data, who included, is untouched (the server never reads who), and
//     its updated_by is null.
func TestTasksBelongToTheSpace(t *testing.T) { phase(t, 4) }
