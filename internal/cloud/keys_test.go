package cloud

import (
	"encoding/json"
	"reflect"
	"testing"
	"time"
)

// The rules of API keys that need no database: what a grant may say, what a key may do with it, and what the API
// of keys reads and writes inside data, the way the app does (docs/DATA.md).

func day(s string) time.Time {
	t, ok := ParseDay(s)
	if !ok {
		panic("not a day: " + s)
	}
	return t
}

// The grants of a key, one row per rule of GrantsFault.
func TestGrantsFault(t *testing.T) {
	space, other := "11111111-1111-1111-1111-111111111111", "22222222-2222-2222-2222-222222222222"
	grant := func(id string, actions map[Kind][]KeyAction) KeyGrant { return KeyGrant{SpaceID: id, Actions: actions} }
	many := make([]KeyGrant, MaxKeyGrants+1)
	for i := range many {
		many[i] = grant(string(rune('a'+i%26))+string(rune(i)), map[Kind][]KeyAction{KindNote: {KeyRead}})
	}
	cases := []struct {
		name   string
		grants []KeyGrant
		want   string
	}{
		{"no grants", nil, ""},
		{"read and write", []KeyGrant{grant(space, map[Kind][]KeyAction{KindTask: {KeyRead, KeyComplete, KeyReschedule}, KindNote: {KeyCreate}})}, ""},
		{"create without read", []KeyGrant{grant(space, map[Kind][]KeyAction{KindNote: {KeyCreate}})}, ""},
		{"two spaces", []KeyGrant{grant(space, map[Kind][]KeyAction{KindNote: {KeyRead}}), grant(other, map[Kind][]KeyAction{KindProject: {KeyRead}})}, ""},
		{"too many", many, "grants"},
		{"a space twice", []KeyGrant{grant(space, map[Kind][]KeyAction{KindNote: {KeyRead}}), grant(space, map[Kind][]KeyAction{KindTask: {KeyRead}})}, "grants"},
		{"nothing granted", []KeyGrant{grant(space, map[Kind][]KeyAction{KindNote: {}})}, "grants"},
		{"unknown kind", []KeyGrant{grant(space, map[Kind][]KeyAction{"space": {KeyRead}})}, "actions"},
		{"action of another kind", []KeyGrant{grant(space, map[Kind][]KeyAction{KindNote: {KeyRead, KeyComplete}})}, "actions"},
		{"unknown action", []KeyGrant{grant(space, map[Kind][]KeyAction{KindTask: {KeyRead, "archive"}})}, "actions"},
		{"twice", []KeyGrant{grant(space, map[Kind][]KeyAction{KindTask: {KeyRead, KeyRead}})}, "actions"},
		{"change without read", []KeyGrant{grant(space, map[Kind][]KeyAction{KindTask: {KeyComplete}})}, "actions"},
		{"delete without read", []KeyGrant{grant(space, map[Kind][]KeyAction{KindProject: {KeyDelete}})}, "actions"},
	}
	for _, c := range cases {
		if got := GrantsFault(c.grants); got != c.want {
			t.Errorf("%s: GrantsFault = %q, want %q", c.name, got, c.want)
		}
	}
	got := KeyGrant{SpaceID: space, Actions: map[Kind][]KeyAction{KindTask: {KeyDelete, KeyRead}, KindNote: {}}}.Canonical()
	if want := (KeyGrant{SpaceID: space, Actions: map[Kind][]KeyAction{KindTask: {KeyRead, KeyDelete}}}); !reflect.DeepEqual(got, want) {
		t.Errorf("Canonical = %+v, want %+v", got, want)
	}
}

// What a key may do: a space it does not reach is missing, an action it lacks is forbidden, and the role of the
// account still decides.
func TestKeyAccess(t *testing.T) {
	space, other := "s1", "s2"
	k := KeyAccess{Spaces: map[string]KeySpace{
		space: {Role: RoleMember, Grant: KeyGrant{SpaceID: space, Actions: map[Kind][]KeyAction{KindTask: {KeyRead, KeyComplete}}}},
		other: {Role: "viewer", Grant: KeyGrant{SpaceID: other, Actions: map[Kind][]KeyAction{KindTask: {KeyRead}}}},
	}}
	for _, c := range []struct {
		space string
		kind  Kind
		a     KeyAction
		want  error
	}{
		{space, KindTask, KeyRead, nil},
		{space, KindTask, KeyComplete, nil},
		{space, KindTask, KeyDelete, ErrForbidden},
		{space, KindNote, KeyRead, ErrForbidden},
		{"s3", KindTask, KeyRead, ErrNotFound},
		{other, KindTask, KeyRead, ErrForbidden}, // a role that may not touch content
	} {
		if got := k.Check(c.space, c.kind, c.a); got != c.want {
			t.Errorf("Check(%s, %s, %s) = %v, want %v", c.space, c.kind, c.a, got, c.want)
		}
	}
	if !k.Sees(space, KindTask) || k.Sees(space, KindNote) || k.Sees(other, KindTask) {
		t.Error("Sees is not Allows(read)")
	}
}

// Recurrence.Next as the app's, one row per case.
func TestRecurrenceNext(t *testing.T) {
	cases := []struct {
		name                 string
		r                    Recurrence
		scheduled, completed string
		want                 string
	}{
		{"daily, on time", Recurrence{Unit: RepeatDay, Interval: 1}, "2026-11-18", "2026-11-18", "2026-11-19"},
		{"daily, late: missed days are skipped", Recurrence{Unit: RepeatDay, Interval: 1}, "2026-11-10", "2026-11-18", "2026-11-19"},
		{"daily, early", Recurrence{Unit: RepeatDay, Interval: 1}, "2026-11-18", "2026-11-15", "2026-11-19"},
		{"every 3 days, late, on its grid", Recurrence{Unit: RepeatDay, Interval: 3}, "2026-11-10", "2026-11-18", "2026-11-19"},
		{"every 3 days after completion", Recurrence{Unit: RepeatDay, Interval: 3, FromCompletion: true}, "2026-11-10", "2026-11-18", "2026-11-21"},
		{"every 2 weeks", Recurrence{Unit: RepeatWeek, Interval: 2}, "2026-11-16", "2026-11-18", "2026-11-30"},
		{"monthly on the 31st, into February", Recurrence{Unit: RepeatMonth, Interval: 1, AnchorDay: 31}, "2026-01-31", "2026-01-31", "2026-02-28"},
		{"monthly on the 31st, back to March", Recurrence{Unit: RepeatMonth, Interval: 1, AnchorDay: 31}, "2026-02-28", "2026-02-28", "2026-03-31"},
		{"monthly without anchor, from its day", Recurrence{Unit: RepeatMonth, Interval: 1}, "2026-11-18", "2026-11-10", "2026-12-18"},
		{"every 2 months, late", Recurrence{Unit: RepeatMonth, Interval: 2, AnchorDay: 5}, "2026-01-05", "2026-06-20", "2026-07-05"},
		{"yearly on February 29", Recurrence{Unit: RepeatYear, Interval: 1, AnchorDay: 29}, "2028-02-29", "2028-02-29", "2029-02-28"},
		{"weekdays, on a Friday", Recurrence{Unit: RepeatWeekday, Interval: 1}, "2026-11-20", "2026-11-20", "2026-11-23"},
		{"weekdays, early", Recurrence{Unit: RepeatWeekday, Interval: 1}, "2026-11-19", "2026-11-16", "2026-11-20"},
	}
	for _, c := range cases {
		if got := FormatDay(c.r.Next(day(c.scheduled), day(c.completed))); got != c.want {
			t.Errorf("%s: Next = %s, want %s", c.name, got, c.want)
		}
	}
	if got := FormatDay((Recurrence{Unit: RepeatWeekday, Interval: 1}).First(day("2026-11-21"))); got != "2026-11-23" {
		t.Errorf("First on a Saturday = %s, want the Monday", got)
	}
	for _, r := range []Recurrence{{Unit: "Hour", Interval: 1}, {Unit: RepeatDay}, {Unit: RepeatDay, Interval: 1000}, {Unit: RepeatWeekday, Interval: 2}, {Unit: RepeatMonth, Interval: 1, AnchorDay: 32}} {
		if r.Valid() {
			t.Errorf("%+v is valid", r)
		}
	}
}

// A habit counts completions, and its run goes on only from the occurrence just before, completed on time.
func TestHabitCompleted(t *testing.T) {
	daily := Recurrence{Unit: RepeatDay, Interval: 1}
	h := Habit{Total: 3, Streak: 2, Best: 5, LastCompleted: day("2026-11-17"), LastScheduled: day("2026-11-17")}
	if got, want := h.Completed(daily, day("2026-11-18"), day("2026-11-18")), (Habit{Total: 4, Streak: 3, Best: 5, LastCompleted: day("2026-11-18"), LastScheduled: day("2026-11-18")}); got != want {
		t.Errorf("on time: %+v, want %+v", got, want)
	}
	if got := h.Completed(daily, day("2026-11-18"), day("2026-11-19")); got.Streak != 1 || got.Total != 4 || got.Best != 5 {
		t.Errorf("late: %+v, want the run to start again", got)
	}
	if got := (Habit{}).Completed(daily, day("2026-11-18"), day("2026-11-18")); got.Streak != 1 || got.Total != 1 || got.Best != 1 {
		t.Errorf("first: %+v", got)
	}
}

func read(t *testing.T, data []byte) map[string]any {
	t.Helper()
	var m map[string]any
	if err := json.Unmarshal(data, &m); err != nil {
		t.Fatalf("%s: %v", data, err)
	}
	return m
}

// Completing a task does what the app does: a plain task is done; a recurring one comes back on its next date, with
// its habit counted and its relative reminders only; what the server does not know stays.
func TestCompleteTask(t *testing.T) {
	today := day("2026-11-18")
	plain := []byte(`{"schema":1,"title":"Call","done":false,"started":true,"future":{"x":1}}`)
	out, changed, recurring, _ := CompleteTask(plain, today)
	m := read(t, out)
	if !changed || recurring || m["done"] != true || m["started"] != false || m["title"] != "Call" || m["future"] == nil {
		t.Errorf("plain: changed=%v recurring=%v %s", changed, recurring, out)
	}
	if again, changed, _, _ := CompleteTask(out, today); changed || string(again) != string(out) {
		t.Errorf("done again changed it: %s", again)
	}

	habit := []byte(`{"schema":1,"title":"Run","due":"2026-11-18","done":false,"started":true,"reminders":["before 30","at 2026-11-18T07:00"],
"recurrence":{"unit":"Day","interval":2,"fromCompletion":false,"anchorDay":null},"habit":{"total":1,"streak":1,"best":1,"lastCompleted":"2026-11-16","lastScheduled":"2026-11-16"}}`)
	out, changed, recurring, shift := CompleteTask(habit, today)
	v := ReadTask(out)
	if !changed || !recurring || shift != 2 || v.Done || v.Started || FormatDay(v.Due) != "2026-11-20" {
		t.Errorf("recurring: changed=%v recurring=%v shift=%d %s", changed, recurring, shift, out)
	}
	if v.Habit.Total != 2 || v.Habit.Streak != 2 || !v.Habit.LastCompleted.Equal(today) || !v.Habit.LastScheduled.Equal(today) {
		t.Errorf("habit: %+v", v.Habit)
	}
	if !reflect.DeepEqual(v.Reminders, []string{"before 30"}) || v.Recurrence == nil || v.Recurrence.AnchorDay != 20 {
		t.Errorf("reminders %v, recurrence %+v", v.Reminders, v.Recurrence)
	}

	undated := []byte(`{"title":"Stretch","recurrence":{"unit":"Week","interval":1}}`)
	if out, _, _, shift := CompleteTask(undated, today); FormatDay(ReadTask(out).Due) != "2026-11-25" || shift != 7 {
		t.Errorf("recurring without due: %s shift %d", out, shift)
	}
	// A rule the app does not read leaves the task not recurring: it is done.
	unknown := []byte(`{"title":"X","recurrence":{"unit":"Hour","interval":1}}`)
	if out, _, recurring, _ := CompleteTask(unknown, today); recurring || !ReadTask(out).Done {
		t.Errorf("unknown rule: %s", out)
	}

	child := []byte(`{"title":"Shoes","due":"2026-11-18","done":true,"started":true,"reminders":["at 2026-11-18T07:00","before 5"]}`)
	if v := ReadTask(FollowParent(child, 2)); v.Done || v.Started || FormatDay(v.Due) != "2026-11-20" || !reflect.DeepEqual(v.Reminders, []string{"before 5"}) {
		t.Errorf("subtask: %+v", v)
	}
	if out, changed := ReopenTask([]byte(`{"done":true,"x":2}`)); !changed || ReadTask(out).Done || read(t, out)["x"] == nil {
		t.Errorf("reopen: %s", out)
	}
}

// A change writes only the fields it names, in the app's shapes, and does what the app does when a task is saved.
func TestChangeTask(t *testing.T) {
	today := day("2026-11-18")
	data := []byte(`{"schema":1,"title":"Old","due":"2026-11-18","time":"9:00 AM","started":true,"prio":2,"source":"from a note","future":true}`)
	out := ChangeTask(data, TaskChange{Title: Value("New"), Due: Value(day("2026-11-20")), Time: Value("17:30"), Tags: Value([]string{"home"})}, today)
	m := read(t, out)
	if m["title"] != "New" || m["due"] != "2026-11-20" || m["time"] != "5:30 PM" || m["prio"] != float64(2) || m["source"] != "from a note" || m["future"] != true {
		t.Errorf("fields: %s", out)
	}
	if m["started"] != false {
		t.Errorf("a task started by hand and moved later is to do again: %s", out)
	}
	if v := ReadTask(ChangeTask(data, TaskChange{Due: Value(day("2026-11-20")), Started: Value(true)}, today)); !v.Started {
		t.Error("the same change starts it: it stays started")
	}
	if v := ReadTask(ChangeTask(data, TaskChange{Due: Value(day("2026-11-17"))}, today)); !v.Started {
		t.Error("moved earlier: it stays started")
	}
	cleared := read(t, ChangeTask(data, TaskChange{Due: Cleared[time.Time](), DurationMinutes: Cleared[int](), Time: Value("")}, today))
	if cleared["due"] != nil || cleared["durationMinutes"] != nil || cleared["time"] != "" {
		t.Errorf("cleared: %v", cleared)
	}

	// A recurring task has a day and an anchor; a new day moves the anchor.
	recurring := ChangeTask([]byte(`{"title":"Pay"}`), TaskChange{Recurrence: Value(Recurrence{Unit: RepeatMonth, Interval: 1})}, day("2026-11-30"))
	if v := ReadTask(recurring); FormatDay(v.Due) != "2026-11-30" || v.Recurrence.AnchorDay != 30 {
		t.Errorf("recurring: %s", recurring)
	}
	if v := ReadTask(ChangeTask(recurring, TaskChange{Due: Value(day("2026-12-05"))}, today)); v.Recurrence.AnchorDay != 5 {
		t.Errorf("rescheduled recurring: anchor %d", v.Recurrence.AnchorDay)
	}
	if v := ReadTask(ChangeTask(recurring, TaskChange{Recurrence: Cleared[Recurrence]()}, today)); v.Recurrence != nil {
		t.Error("recurrence not cleared")
	}

	n := ReadTask(NewTaskData(TaskChange{Title: Value("Buy milk"), Prio: Value(1)}, today))
	if n.Title != "Buy milk" || n.Prio != 1 || n.Done || n.Recurrence != nil || len(n.Tags) != 0 {
		t.Errorf("new: %+v", n)
	}
	if Clock("5:30 PM") != "17:30" || Clock("12:00 AM") != "00:00" || Clock("noon") != "noon" {
		t.Error("Clock")
	}
	for _, bad := range []string{"5:30", "24:00", "17:5", "17:05:00"} {
		if _, ok := AppClock(bad); ok {
			t.Errorf("AppClock(%q) accepted", bad)
		}
	}
}

// What each field of a change needs, and what makes it unusable.
func TestTaskChangeNeedsAndFault(t *testing.T) {
	for _, c := range []struct {
		change TaskChange
		want   []KeyAction
	}{
		{TaskChange{Title: Value("x")}, []KeyAction{KeyEdit}},
		{TaskChange{Done: Value(true)}, []KeyAction{KeyComplete}},
		{TaskChange{Due: Value(day("2026-11-18")), DeadlineTime: Value("10:00")}, []KeyAction{KeyReschedule}},
		{TaskChange{NoteID: Cleared[string](), Done: Value(false), Deadline: Value(day("2026-11-18"))}, []KeyAction{KeyEdit, KeyComplete, KeyReschedule}},
		{TaskChange{}, nil},
	} {
		if got := c.change.Needs(); !reflect.DeepEqual(got, c.want) {
			t.Errorf("Needs(%+v) = %v, want %v", c.change, got, c.want)
		}
	}
	long := make([]rune, 501)
	for i := range long {
		long[i] = 'a'
	}
	for _, c := range []struct {
		change   TaskChange
		creating bool
		want     string
	}{
		{TaskChange{Title: Value("ok")}, true, ""},
		{TaskChange{}, true, "title"},
		{TaskChange{Title: Value("  ")}, true, "title"},
		{TaskChange{Title: Value("")}, false, ""},
		{TaskChange{Title: Value(string(long))}, false, "title"},
		{TaskChange{Title: Value("a\nb")}, false, "title"},
		{TaskChange{Desc: Value("a\x00")}, false, "desc"},
		{TaskChange{Time: Value("25:00")}, false, "time"},
		{TaskChange{DeadlineTime: Value("9am")}, false, "deadline_time"},
		{TaskChange{Prio: Value(5)}, false, "prio"},
		{TaskChange{DurationMinutes: Value(0)}, false, "duration_minutes"},
		{TaskChange{DurationMinutes: Value(MaxTaskMinutes + 1)}, false, "duration_minutes"},
		{TaskChange{DurationMinutes: Cleared[int]()}, false, ""},
		{TaskChange{Tags: Value([]string{"a", "b", "c", "d"})}, false, "tags"},
		{TaskChange{Tags: Value([]string{"Home", "home"})}, false, "tags"},
		{TaskChange{Tags: Value([]string{""})}, false, "tags"},
		{TaskChange{Who: Value("Anna\n")}, false, "who"},
		{TaskChange{Recurrence: Value(Recurrence{Unit: "Hour", Interval: 1})}, false, "recurrence"},
		{TaskChange{Recurrence: Cleared[Recurrence]()}, false, ""},
	} {
		if got := c.change.Fault(c.creating); got != c.want {
			t.Errorf("Fault(%+v, %v) = %q, want %q", c.change, c.creating, got, c.want)
		}
	}
}

// A note's data, read tolerantly and changed field by field.
func TestNoteData(t *testing.T) {
	v := ReadNote([]byte(`{"type":"poster","pinned":"yes","tags":["a",1,"b"],"created_at":"2026-10-01T08:00:00Z"}`))
	if v.Type != NoteTypeNote || v.Pinned || !reflect.DeepEqual(v.Tags, []string{"a", "b"}) || !v.CreatedAt.Equal(time.Date(2026, 10, 1, 8, 0, 0, 0, time.UTC)) {
		t.Errorf("read: %+v", v)
	}
	at := time.Date(2026, 11, 18, 10, 0, 0, 0, time.UTC)
	created := ReadNote(NewNoteData(NoteChange{Type: NoteTypeList, Pinned: Value(true), Tags: Value([]string{"shop"})}, at))
	if created.Type != NoteTypeList || !created.Pinned || created.Archived || !reflect.DeepEqual(created.Tags, []string{"shop"}) || !created.CreatedAt.Equal(at) {
		t.Errorf("new: %+v", created)
	}
	out := ChangeNote([]byte(`{"type":"note","pinned":true,"future":1}`), NoteChange{Pinned: Value(false), Archived: Value(true)})
	if m := read(t, out); m["pinned"] != false || m["archived"] != true || m["future"] == nil {
		t.Errorf("change: %s", out)
	}
	for _, c := range []struct {
		change   NoteChange
		noteType string
		creating bool
		want     string
	}{
		{NoteChange{Type: "poster"}, "", true, "type"},
		{NoteChange{Type: "poster"}, NoteTypeNote, false, ""},
		{NoteChange{Pinned: Value(true)}, NoteTypeTemplate, false, "pinned"},
		{NoteChange{Archived: Value(true)}, NoteTypeTemplate, false, "archived"},
		{NoteChange{Pinned: Value(false)}, NoteTypeTemplate, false, ""},
		{NoteChange{Tags: Value([]string{"a", "A"})}, NoteTypeNote, false, "tags"},
	} {
		if got := c.change.Fault(c.noteType, c.creating); got != c.want {
			t.Errorf("Fault(%+v, %q) = %q, want %q", c.change, c.noteType, got, c.want)
		}
	}
	if got := (NoteChange{Body: Value("x"), Tags: Value([]string{})}).Needs(); !reflect.DeepEqual(got, []KeyAction{KeyEdit, KeyOrganize}) {
		t.Errorf("Needs = %v", got)
	}
	if PlainLines("a\r\nb\rc\n") != "a\nb\nc\n" {
		t.Error("PlainLines")
	}
}
