package cloud

import (
	"encoding/json"
	"strings"
	"time"
	"unicode/utf8"
)

// What the API of keys reads and writes inside `data` (docs/DATA.md).
//
// The synchronization never looks inside data. A key's request does, because what a key may do is said in those
// terms (complete a task, move its date, pin a note), and because a program acting for the account can't be asked
// to keep the contract among clients by itself. It keeps the rules of DATA.md:
//   - what it does not know it leaves as it is: a change rewrites only the fields it names;
//   - a missing or unknown value reads as its default, never as a refusal;
//   - it writes the fields as the app writes them, and does what the app does when it saves a task
//     (fitTask, updateTask and completeOccurrence in the app's DataEditor), so that a phone receiving the record
//     can't tell a key from another device of the account.

// Opt is a field a change may carry: Set when the change names it, Null when it sets it to none (a date, a link,
// a duration, a recurrence).
type Opt[T any] struct {
	Set, Null bool
	V         T
}

// Value is a field set to v.
func Value[T any](v T) Opt[T] { return Opt[T]{Set: true, V: v} }

// Cleared is a field set to none.
func Cleared[T any]() Opt[T] { return Opt[T]{Set: true, Null: true} }

// ---- days and clocks

// ParseDay reads a day as DATA.md writes it, YYYY-MM-DD, as midnight UTC: days have no zone.
func ParseDay(s string) (time.Time, bool) {
	t, err := time.Parse(time.DateOnly, s)
	return t, err == nil && t.Format(time.DateOnly) == s
}

// FormatDay writes a day as DATA.md does.
func FormatDay(t time.Time) string { return t.Format(time.DateOnly) }

// Today is the day of an instant in UTC: what a key's request counts as today when it does not say.
func Today(now time.Time) time.Time {
	y, m, d := now.UTC().Date()
	return time.Date(y, m, d, 0, 0, 0, 0, time.UTC)
}

func addDays(t time.Time, n int) time.Time { return t.AddDate(0, 0, n) }

// daysBetween is the number of days from one day to another, negative when to is before from.
func daysBetween(from, to time.Time) int { return int(to.Sub(from) / (24 * time.Hour)) }

// The app writes a clock as "5:00 PM" (Locale.ENGLISH, "h:mm a"); the API of keys speaks HH:MM, 24 hours.
const appClock = "3:04 PM"

// AppClock turns "17:05" into the app's "5:05 PM"; ok is false for anything that is not HH:MM. "" stays "": none.
func AppClock(hhmm string) (string, bool) {
	if hhmm == "" {
		return "", true
	}
	t, err := time.Parse("15:04", hhmm)
	if err != nil || t.Format("15:04") != hhmm {
		return "", false
	}
	return t.Format(appClock), true
}

// Clock turns the app's "5:05 PM" into "17:05". What it can't read it gives back as it is.
func Clock(app string) string {
	t, err := time.Parse(appClock, app)
	if err != nil {
		return app
	}
	return t.Format("15:04")
}

// PlainLines ends every line with "\n", the only end a client reading a note knows, as the app does with text that
// comes from elsewhere: "\r\n" and "\r" become "\n".
func PlainLines(s string) string {
	if !strings.ContainsRune(s, '\r') {
		return s
	}
	return strings.ReplaceAll(strings.ReplaceAll(s, "\r\n", "\n"), "\r", "\n")
}

// ---- recurrence and habit (the app's Recurrence.kt)

// The units of a recurrence, as data names them.
const (
	RepeatDay     = "Day"
	RepeatWeek    = "Week"
	RepeatMonth   = "Month"
	RepeatYear    = "Year"
	RepeatWeekday = "Weekday" // Monday to Friday
)

// Recurrence is the rule of a recurring task, as data keeps it.
type Recurrence struct {
	Unit     string
	Interval int
	// FromCompletion: the next date follows the day it was completed, not the day it was due (Todoist's "every!").
	FromCompletion bool
	// AnchorDay keeps the 31st (and February 29) after a shorter month; 0 for none. The app fills it in when the
	// rule is saved.
	AnchorDay int
}

// Valid reports whether the app reads the rule: a known unit, an interval of 1–999 (1 for weekdays), an anchor of
// 1–31 or none. A rule it does not read leaves the task not recurring.
func (r Recurrence) Valid() bool {
	switch r.Unit {
	case RepeatDay, RepeatWeek, RepeatMonth, RepeatYear:
	case RepeatWeekday:
		if r.Interval != 1 {
			return false
		}
	default:
		return false
	}
	return r.Interval >= 1 && r.Interval <= 999 && r.AnchorDay >= 0 && r.AnchorDay <= 31
}

// First is the first day of the rule from today: today, unless the rule only allows weekdays.
func (r Recurrence) First(today time.Time) time.Time {
	if r.Unit == RepeatWeekday {
		return weekdayOnOrAfter(today)
	}
	return today
}

// Next is the day after completed on which the task is due again, scheduled being the day it was due. Missed dates
// are skipped: a fixed schedule lands on its own grid, strictly after the completion.
func (r Recurrence) Next(scheduled, completed time.Time) time.Time {
	if r.Unit == RepeatWeekday {
		later := scheduled
		if completed.After(later) {
			later = completed
		}
		return weekdayOnOrAfter(addDays(later, 1))
	}
	base, anchor := scheduled, scheduled.Day()
	if r.FromCompletion {
		base, anchor = completed, completed.Day()
	} else if r.AnchorDay != 0 {
		anchor = r.AnchorDay
	}
	at := func(n int) time.Time {
		switch r.Unit {
		case RepeatDay:
			return addDays(base, n*r.Interval)
		case RepeatWeek:
			return addDays(base, 7*n*r.Interval)
		case RepeatMonth:
			return monthDay(base.Year(), base.Month()+time.Month(n*r.Interval), anchor)
		default:
			return monthDay(base.Year()+n*r.Interval, base.Month(), anchor)
		}
	}
	var elapsed int
	switch r.Unit {
	case RepeatDay:
		elapsed = daysBetween(base, completed)
	case RepeatWeek:
		elapsed = daysBetween(base, completed) / 7
	case RepeatMonth:
		elapsed = (completed.Year()*12 + int(completed.Month())) - (base.Year()*12 + int(base.Month()))
	default:
		elapsed = completed.Year() - base.Year()
	}
	n := max(1, elapsed/r.Interval)
	next := at(n)
	for !next.After(completed) {
		n++
		next = at(n)
	}
	return next
}

// monthDay is the day of a month, the anchor or the month's last day if it is shorter. A month past 12 counts into
// the next years.
func monthDay(year int, month time.Month, anchor int) time.Time {
	first := time.Date(year, month, 1, 0, 0, 0, 0, time.UTC)
	last := addDays(first.AddDate(0, 1, 0), -1).Day()
	return time.Date(first.Year(), first.Month(), min(anchor, last), 0, 0, 0, 0, time.UTC)
}

func weekdayOnOrAfter(t time.Time) time.Time {
	switch t.Weekday() {
	case time.Saturday:
		return addDays(t, 2)
	case time.Sunday:
		return addDays(t, 1)
	}
	return t
}

// Habit is how a recurring task has been kept: completions, the current and best run, the last completion.
type Habit struct {
	Total, Streak, Best int
	// LastCompleted and LastScheduled are zero for none.
	LastCompleted, LastScheduled time.Time
}

// Completed is the habit after one more completion, on today, of the occurrence due on scheduled. The run goes on
// when the last completion was of the occurrence just before this one, and this one is not late.
func (h Habit) Completed(r Recurrence, scheduled, today time.Time) Habit {
	consecutive := !h.LastScheduled.IsZero() && !h.LastCompleted.IsZero() &&
		r.Next(h.LastScheduled, h.LastCompleted).Equal(scheduled) && !today.After(scheduled)
	streak := 1
	if consecutive {
		streak = h.Streak + 1
	}
	return Habit{Total: h.Total + 1, Streak: streak, Best: max(h.Best, streak), LastCompleted: today, LastScheduled: scheduled}
}

// ---- data as a set of fields

// fields is a data object, field by field, each kept as it came: what a change does not name goes back as it was.
type fields map[string]json.RawMessage

func readFields(data []byte) fields {
	f := fields{}
	if json.Unmarshal(data, &f) != nil || f == nil {
		return fields{}
	}
	return f
}

func (f fields) bytes() []byte {
	b, _ := json.Marshal(map[string]json.RawMessage(f))
	return b
}

func (f fields) set(key string, v any) {
	b, _ := json.Marshal(v)
	f[key] = b
}

// str is a field that is a string, or "".
func (f fields) str(key string) string {
	var s string
	if json.Unmarshal(f[key], &s) != nil {
		return ""
	}
	return s
}

// boolean is a field that is true; anything else is false.
func (f fields) boolean(key string) bool {
	var b bool
	return json.Unmarshal(f[key], &b) == nil && b
}

// integer is a field that is an integer number.
func (f fields) integer(key string) (int, bool) {
	var n int
	if json.Unmarshal(f[key], &n) != nil || string(f[key]) == "null" || len(f[key]) == 0 {
		return 0, false
	}
	return n, true
}

// day is a field that is a day, or zero.
func (f fields) day(key string) time.Time {
	t, _ := ParseDay(f.str(key))
	return t
}

// strs is a field that is a list, with its strings and nothing else.
func (f fields) strs(key string) []string {
	var raw []json.RawMessage
	out := []string{}
	if json.Unmarshal(f[key], &raw) != nil {
		return out
	}
	for _, r := range raw {
		var s string
		if json.Unmarshal(r, &s) == nil && len(r) > 0 && r[0] == '"' {
			out = append(out, s)
		}
	}
	return out
}

// setDay writes a day, or null for zero.
func (f fields) setDay(key string, t time.Time) {
	if t.IsZero() {
		f.set(key, nil)
		return
	}
	f.set(key, FormatDay(t))
}

func (f fields) recurrence() *Recurrence {
	sub := readFields(f["recurrence"])
	if len(sub) == 0 {
		return nil
	}
	r := Recurrence{Unit: sub.str("unit"), Interval: 1, FromCompletion: sub.boolean("fromCompletion")}
	if n, ok := sub.integer("interval"); ok {
		r.Interval = n
	}
	if n, ok := sub.integer("anchorDay"); ok {
		r.AnchorDay = n
		if n == 0 {
			r.AnchorDay = -1 // a 0 the app would refuse: not a rule it reads
		}
	}
	if !r.Valid() {
		return nil
	}
	return &r
}

func (f fields) setRecurrence(r *Recurrence) {
	if r == nil {
		f.set("recurrence", nil)
		return
	}
	var anchor any
	if r.AnchorDay != 0 {
		anchor = r.AnchorDay
	}
	f.set("recurrence", map[string]any{"unit": r.Unit, "interval": r.Interval, "fromCompletion": r.FromCompletion, "anchorDay": anchor})
}

func (f fields) habit() Habit {
	sub := readFields(f["habit"])
	h := Habit{LastCompleted: sub.day("lastCompleted"), LastScheduled: sub.day("lastScheduled")}
	h.Total, _ = sub.integer("total")
	h.Streak, _ = sub.integer("streak")
	h.Best, _ = sub.integer("best")
	h.Total, h.Streak, h.Best = max(h.Total, 0), max(h.Streak, 0), max(h.Best, 0)
	return h
}

func (f fields) setHabit(h Habit) {
	day := func(t time.Time) any {
		if t.IsZero() {
			return nil
		}
		return FormatDay(t)
	}
	f.set("habit", map[string]any{"total": h.Total, "streak": h.Streak, "best": h.Best, "lastCompleted": day(h.LastCompleted), "lastScheduled": day(h.LastScheduled)})
}

// relativeReminders keeps the reminders that follow the task's date ("before N"): those set at an instant
// ("at …") belong to the occurrence that is over. What the app would not read goes too, as it would.
func relativeReminders(list []string) []string {
	out := []string{}
	for _, r := range list {
		kind, value, ok := strings.Cut(strings.TrimSpace(r), " ")
		if !ok || kind != "before" {
			continue
		}
		n := 0
		valid := value != ""
		for _, c := range value {
			valid = valid && c >= '0' && c <= '9'
			n = n*10 + int(c-'0')
		}
		if valid && n >= 0 {
			out = append(out, r)
		}
	}
	return out
}

// ---- tasks

// MaxTaskMinutes is the longest duration the app keeps: a day.
const MaxTaskMinutes = 24 * 60

// TaskView is a task's data read as the app reads it (TaskDataCodec.read): every missing or unknown value is its
// default.
type TaskView struct {
	Title, Desc string
	// Due and Deadline are zero for none. Time and DeadlineTime are as the app writes them ("5:00 PM"), "" for none.
	Due, Deadline      time.Time
	Time, DeadlineTime string
	// Prio is 1 (urgent) to 4 (none).
	Prio int
	// DurationMinutes is 0 for none.
	DurationMinutes int
	Tags            []string
	Who, Location   string
	Done, Started   bool
	Reminders       []string
	Recurrence      *Recurrence
	Habit           Habit
}

// ReadTask reads a task's data.
func ReadTask(data []byte) TaskView {
	f := readFields(data)
	v := TaskView{
		Title: f.str("title"), Desc: f.str("desc"),
		Due: f.day("due"), Deadline: f.day("deadline"), Time: f.str("time"), DeadlineTime: f.str("deadlineTime"),
		Prio: 4, Tags: f.strs("tags"), Who: f.str("who"), Location: f.str("location"),
		Done: f.boolean("done"), Started: f.boolean("started"), Reminders: f.strs("reminders"),
		Recurrence: f.recurrence(), Habit: f.habit(),
	}
	if p, ok := f.integer("prio"); ok && p >= 1 && p <= 4 {
		v.Prio = p
	}
	if d, ok := f.integer("durationMinutes"); ok && d >= 1 && d <= MaxTaskMinutes {
		v.DurationMinutes = d
	}
	return v
}

// TaskChange is what a key's request changes in a task: each field it does not set stays as it is. Clocks are
// HH:MM ("" for none); links are IDs ("" never: Null clears them).
type TaskChange struct {
	Title, Desc, Who, Location  Opt[string]
	Due, Deadline               Opt[time.Time]
	Time, DeadlineTime          Opt[string]
	Prio, DurationMinutes       Opt[int]
	Tags                        Opt[[]string]
	Started                     Opt[bool]
	Recurrence                  Opt[Recurrence]
	Done                        Opt[bool]
	ProjectID, NoteID, ParentID Opt[string]
}

// Needs is the actions a change needs, each once, in the order of KeyActions: done is KeyComplete; due, time,
// deadline and deadline time are KeyReschedule; every other field is KeyEdit.
func (c TaskChange) Needs() []KeyAction {
	edit := c.Title.Set || c.Desc.Set || c.Who.Set || c.Location.Set || c.Prio.Set || c.DurationMinutes.Set ||
		c.Tags.Set || c.Started.Set || c.Recurrence.Set || c.ProjectID.Set || c.NoteID.Set || c.ParentID.Set
	reschedule := c.Due.Set || c.Deadline.Set || c.Time.Set || c.DeadlineTime.Set
	var out []KeyAction
	if edit {
		out = append(out, KeyEdit)
	}
	if c.Done.Set {
		out = append(out, KeyComplete)
	}
	if reschedule {
		out = append(out, KeyReschedule)
	}
	return out
}

// Fault says which field of a change holds a value the app does not keep, as the field of a 400, or "" when it is
// fine. The first that applies, in this order of the fields:
//
//	"title"            empty once trimmed (only when creating), more than 500 characters, a line break or NUL
//	"desc"             NUL
//	"due", "deadline"  Null is fine; the zero time is not a day
//	"time"             not HH:MM
//	"deadline_time"    not HH:MM
//	"prio"             not 1–4
//	"duration_minutes" not 1–1440
//	"tags"             tagsFault
//	"who"              more than 100 characters, a line break or NUL
//	"location"         more than 200 characters, a line break or NUL
//	"recurrence"       not Valid, or an anchor given
//
// The size of the data that comes out is checked by TaskFault, against Limits.TaskDataBytes.
func (c TaskChange) Fault(creating bool) string {
	switch {
	case creating && (!c.Title.Set || strings.TrimSpace(c.Title.V) == ""), lineFault(c.Title, 500):
		return "title"
	case c.Desc.Set && strings.ContainsRune(c.Desc.V, 0):
		return "desc"
	case c.Due.Set && !c.Due.Null && c.Due.V.IsZero():
		return "due"
	case c.Deadline.Set && !c.Deadline.Null && c.Deadline.V.IsZero():
		return "deadline"
	case !clockValid(c.Time):
		return "time"
	case !clockValid(c.DeadlineTime):
		return "deadline_time"
	case c.Prio.Set && (c.Prio.Null || c.Prio.V < 1 || c.Prio.V > 4):
		return "prio"
	case c.DurationMinutes.Set && !c.DurationMinutes.Null && (c.DurationMinutes.V < 1 || c.DurationMinutes.V > MaxTaskMinutes):
		return "duration_minutes"
	case c.Tags.Set && tagsFault(c.Tags.V):
		return "tags"
	case lineFault(c.Who, 100):
		return "who"
	case lineFault(c.Location, 200):
		return "location"
	case c.Recurrence.Set && !c.Recurrence.Null && (!c.Recurrence.V.Valid() || c.Recurrence.V.AnchorDay != 0):
		return "recurrence"
	}
	return ""
}

// lineFault: a one-line field set to more than limit characters, a line break or NUL.
func lineFault(o Opt[string], limit int) bool {
	return o.Set && (!utf8.ValidString(o.V) || utf8.RuneCountInString(o.V) > limit || strings.ContainsAny(o.V, "\x00\r\n"))
}

func clockValid(o Opt[string]) bool {
	if !o.Set || o.Null {
		return true
	}
	_, ok := AppClock(o.V)
	return ok
}

// tagsFault: more than 3 tags, one twice whatever its case, an empty one, or one longer than 50 characters or with
// a line break. DATA.md keeps three at most, and the app keeps the first of two that differ only in case.
func tagsFault(tags []string) bool {
	if len(tags) > 3 {
		return true
	}
	seen := map[string]bool{}
	for _, t := range tags {
		key := strings.ToLower(t)
		if strings.TrimSpace(t) == "" || seen[key] || utf8.RuneCountInString(t) > 50 || strings.ContainsAny(t, "\x00\r\n") || !utf8.ValidString(t) {
			return true
		}
		seen[key] = true
	}
	return false
}

// NewTaskData is the data of a new task: every field of DATA.md with its default, then the change (ChangeTask).
func NewTaskData(c TaskChange, today time.Time) []byte {
	f := fields{}
	for key, v := range map[string]any{
		"schema": 1, "title": "", "desc": "", "due": nil, "time": "", "deadline": nil, "deadlineTime": "", "prio": 4,
		"durationMinutes": nil, "tags": []string{}, "who": "", "location": "", "done": false, "started": false,
		"reminders": []string{}, "recurrence": nil, "habit": map[string]any{"total": 0, "streak": 0, "best": 0},
		"source": "",
	} {
		f.set(key, v)
	}
	return ChangeTask(f.bytes(), c, today)
}

// ChangeTask writes the fields of c into data, all but Done (CompleteTask, ReopenTask) and the links, which travel
// in the envelope. Every field c does not name stays as it was. Then, as the app does when it saves a task:
//   - a task started by hand and moved to a later day or time is to do again, unless the same change starts it;
//   - a new due on a task whose rule stays the same lets go of the old anchor;
//   - a recurring task has a day, its due or else the first day of its rule from today, and an anchor, the day of
//     the month of that day.
func ChangeTask(data []byte, c TaskChange, today time.Time) []byte {
	f := readFields(data)
	before := ReadTask(data)
	strField := func(key string, o Opt[string]) {
		if o.Set {
			f.set(key, o.V)
		}
	}
	strField("title", c.Title)
	strField("desc", c.Desc)
	strField("who", c.Who)
	strField("location", c.Location)
	dayField := func(key string, o Opt[time.Time]) {
		if o.Set {
			f.setDay(key, o.V)
			if o.Null {
				f.setDay(key, time.Time{})
			}
		}
	}
	dayField("due", c.Due)
	dayField("deadline", c.Deadline)
	clockField := func(key string, o Opt[string]) {
		if o.Set {
			clock, _ := AppClock(o.V)
			if o.Null {
				clock = ""
			}
			f.set(key, clock)
		}
	}
	clockField("time", c.Time)
	clockField("deadlineTime", c.DeadlineTime)
	if c.Prio.Set {
		f.set("prio", c.Prio.V)
	}
	if c.DurationMinutes.Set {
		if c.DurationMinutes.Null {
			f.set("durationMinutes", nil)
		} else {
			f.set("durationMinutes", c.DurationMinutes.V)
		}
	}
	if c.Tags.Set {
		f.set("tags", append([]string{}, c.Tags.V...))
	}
	if c.Started.Set {
		f.set("started", c.Started.V)
	}
	if c.Recurrence.Set {
		if c.Recurrence.Null {
			f.setRecurrence(nil)
		} else {
			r := c.Recurrence.V
			r.AnchorDay = 0
			f.setRecurrence(&r)
		}
	}
	after := ReadTask(f.bytes())
	if before.Started && after.Started && !(c.Started.Set && c.Started.V) && movedLater(before, after) {
		f.set("started", false)
	}
	if r := after.Recurrence; r != nil {
		if !after.Due.Equal(before.Due) && !c.Recurrence.Set {
			r.AnchorDay = 0
		}
		fitRecurring(f, after.Due, r, today)
	}
	return f.bytes()
}

// fitRecurring gives a recurring task its day and its anchor (the app's fitTask).
func fitRecurring(f fields, due time.Time, r *Recurrence, today time.Time) {
	if due.IsZero() {
		due = r.First(today)
		f.setDay("due", due)
	}
	if r.AnchorDay == 0 {
		r.AnchorDay = due.Day()
	}
	f.setRecurrence(r)
}

// movedLater: the task is due on a later day than before, or on the same day at a later time (the app's movedLater).
// A task given a day it did not have is moved later; one given a time it did not have on the same day is too.
func movedLater(before, after TaskView) bool {
	switch {
	case after.Due.IsZero():
		return false
	case before.Due.IsZero():
		return true
	case !after.Due.Equal(before.Due):
		return after.Due.After(before.Due)
	}
	t, err := time.Parse(appClock, after.Time)
	if err != nil {
		return false
	}
	was, err := time.Parse(appClock, before.Time)
	return err != nil || t.After(was)
}

// CompleteTask completes the occurrence data describes, as the app does (completeOccurrence), on today, the
// caller's day:
//   - a task already done is left as it is, and changed is false;
//   - a task without a recurrence the app reads is done, and no longer started;
//   - a recurring task stays to do: it comes back on its rule's next date after today, from its due (today when it
//     has none); its habit counts the completion; only its relative reminders stay; it is no longer started. shift
//     is how many days its due moved, which its subtasks without a recurrence follow (FollowParent).
func CompleteTask(data []byte, today time.Time) (out []byte, changed, recurring bool, shift int) {
	v := ReadTask(data)
	if v.Done {
		return data, false, false, 0
	}
	f := readFields(data)
	f.set("started", false)
	r := v.Recurrence
	if r == nil {
		f.set("done", true)
		return f.bytes(), true, false, 0
	}
	scheduled := v.Due
	if scheduled.IsZero() {
		scheduled = today
	}
	next := r.Next(scheduled, today)
	f.set("done", false)
	f.setDay("due", next)
	f.setHabit(v.Habit.Completed(*r, scheduled, today))
	f.set("reminders", relativeReminders(v.Reminders))
	fitRecurring(f, next, r, today)
	return f.bytes(), true, true, daysBetween(scheduled, next)
}

// FollowParent is a subtask without a recurrence of a recurring task that was just completed: to do again, not
// started, its due moved by shift days when it has one, its relative reminders only. A subtask with a recurrence of
// its own keeps its cadence: the caller leaves it alone.
func FollowParent(data []byte, shift int) []byte {
	v := ReadTask(data)
	f := readFields(data)
	f.set("done", false)
	f.set("started", false)
	if !v.Due.IsZero() {
		f.setDay("due", addDays(v.Due, shift))
	}
	f.set("reminders", relativeReminders(v.Reminders))
	return f.bytes()
}

// ReopenTask puts a done task back to do; changed is false when it was not done.
func ReopenTask(data []byte) (out []byte, changed bool) {
	if !ReadTask(data).Done {
		return data, false
	}
	f := readFields(data)
	f.set("done", false)
	return f.bytes(), true
}

// ---- notes

// The types of a note, as data names them. Any other reads as NoteTypeNote.
const (
	NoteTypeNote     = "note"
	NoteTypeList     = "list"
	NoteTypeTemplate = "template"
	NoteTypeBookmark = "bookmark"
)

// NoteView is a note's data read as the app reads it.
type NoteView struct {
	Type             string
	Pinned, Archived bool
	Tags             []string
	// CreatedAt is zero for a note from before it was kept.
	CreatedAt time.Time
}

// ReadNote reads a note's data.
func ReadNote(data []byte) NoteView {
	f := readFields(data)
	v := NoteView{Type: f.str("type"), Pinned: f.boolean("pinned"), Archived: f.boolean("archived"), Tags: f.strs("tags")}
	switch v.Type {
	case NoteTypeList, NoteTypeTemplate, NoteTypeBookmark:
	default:
		v.Type = NoteTypeNote
	}
	if t, err := time.Parse(time.RFC3339Nano, f.str("created_at")); err == nil {
		v.CreatedAt = t.UTC()
	}
	return v
}

// NoteChange is what a key's request changes in a note. Type is read only when the note is created.
type NoteChange struct {
	Type             string
	Title, Body      Opt[string]
	Pinned, Archived Opt[bool]
	Tags             Opt[[]string]
	ProjectID        Opt[string]
}

// Needs is the actions a change needs: title and body are KeyEdit; pinned, archived, tags and project are
// KeyOrganize.
func (c NoteChange) Needs() []KeyAction {
	var out []KeyAction
	if c.Title.Set || c.Body.Set {
		out = append(out, KeyEdit)
	}
	if c.Pinned.Set || c.Archived.Set || c.Tags.Set || c.ProjectID.Set {
		out = append(out, KeyOrganize)
	}
	return out
}

// Fault says which field of a change the app would not keep for a note of type noteType, or "":
//
//	"type"     (when creating) not "", note, list, template or bookmark
//	"pinned"   true on a template, which is never pinned
//	"archived" true on a template, which is never archived
//	"tags"     tagsFault
//
// Title and body are checked by NoteFault, against the limits.
func (c NoteChange) Fault(noteType string, creating bool) string {
	switch {
	case creating && c.Type != "" && c.Type != NoteTypeNote && c.Type != NoteTypeList && c.Type != NoteTypeTemplate && c.Type != NoteTypeBookmark:
		return "type"
	case noteType == NoteTypeTemplate && c.Pinned.Set && c.Pinned.V:
		return "pinned"
	case noteType == NoteTypeTemplate && c.Archived.Set && c.Archived.V:
		return "archived"
	case c.Tags.Set && tagsFault(c.Tags.V):
		return "tags"
	}
	return ""
}

// NewNoteData is the data of a new note: its type ("" is a note), pinned, archived and tags from the change, and
// created_at.
func NewNoteData(c NoteChange, createdAt time.Time) []byte {
	f := fields{}
	if c.Type == "" {
		c.Type = NoteTypeNote
	}
	f.set("schema", 1)
	f.set("type", c.Type)
	f.set("pinned", c.Pinned.Set && c.Pinned.V)
	f.set("archived", c.Archived.Set && c.Archived.V)
	f.set("tags", []string{})
	if c.Tags.Set {
		f.set("tags", append([]string{}, c.Tags.V...))
	}
	f.set("created_at", createdAt.UTC().Format(time.RFC3339Nano))
	return f.bytes()
}

// ChangeNote writes pinned, archived and tags of c into data; every other field stays as it was.
func ChangeNote(data []byte, c NoteChange) []byte {
	f := readFields(data)
	if c.Pinned.Set {
		f.set("pinned", c.Pinned.V)
	}
	if c.Archived.Set {
		f.set("archived", c.Archived.V)
	}
	if c.Tags.Set {
		f.set("tags", append([]string{}, c.Tags.V...))
	}
	return f.bytes()
}
