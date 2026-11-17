package httpapi_test

import (
	"encoding/json"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
)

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
func TestTaskGoesUpAndComesDown(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	b := f.device("owner")
	space := f.space(a.AccessToken, "Tasks")
	task := aTask(space.ID, "Scrivere il capitolo 2")
	task.Data = object(map[string]any{
		"schema": 1, "title": "Scrivere il capitolo 2", "due": "2026-11-17", "time": "5:00 PM", "prio": 2, "tags": []string{"tesi"},
		"reminders":  []string{"before 30"},
		"recurrence": map[string]any{"every": "week", "days": []int{1, 3}, "until": nil},
		"habit":      map[string]any{"total": 3, "streak": 2, "best": 5},
		"who":        space.MembershipID,
		"never_seen": map[string]any{"nested": []any{1, 2.5, nil, "x"}},
	})
	r := f.round(a.AccessToken, roundWire{Tasks: []taskWire{task}})
	o := r.Outcomes[0]
	if o.Kind != "task" || o.Code != "settled" || o.Task == nil || o.Task.Revision == 0 || o.Task.UpdatedBy == nil || *o.Task.UpdatedBy != space.MembershipID ||
		o.Task.Space != space.ID || o.Task.Project != nil || o.Task.Note != nil || o.Task.Parent != nil || !o.Task.At.Equal(task.At) || !sameJSON(o.Task.Data, task.Data) {
		t.Fatalf("bad outcome: %+v %+v", o, o.Task)
	}
	down := f.pull(b, 0).Tasks
	if len(down) != 1 || down[0].ID != task.ID || down[0].Revision != o.Task.Revision || !sameJSON(down[0].Data, task.Data) ||
		down[0].UpdatedBy == nil || *down[0].UpdatedBy != space.MembershipID {
		t.Fatalf("the other device received: %+v", down)
	}
	again := f.round(a.AccessToken, roundWire{Tasks: []taskWire{task}})
	if again.Revision != r.Revision || again.Outcomes[0].Task == nil || again.Outcomes[0].Task.Revision != o.Task.Revision {
		t.Fatalf("sending the task again changed something: head %d (was %d), %+v", again.Revision, r.Revision, again.Outcomes[0].Task)
	}
}

// The latest change of a task wins whole: there are no parts.
//
// Two devices hold a task at revision r. A completes it (data.done = true) at 10:00, from r. B, which has not seen
// that, renames it at 10:05, from r.
//   - B's write is accepted: the task has B's title and done = false. A's completion is gone: this is the known
//     weak point, written down in docs/API.md, and the test states it so that changing it is a decision.
//   - With B's change at 09:55 instead, B's outcome carries the task as A left it.
func TestLatestChangeOfATaskWinsWhole(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	b := f.device("owner")
	space := f.space(a.AccessToken, "Tasks")
	for _, c := range []struct {
		name    string
		renamed time.Duration // how long ago B renamed it; A completed it 10 minutes ago
		bWins   bool
	}{
		{"B renames after A completes", 5 * time.Minute, true},
		{"B renames before A completes", 15 * time.Minute, false},
	} {
		task := aTask(space.ID, "Write")
		task.At = past(time.Hour)
		r := f.round(a.AccessToken, roundWire{Tasks: []taskWire{task}}).Outcomes[0].Task.Revision
		done := task
		done.Base, done.At = r, past(10*time.Minute)
		done.Data = object(map[string]any{"schema": 1, "title": "Write", "done": true})
		if o := f.round(a.AccessToken, roundWire{Tasks: []taskWire{done}}).Outcomes[0]; o.Task == nil || !sameJSON(o.Task.Data, done.Data) {
			t.Fatalf("%s: A's completion: %+v", c.name, o)
		}
		renamed := task
		renamed.Base, renamed.At = r, past(c.renamed)
		renamed.Data = object(map[string]any{"schema": 1, "title": "Rewrite", "done": false})
		o := f.round(b, roundWire{Tasks: []taskWire{renamed}}).Outcomes[0]
		want := done.Data
		if c.bWins {
			want = renamed.Data
		}
		if o.Code != "settled" || o.Task == nil || !sameJSON(o.Task.Data, want) {
			t.Fatalf("%s: B's outcome %+v, want data %s", c.name, o.Task, want)
		}
	}
}

// What a task shares with a note.
//
//   - "invalid" with reason "updated_at", "base_revision", "data" (not an object, past Limits.TaskDataBytes, or
//     JSON that PostgreSQL can't keep, as a \u0000), "parent_id" (its own ID), without stopping the other tasks of
//     the request.
//   - 400 for the whole request: an ID or a link that is not a UUID; the same task ID twice.
//   - "invalid_space" for a space the caller is not in; "id_taken" for the ID of a task the caller can't see, and
//     for a creation (base 0) of an ID that lives in another of the caller's spaces.
//   - A task ID equal to a note's ID is fine: IDs are unique per kind.
//   - Deleting: "settled" with `deleted` {kind "task", …}; a deletion older than the task's last change loses;
//     sending the task again from its tombstone's revision brings it back.
//   - Moving a task to another space of the caller: a deletion for who is only in the space it left, the task for
//     who is in both.
func TestTaskFollowsTheRulesOfARecord(t *testing.T) {
	f := newFixture(t)
	spaceA, tokens := f.shared("peter", "quinn")
	p, q := tokens[0], tokens[1]
	spaceB := f.space(p, "B").ID
	l := cloud.DefaultLimits

	// invalid, beside a good task that goes on
	for _, c := range []struct {
		reason string
		change func(*taskWire)
	}{
		{"updated_at", func(k *taskWire) { k.At = time.Time{} }},
		{"base_revision", func(k *taskWire) { k.Base = -1 }},
		{"data", func(k *taskWire) { k.Data = json.RawMessage(`[]`) }},
		{"data", func(k *taskWire) { k.Data = json.RawMessage(`"x"`) }},
		{"data", func(k *taskWire) { k.Data = nil }},
		{"data", func(k *taskWire) { k.Data = object(map[string]any{"title": strings.Repeat("a", l.TaskDataBytes)}) }},
		{"data", func(k *taskWire) { k.Data = json.RawMessage(`{"title":"\u0000"}`) }},
		{"parent_id", func(k *taskWire) { k.Parent = ref(k.ID) }},
	} {
		good, bad := aTask(spaceA, "Good"), aTask(spaceA, "Bad")
		c.change(&bad)
		r := f.round(p, roundWire{Tasks: []taskWire{bad, good}})
		if o := r.Outcomes[0]; o.Kind != "task" || o.Code != "invalid" || o.Reason != c.reason || o.Task != nil {
			t.Fatalf("want invalid %s: %+v", c.reason, o)
		}
		if o := r.Outcomes[1]; o.Code != "settled" || o.Task == nil {
			t.Fatalf("the good task beside an invalid %s: %+v", c.reason, o)
		}
	}

	// 400 for the whole request, and nothing saved
	before := len(f.pull(p, 0).Tasks)
	notUUID := "not-a-uuid"
	twice := aTask(spaceA, "Twice")
	for _, body := range []roundWire{
		{Tasks: []taskWire{func() taskWire { k := aTask(spaceA, "x"); k.ID = notUUID; return k }()}},
		{Tasks: []taskWire{func() taskWire { k := aTask(spaceA, "x"); k.Space = notUUID; return k }()}},
		{Tasks: []taskWire{func() taskWire { k := aTask(spaceA, "x"); k.Project = &notUUID; return k }()}},
		{Tasks: []taskWire{func() taskWire { k := aTask(spaceA, "x"); k.Note = &notUUID; return k }()}},
		{Tasks: []taskWire{func() taskWire { k := aTask(spaceA, "x"); k.Parent = &notUUID; return k }()}},
		{Tasks: []taskWire{twice, func() taskWire { k := twice; k.ID = strings.ToUpper(k.ID); return k }()}},
		{Tasks: []taskWire{twice}, Deleted: []goneWire{{Kind: "task", ID: twice.ID, At: time.Now().UTC()}}},
	} {
		f.call("POST", "/v1/sync", body, p, 400)
	}
	if after := len(f.pull(p, 0).Tasks); after != before {
		t.Fatalf("a refused request saved tasks: %d then %d", before, after)
	}

	// invalid_space and id_taken
	_, outsider := f.account("outsider")
	theirs := f.space(outsider.AccessToken, "Theirs").ID
	if o := f.round(outsider.AccessToken, roundWire{Tasks: []taskWire{aTask(spaceA, "In")}}).Outcomes[0]; o.Code != "invalid_space" || o.Task != nil {
		t.Fatalf("a task into a space of others: %+v", o)
	}
	k := aTask(spaceA, "Peter's")
	k.At = past(time.Hour)
	created := f.round(p, roundWire{Tasks: []taskWire{k}}).Outcomes[0].Task
	steal := k
	steal.Space = theirs
	if o := f.round(outsider.AccessToken, roundWire{Tasks: []taskWire{steal}}).Outcomes[0]; o.Code != "id_taken" || o.Task != nil || o.Deleted != nil {
		t.Fatalf("the ID of a task the caller can't see: %+v", o)
	}
	if o := f.round(outsider.AccessToken, roundWire{Deleted: []goneWire{{Kind: "task", ID: k.ID, At: time.Now().UTC()}}}).Outcomes[0]; o.Code != "id_taken" {
		t.Fatalf("deleting a task the caller can't see: %+v", o)
	}
	copyOf := k
	copyOf.Space = spaceB
	if o := f.round(p, roundWire{Tasks: []taskWire{copyOf}}).Outcomes[0]; o.Code != "id_taken" || o.Task != nil {
		t.Fatalf("a creation moved a task: %+v", o)
	}

	// a task and a note may share an ID
	n := aNote(spaceA, "Same ID", "")
	n.ID = k.ID
	if o := f.round(p, roundWire{Notes: []noteWire{n}}).Outcomes[0]; o.Code != "settled" || o.Note == nil {
		t.Fatalf("a note with a task's ID: %+v", o)
	}

	// moving: a deletion for Q, who is only in A; the task for P's other device, which is in both
	other := f.device("peter")
	qCursor, pCursor := f.pull(q, 0).Next, f.pull(other, 0).Next
	move := k
	move.Space, move.Base, move.At = spaceB, created.Revision, past(30*time.Minute)
	moved := f.round(p, roundWire{Tasks: []taskWire{move}}).Outcomes[0].Task
	if moved == nil || moved.Space != spaceB {
		t.Fatalf("the move: %+v", moved)
	}
	qRound := f.pull(q, qCursor)
	if len(qRound.Tasks) != 0 || len(qRound.Deleted) != 1 || qRound.Deleted[0].Kind != "task" || qRound.Deleted[0].ID != k.ID || qRound.Deleted[0].Space != spaceA {
		t.Fatalf("Q after the move: %+v %+v", qRound.Tasks, qRound.Deleted)
	}
	pRound := f.pull(other, pCursor)
	if len(pRound.Tasks) != 1 || pRound.Tasks[0].Space != spaceB || len(pRound.Deleted) != 0 {
		t.Fatalf("P's other device after the move: %+v %+v", pRound.Tasks, pRound.Deleted)
	}

	// deleting
	older := goneWire{Kind: "task", ID: k.ID, At: past(2 * time.Hour), Base: created.Revision}
	if o := f.round(p, roundWire{Deleted: []goneWire{older}}).Outcomes[0]; o.Task == nil || o.Deleted != nil || o.Task.Revision != moved.Revision {
		t.Fatalf("a deletion older than the last change won: %+v", o)
	}
	cursor := f.pull(other, 0).Next
	r := f.round(p, roundWire{Deleted: []goneWire{{Kind: "task", ID: k.ID, At: time.Now().UTC(), Base: moved.Revision}}})
	d := r.Outcomes[0].Deleted
	if o := r.Outcomes[0]; o.Kind != "task" || o.Code != "settled" || o.Task != nil || d == nil || d.Kind != "task" || d.ID != k.ID || d.Space != spaceB || d.Revision == 0 {
		t.Fatalf("bad deletion: %+v %+v", o, d)
	}
	if got := f.pull(other, cursor).Deleted; len(got) != 1 || got[0].Kind != "task" || got[0].ID != k.ID {
		t.Fatalf("the other device did not learn of it: %+v", got)
	}
	back := move
	back.Base, back.At = d.Revision, past(time.Second)
	o := f.round(p, roundWire{Tasks: []taskWire{back}}).Outcomes[0]
	if o.Code != "settled" || o.Task == nil || o.Task.Revision <= d.Revision || o.Task.Space != spaceB {
		t.Fatalf("a task sent from its tombstone did not come back: %+v", o)
	}
}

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
func TestTaskLinksNeedTheirTarget(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	token := a.AccessToken
	here, elsewhere := f.space(token, "Here").ID, f.space(token, "Elsewhere").ID
	noteAway := aNote(elsewhere, "Away", "")
	projectAway := projectWire{ID: newUUID(), Space: elsewhere, Name: "Away", At: past(time.Minute)}
	taskAway := aTask(elsewhere, "Away")
	noteHere := aNote(here, "Here", "")
	projectHere := projectWire{ID: newUUID(), Space: here, Name: "Here", At: past(time.Minute)}
	parentHere, childHere := aTask(here, "Parent"), aTask(here, "Child")
	childHere.Parent = ref(parentHere.ID)
	f.round(token, roundWire{Projects: []projectWire{projectAway, projectHere}, Notes: []noteWire{noteAway, noteHere}, Tasks: []taskWire{taskAway, parentHere, childHere}})

	for _, c := range []struct {
		name   string
		change func(*taskWire)
	}{
		{"a note nobody has", func(k *taskWire) { k.Note = ref(newUUID()) }},
		{"a note of another space", func(k *taskWire) { k.Note = ref(noteAway.ID) }},
		{"a project of another space", func(k *taskWire) { k.Project = ref(projectAway.ID) }},
		{"a project nobody has", func(k *taskWire) { k.Project = ref(newUUID()) }},
		{"a parent nobody has", func(k *taskWire) { k.Parent = ref(newUUID()) }},
		{"a parent of another space", func(k *taskWire) { k.Parent = ref(taskAway.ID) }},
		{"a parent that is a subtask", func(k *taskWire) { k.Parent = ref(childHere.ID) }},
	} {
		k := aTask(here, c.name)
		c.change(&k)
		o := f.round(token, roundWire{Tasks: []taskWire{k}}).Outcomes[0]
		if o.Code != "settled" || o.Task == nil || o.Task.Note != nil || o.Task.Project != nil || o.Task.Parent != nil {
			t.Fatalf("%s: the link was kept: %+v", c.name, o.Task)
		}
		if got := taskIn(f.pull(token, 0).Tasks, k.ID); got == nil || got.Note != nil || got.Project != nil || got.Parent != nil {
			t.Fatalf("%s: saved as %+v", c.name, got)
		}
	}

	kept := aTask(here, "Linked")
	kept.Note, kept.Project, kept.Parent = ref(noteHere.ID), ref(projectHere.ID), ref(parentHere.ID)
	if o := f.round(token, roundWire{Tasks: []taskWire{kept}}).Outcomes[0].Task; o == nil || o.Note == nil || *o.Note != noteHere.ID ||
		o.Project == nil || *o.Project != projectHere.ID || o.Parent == nil || *o.Parent != parentHere.ID {
		t.Fatalf("links to what is alive in the space were not kept: %+v", o)
	}

	// The note and the parent arrive with the task: the subtask is listed before its parent and the note.
	note, parent, child := aNote(here, "New", ""), aTask(here, "New parent"), aTask(here, "New child")
	child.Note, child.Parent = ref(note.ID), ref(parent.ID)
	r := f.round(token, roundWire{Notes: []noteWire{note}, Tasks: []taskWire{child, parent}})
	if o := r.Outcomes[1].Task; r.Outcomes[1].ID != child.ID || o == nil || o.Note == nil || *o.Note != note.ID || o.Parent == nil || *o.Parent != parent.ID {
		t.Fatalf("links to what arrives in the same request: %+v %+v", r.Outcomes[1], o)
	}
	if r.Outcomes[2].ID != parent.ID || r.Outcomes[2].Code != "settled" {
		t.Fatalf("the outcomes are not in the order of the request: %+v", r.Outcomes)
	}
}

// What a task points at goes, and the task stays.
//
// A note with two tasks; a task with two subtasks; a project with a task.
//   - The note is deleted: its tasks stay, with note_id null, a NEW revision each, and the SAME updated_at and
//     updated_by; another device receives them.
//   - The parent is deleted: its subtasks stay, as tasks of their own.
//   - The project is deleted: its task stays in the space without a project.
//   - A task's own deletion in the same request as its note's: the task is deleted, not repaired.
func TestTaskStaysWhenWhatItPointsAtGoes(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	token := a.AccessToken
	other := f.device("owner")
	space := f.space(token, "Tasks").ID
	note := aNote(space, "Note", "")
	project := projectWire{ID: newUUID(), Space: space, Name: "Project", At: past(time.Minute)}
	ofNote1, ofNote2 := aTask(space, "Of the note 1"), aTask(space, "Of the note 2")
	ofNote1.Note, ofNote2.Note = ref(note.ID), ref(note.ID)
	parent, sub1, sub2 := aTask(space, "Parent"), aTask(space, "Sub 1"), aTask(space, "Sub 2")
	sub1.Parent, sub2.Parent = ref(parent.ID), ref(parent.ID)
	ofProject := aTask(space, "Of the project")
	ofProject.Project = ref(project.ID)
	r := f.round(token, roundWire{Projects: []projectWire{project}, Notes: []noteWire{note}, Tasks: []taskWire{ofNote1, ofNote2, parent, sub1, sub2, ofProject}})
	before := map[string]*taskWire{}
	revision := map[string]int64{}
	for _, o := range r.Outcomes {
		if o.Task != nil {
			before[o.ID] = o.Task
		}
		if o.Note != nil {
			revision[o.ID] = o.Note.Revision
		}
		if o.Project != nil {
			revision[o.ID] = o.Project.Revision
		}
	}
	for _, step := range []struct {
		name    string
		gone    goneWire
		repairs []string
		check   func(*taskWire) bool
	}{
		{"the note", goneWire{Kind: "note", ID: note.ID, Base: revision[note.ID]}, []string{ofNote1.ID, ofNote2.ID}, func(k *taskWire) bool { return k.Note == nil }},
		{"the parent", goneWire{Kind: "task", ID: parent.ID, Base: before[parent.ID].Revision}, []string{sub1.ID, sub2.ID}, func(k *taskWire) bool { return k.Parent == nil }},
		{"the project", goneWire{Kind: "project", ID: project.ID, Base: revision[project.ID]}, []string{ofProject.ID}, func(k *taskWire) bool { return k.Project == nil }},
	} {
		cursor := f.pull(other, 0).Next
		step.gone.At = time.Now().UTC()
		f.round(token, roundWire{Deleted: []goneWire{step.gone}})
		got := f.pull(other, cursor).Tasks
		if len(got) != len(step.repairs) {
			t.Fatalf("%s went, the other device received %+v", step.name, got)
		}
		for _, id := range step.repairs {
			k, was := taskIn(got, id), before[id]
			if k == nil || !step.check(k) || k.Revision <= was.Revision || !k.At.Equal(was.At) || k.UpdatedBy == nil || *k.UpdatedBy != *was.UpdatedBy || !sameJSON(k.Data, was.Data) {
				t.Fatalf("%s went, a task that pointed at it: %+v, was %+v", step.name, k, was)
			}
		}
	}

	// A task deleted with its note in one request is deleted from the revision its device had. Its deletion is
	// older than the task's last change: it wins only because its base is the task's revision, which a repair made
	// before it would have moved.
	note2, task := aNote(space, "Note 2", ""), aTask(space, "Of note 2")
	task.Note = ref(note2.ID)
	r = f.round(token, roundWire{Notes: []noteWire{note2}, Tasks: []taskWire{task}})
	cursor := f.pull(other, 0).Next
	gone := f.round(token, roundWire{Deleted: []goneWire{
		{Kind: "note", ID: note2.ID, At: time.Now().UTC(), Base: r.Outcomes[0].Note.Revision},
		{Kind: "task", ID: task.ID, At: task.At.Add(-time.Second), Base: r.Outcomes[1].Task.Revision},
	}})
	if o := gone.Outcomes[1]; o.Task != nil || o.Deleted == nil || o.Deleted.Kind != "task" {
		t.Fatalf("the task deleted with its note: %+v", o)
	}
	round := f.pull(other, cursor)
	if taskIn(round.Tasks, task.ID) != nil || len(round.Deleted) != 2 {
		t.Fatalf("the other device after the note and its task went: %+v %+v", round.Tasks, round.Deleted)
	}
}

// Three levels become two, the same way whatever the order.
//
// P, T and C are tasks; C is a subtask of T.
//   - T is made a subtask of P: T keeps P as parent and C loses T (the deepest link goes). C has a new revision.
//   - The other order: T is a subtask of P first, then C is sent as a subtask of T: C is saved with no parent.
//   - Two tasks sent as each other's parent in one request: both are saved with no parent.
func TestThreeLevelsOfTasksBecomeTwo(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	token := a.AccessToken
	space := f.space(token, "Tasks").ID

	p, tk, c := aTask(space, "P"), aTask(space, "T"), aTask(space, "C")
	c.Parent = ref(tk.ID)
	r := f.round(token, roundWire{Tasks: []taskWire{p, tk, c}})
	cBefore := r.Outcomes[2].Task
	if cBefore == nil || cBefore.Parent == nil || *cBefore.Parent != tk.ID {
		t.Fatalf("C is not a subtask of T: %+v", cBefore)
	}
	tk.Parent, tk.Base, tk.At = ref(p.ID), r.Outcomes[1].Task.Revision, past(time.Second)
	if o := f.round(token, roundWire{Tasks: []taskWire{tk}}).Outcomes[0].Task; o.Parent == nil || *o.Parent != p.ID {
		t.Fatalf("T did not become a subtask of P: %+v", o)
	}
	got := taskIn(f.pull(token, 0).Tasks, c.ID)
	if got == nil || got.Parent != nil || got.Revision <= cBefore.Revision || !got.At.Equal(cBefore.At) {
		t.Fatalf("C after T became a subtask: %+v, was %+v", got, cBefore)
	}

	p2, t2, c2 := aTask(space, "P2"), aTask(space, "T2"), aTask(space, "C2")
	t2.Parent = ref(p2.ID)
	f.round(token, roundWire{Tasks: []taskWire{p2, t2}})
	c2.Parent = ref(t2.ID)
	if o := f.round(token, roundWire{Tasks: []taskWire{c2}}).Outcomes[0].Task; o.Parent != nil {
		t.Fatalf("C2 became a subtask of a subtask: %+v", o)
	}
	if got := taskIn(f.pull(token, 0).Tasks, t2.ID); got == nil || got.Parent == nil || *got.Parent != p2.ID {
		t.Fatalf("T2 lost its parent: %+v", got)
	}

	x, y := aTask(space, "X"), aTask(space, "Y")
	x.Parent, y.Parent = ref(y.ID), ref(x.ID)
	for _, o := range f.round(token, roundWire{Tasks: []taskWire{x, y}}).Outcomes {
		if o.Code != "settled" || o.Task == nil || o.Task.Parent != nil {
			t.Fatalf("two tasks that are each other's parent: %+v", o.Task)
		}
	}
}

// Links don't cross spaces.
//
// Spaces A and B of one account. In A: a note with a task, and a task with a subtask.
//   - The note moves to B alone: its task stays in A with note_id null.
//   - The note and its task move to B in one request: the link is kept.
//   - The parent moves to B alone: its subtask stays in A with no parent.
//   - A project moves to B: its tasks and notes go with it (TestProjectMovingTakesItsNotes), and a task that went
//     keeps its note only if the note went too.
func TestTaskLinksDontCrossSpaces(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	token := a.AccessToken
	spaceA, spaceB := f.space(token, "A").ID, f.space(token, "B").ID
	note, ofNote := aNote(spaceA, "Note", ""), aTask(spaceA, "Of the note")
	ofNote.Note = ref(note.ID)
	note2, ofNote2 := aNote(spaceA, "Note 2", ""), aTask(spaceA, "Of note 2")
	ofNote2.Note = ref(note2.ID)
	parent, sub := aTask(spaceA, "Parent"), aTask(spaceA, "Sub")
	sub.Parent = ref(parent.ID)
	r := f.round(token, roundWire{Notes: []noteWire{note, note2}, Tasks: []taskWire{ofNote, ofNote2, parent, sub}})
	rev := map[string]int64{}
	for _, o := range r.Outcomes {
		if o.Note != nil {
			rev[o.ID] = o.Note.Revision
		}
		if o.Task != nil {
			rev[o.ID] = o.Task.Revision
		}
	}
	tasks := func() []taskWire { return f.pull(token, 0).Tasks }

	// The note alone.
	move := note
	move.Text, move.Space, move.Base, move.At = nil, spaceB, rev[note.ID], past(time.Second)
	f.round(token, roundWire{Notes: []noteWire{move}})
	if k := taskIn(tasks(), ofNote.ID); k == nil || k.Space != spaceA || k.Note != nil {
		t.Fatalf("the task of a note that moved alone: %+v", k)
	}

	// The note and its task together.
	move2 := note2
	move2.Text, move2.Space, move2.Base, move2.At = nil, spaceB, rev[note2.ID], past(time.Second)
	with := ofNote2
	with.Space, with.Base, with.At = spaceB, rev[ofNote2.ID], past(time.Second)
	f.round(token, roundWire{Notes: []noteWire{move2}, Tasks: []taskWire{with}})
	if k := taskIn(tasks(), ofNote2.ID); k == nil || k.Space != spaceB || k.Note == nil || *k.Note != note2.ID {
		t.Fatalf("a task that moved with its note: %+v", k)
	}

	// The parent alone.
	moveParent := parent
	moveParent.Space, moveParent.Base, moveParent.At = spaceB, rev[parent.ID], past(time.Second)
	f.round(token, roundWire{Tasks: []taskWire{moveParent}})
	if k := taskIn(tasks(), sub.ID); k == nil || k.Space != spaceA || k.Parent != nil {
		t.Fatalf("the subtask of a parent that moved alone: %+v", k)
	}

	// A project, with a note and two tasks in it: one of the note in it, one of a note outside it.
	project := projectWire{ID: newUUID(), Space: spaceA, Name: "Project", At: past(time.Minute)}
	inside, outside := aNote(spaceA, "Inside", ""), aNote(spaceA, "Outside", "")
	inside.Project = ref(project.ID)
	follows, stays := aTask(spaceA, "Of the note inside"), aTask(spaceA, "Of the note outside")
	follows.Project, follows.Note = ref(project.ID), ref(inside.ID)
	stays.Project, stays.Note = ref(project.ID), ref(outside.ID)
	r = f.round(token, roundWire{Projects: []projectWire{project}, Notes: []noteWire{inside, outside}, Tasks: []taskWire{follows, stays}})
	project.Space, project.Base, project.At = spaceB, r.Outcomes[0].Project.Revision, past(time.Second)
	f.round(token, roundWire{Projects: []projectWire{project}})
	all := tasks()
	if k := taskIn(all, follows.ID); k == nil || k.Space != spaceB || k.Project == nil || *k.Project != project.ID || k.Note == nil || *k.Note != inside.ID {
		t.Fatalf("a task that went with its project and its note: %+v", k)
	}
	if k := taskIn(all, stays.ID); k == nil || k.Space != spaceB || k.Project == nil || k.Note != nil {
		t.Fatalf("a task that went with its project, without its note: %+v", k)
	}
	for _, n := range f.pull(token, 0).Notes {
		if (n.ID == inside.ID && n.Space != spaceB) || (n.ID == outside.ID && n.Space != spaceA) {
			t.Fatalf("the notes after the project moved: %+v", n)
		}
	}
}

// A round sends parents first.
//
// PageRecords = 1. A project, a note in it, a task of the note, a subtask of the task. Then, in this order, the
// subtask is edited, then the task, then the note, then the project: revisions grow from child to parent.
//   - The pages arrive as project, note, task, subtask: by stage, not by revision.
//   - With a second note deleted before the round, its deletion is the last page.
//   - A subtask created during the round, after the tasks' stage went by, together with its new parent: the round
//     may deliver the subtask without its parent; then the subtask's revision is past `until`, which is how a
//     device knows to wait for the next round, where the parent comes first.
func TestRoundSendsParentsFirst(t *testing.T) {
	f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.PageRecords = 1 })
	_, a := f.account("owner")
	token := a.AccessToken
	writer := f.device("owner")
	space := f.space(token, "Tasks").ID
	doomed := aNote(space, "Doomed", "")
	start := f.round(token, roundWire{Notes: []noteWire{doomed}})
	since := start.Next
	project := projectWire{ID: newUUID(), Space: space, Name: "Project", At: past(time.Hour)}
	note := aNote(space, "Note", "")
	note.Project = ref(project.ID)
	task, sub := aTask(space, "Task"), aTask(space, "Sub")
	task.Note, sub.Parent = ref(note.ID), ref(task.ID)
	r := f.round(token, roundWire{Since: since, Projects: []projectWire{project}, Notes: []noteWire{note}, Tasks: []taskWire{task, sub}})
	// From child to parent.
	sub.Base, sub.At, sub.Data = r.Outcomes[3].Task.Revision, past(4*time.Second), object(map[string]any{"title": "Sub, edited"})
	f.round(token, roundWire{Tasks: []taskWire{sub}})
	task.Base, task.At, task.Data = r.Outcomes[2].Task.Revision, past(3*time.Second), object(map[string]any{"title": "Task, edited"})
	f.round(token, roundWire{Tasks: []taskWire{task}})
	note.Text, note.Base, note.At = nil, r.Outcomes[1].Note.Revision, past(2*time.Second)
	note.Data = object(map[string]any{"type": "note", "pinned": true})
	f.round(token, roundWire{Notes: []noteWire{note}})
	project.Name, project.Base, project.At = "Renamed", r.Outcomes[0].Project.Revision, past(time.Second)
	f.round(token, roundWire{Projects: []projectWire{project}})
	f.round(token, roundWire{Deleted: []goneWire{{Kind: "note", ID: doomed.ID, At: time.Now().UTC(), Base: start.Outcomes[0].Note.Revision}}})

	var order []string
	var late taskWire
	page := f.round(token, roundWire{Since: since})
	until := page.Until
	for i := 0; ; i++ {
		for _, p := range page.Projects {
			order = append(order, "project "+p.Name)
		}
		for _, n := range page.Notes {
			order = append(order, "note "+n.ID[:4])
		}
		for _, k := range page.Tasks {
			if k.ID == late.ID {
				order = append(order, "late subtask")
				if k.Revision <= until {
					t.Fatalf("a subtask delivered without its parent has revision %d, not past until %d", k.Revision, until)
				}
				continue
			}
			if k.Parent != nil && *k.Parent != task.ID {
				t.Fatalf("an unexpected subtask: %+v", k)
			}
			if k.Parent == nil {
				order = append(order, "task")
			} else {
				order = append(order, "subtask")
			}
		}
		for _, d := range page.Deleted {
			order = append(order, "deleted "+d.ID[:4])
		}
		if len(page.Projects)+len(page.Notes)+len(page.Tasks)+len(page.Deleted) != 1 {
			t.Fatalf("page %d holds more than one record: %+v", i, page)
		}
		if !page.More {
			break
		}
		if i == 2 {
			// The tasks' stage has gone by: a new task and its subtask arrive from another device.
			parent, child := aTask(space, "Late parent"), aTask(space, "Late child")
			child.Parent = ref(parent.ID)
			f.round(writer, roundWire{Tasks: []taskWire{child, parent}})
			late = child
		}
		page = f.round(token, roundWire{Since: since, Page: page.Page})
	}
	want := "project Renamed,note " + note.ID[:4] + ",task,subtask,late subtask,deleted " + doomed.ID[:4]
	if strings.Join(order, ",") != want {
		t.Fatalf("the round sent %v, want %v", order, want)
	}
	// The next round brings the late parent before its subtask.
	next := f.pull(token, page.Next).Tasks
	if len(next) != 2 || next[0].Parent != nil || next[1].ID != late.ID || *next[1].Parent != next[0].ID {
		t.Fatalf("the next round: %+v", next)
	}
}

// A space that is deleted takes its tasks, except what the same request moved out.
//
// As TestDeletedSpaceTakesItsNotes, with a task and its subtask: moving only the parent out leaves the subtask to
// be deleted with the space, and the parent alive elsewhere. The parent's move is sent with a change that loses (a
// stale base, an older time): it leaves the space all the same, as it is on the server.
func TestDeletedSpaceTakesItsTasks(t *testing.T) {
	f := newFixture(t)
	_, a := f.account("owner")
	token := a.AccessToken
	doomed, kept := f.space(token, "Doomed").ID, f.space(token, "Kept").ID
	alone, parent, sub := aTask(doomed, "Alone"), aTask(doomed, "Parent"), aTask(doomed, "Sub")
	sub.Parent = ref(parent.ID)
	r := f.round(token, roundWire{Tasks: []taskWire{alone, parent, sub}})
	move := parent
	move.Space, move.Base, move.At = kept, r.Outcomes[1].Task.Revision-1, past(time.Hour)
	move.Data = object(map[string]any{"schema": 1, "title": "A change that loses"})
	f.round(token, roundWire{Since: r.Next, Tasks: []taskWire{move}, DeletedSpaces: []tombstoneJSON{{ID: doomed, DeletedAt: time.Now().UTC()}}})
	round := f.pull(token, r.Next)
	gone := map[string]bool{}
	for _, d := range round.Deleted {
		if d.Kind != "task" || d.Space != doomed {
			t.Fatalf("a deletion of the space's tasks: %+v", d)
		}
		gone[d.ID] = true
	}
	if len(gone) != 2 || !gone[alone.ID] || !gone[sub.ID] {
		t.Fatalf("the deleted space's tasks: %+v", round.Deleted)
	}
	if len(round.Tasks) != 1 || round.Tasks[0].ID != parent.ID || round.Tasks[0].Space != kept || round.Tasks[0].Parent != nil || !sameJSON(round.Tasks[0].Data, parent.Data) {
		t.Fatalf("the task moved out: %+v", round.Tasks)
	}
	again := alone
	again.Space = kept
	if o := f.round(token, roundWire{Tasks: []taskWire{again}}).Outcomes[0]; o.Code != "id_taken" {
		t.Fatalf("a task of a space that is gone, sent again: %+v", o)
	}
	again.ID = newUUID()
	if o := f.round(token, roundWire{Tasks: []taskWire{again}}).Outcomes[0]; o.Code != "settled" {
		t.Fatalf("with a new ID: %+v", o)
	}
}

// Tasks are of the space, and who a task is for is the members' business.
//
// A shared space. The owner creates a task with data.who = the member's membership ID.
//   - The member receives it with who unchanged; it completes it; the owner receives the completion with
//     updated_by = the member's membership.
//   - The member leaves the space: the task's data, who included, is untouched (the server never reads who), and
//     its updated_by is null.
func TestTasksBelongToTheSpace(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	memberM := f.membershipOf(member, space)
	k := aTask(space, "For the member")
	k.Data = object(map[string]any{"schema": 1, "title": "For the member", "done": false, "who": memberM})
	f.round(owner, roundWire{Tasks: []taskWire{k}})
	got := f.pull(member, 0).Tasks
	if len(got) != 1 || !sameJSON(got[0].Data, k.Data) {
		t.Fatalf("the member's copy: %+v", got)
	}
	done := k
	done.Base, done.At = got[0].Revision, past(time.Second)
	done.Data = object(map[string]any{"schema": 1, "title": "For the member", "done": true, "who": memberM})
	if o := f.round(member, roundWire{Tasks: []taskWire{done}}).Outcomes[0]; o.Code != "settled" || o.Task == nil || !sameJSON(o.Task.Data, done.Data) {
		t.Fatalf("the member's completion: %+v", o)
	}
	seen := f.pull(owner, 0).Tasks
	if len(seen) != 1 || !sameJSON(seen[0].Data, done.Data) || seen[0].UpdatedBy == nil || *seen[0].UpdatedBy != memberM {
		t.Fatalf("the owner's copy: %+v", seen)
	}
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+memberM, nil, member, 204)
	left := f.pull(owner, 0).Tasks
	if len(left) != 1 || !sameJSON(left[0].Data, done.Data) || left[0].UpdatedBy != nil {
		t.Fatalf("after the member left: %+v", left)
	}
}

// taskIn is the task with that ID among those received, or nil.
func taskIn(tasks []taskWire, id string) *taskWire {
	for i := range tasks {
		if tasks[i].ID == id {
			return &tasks[i]
		}
	}
	return nil
}
