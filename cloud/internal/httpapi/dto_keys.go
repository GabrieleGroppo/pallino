package httpapi

import (
	"encoding/json"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// The contract of API keys (docs/API.md, "Chiavi API"): their management with a session (/v1/keys), and what a
// key reads and writes (/v1/agent/...). A key's records are not those of the synchronization: they carry the fields
// of DATA.md by name, in the API's snake_case, with clocks as HH:MM, so that a program does not have to know the
// app's `data`.

// optional is a field of a body that may be absent, null, or a value: what a PATCH, and a creation with defaults,
// need to tell apart.
type optional[T any] struct {
	Set, Null bool
	V         T
}

func (o *optional[T]) UnmarshalJSON(b []byte) error {
	o.Set = true
	if string(b) == "null" {
		o.Null = true
		return nil
	}
	return json.Unmarshal(b, &o.V)
}

// ---- management, with a session

// keyGrantDTO is what a key may do in one space: for each kind ("project", "note", "task"), its actions.
type keyGrantDTO struct {
	SpaceID string              `json:"space_id"`
	Actions map[string][]string `json:"actions"`
}

type createKeyRequest struct {
	Name      string        `json:"name"`
	Password  string        `json:"password"`
	ExpiresAt *time.Time    `json:"expires_at"`
	Grants    []keyGrantDTO `json:"grants"`
}

// updateKeyRequest: name alone renames; grants replaces them all and asks for the password.
type updateKeyRequest struct {
	Name     *string        `json:"name"`
	Password string         `json:"password"`
	Grants   *[]keyGrantDTO `json:"grants"`
}

// keyDTO is a key as its account lists it: never with its secret.
type keyDTO struct {
	ID         string        `json:"id"`
	Name       string        `json:"name"`
	CreatedAt  time.Time     `json:"created_at"`
	ExpiresAt  *time.Time    `json:"expires_at"`
	LastUsedAt *time.Time    `json:"last_used_at"`
	Expired    bool          `json:"expired"`
	Grants     []keyGrantDTO `json:"grants"`
}

// keyCreatedDTO is the answer of POST /v1/keys: the key with its secret, which is never shown again.
type keyCreatedDTO struct {
	keyDTO
	Secret string `json:"secret"`
}

func instant(t time.Time) *time.Time {
	if t.IsZero() {
		return nil
	}
	t = t.UTC()
	return &t
}

func grantDTO(g cloud.KeyGrant) keyGrantDTO {
	out := keyGrantDTO{SpaceID: g.SpaceID, Actions: map[string][]string{}}
	for kind, actions := range g.Actions {
		names := make([]string, len(actions))
		for i, a := range actions {
			names[i] = string(a)
		}
		out.Actions[string(kind)] = names
	}
	return out
}

func keyFrom(k cloud.APIKey) keyDTO {
	out := keyDTO{ID: k.ID, Name: k.Name, CreatedAt: k.CreatedAt.UTC(), ExpiresAt: instant(k.ExpiresAt), LastUsedAt: instant(k.LastUsedAt), Expired: k.Expired, Grants: []keyGrantDTO{}}
	for _, g := range k.Grants {
		out.Grants = append(out.Grants, grantDTO(g))
	}
	return out
}

// grantsFrom turns the grants of a body into the domain's, with the space IDs in lowercase: InvalidField "grants"
// for a space ID that is not a UUID, then whatever cloud.GrantsFault says.
func grantsFrom(in []keyGrantDTO) ([]cloud.KeyGrant, error) {
	out := make([]cloud.KeyGrant, 0, len(in))
	for _, g := range in {
		if !uuidPattern.MatchString(g.SpaceID) {
			return nil, cloud.InvalidField{Field: "grants"}
		}
		grant := cloud.KeyGrant{SpaceID: strings.ToLower(g.SpaceID), Actions: map[cloud.Kind][]cloud.KeyAction{}}
		for kind, actions := range g.Actions {
			for _, a := range actions {
				grant.Actions[cloud.Kind(kind)] = append(grant.Actions[cloud.Kind(kind)], cloud.KeyAction(a))
			}
			if actions != nil && len(actions) == 0 {
				grant.Actions[cloud.Kind(kind)] = []cloud.KeyAction{}
			}
		}
		out = append(out, grant)
	}
	if fault := cloud.GrantsFault(out); fault != "" {
		return nil, cloud.InvalidField{Field: fault}
	}
	return out, nil
}

// ---- what a key reads

type agentMemberDTO struct {
	ID   string `json:"id"`
	Name string `json:"name"`
	Role string `json:"role"`
}

// agentSpaceDTO is a space a key reaches: who the account is there (membership_id is what a task's `who` takes),
// who else is, and what the key may do.
type agentSpaceDTO struct {
	ID           string              `json:"id"`
	Name         string              `json:"name"`
	Role         string              `json:"role"`
	MembershipID string              `json:"membership_id"`
	Members      []agentMemberDTO    `json:"members"`
	Actions      map[string][]string `json:"actions"`
}

// agentProjectDTO is a project; icon as in the synchronization: a key, "" for none, null when not known.
type agentProjectDTO struct {
	ID        string    `json:"id"`
	SpaceID   string    `json:"space_id"`
	Name      string    `json:"name"`
	Icon      *string   `json:"icon"`
	UpdatedAt time.Time `json:"updated_at"`
	Revision  int64     `json:"revision"`
}

// agentNoteDTO is a note: its body only when one note is read, not in a list.
type agentNoteDTO struct {
	ID        string     `json:"id"`
	SpaceID   string     `json:"space_id"`
	ProjectID *string    `json:"project_id"`
	Type      string     `json:"type"`
	Title     string     `json:"title"`
	Body      *string    `json:"body,omitempty"`
	Pinned    bool       `json:"pinned"`
	Archived  bool       `json:"archived"`
	Tags      []string   `json:"tags"`
	CreatedAt *time.Time `json:"created_at"`
	UpdatedAt time.Time  `json:"updated_at"`
	Revision  int64      `json:"revision"`
	UpdatedBy *string    `json:"updated_by"`
}

// agentRecurrenceDTO is a task's rule: unit is day, week, month, year or weekday.
type agentRecurrenceDTO struct {
	Unit           string `json:"unit"`
	Interval       int    `json:"interval"`
	FromCompletion bool   `json:"from_completion"`
}

type agentHabitDTO struct {
	Total  int `json:"total"`
	Streak int `json:"streak"`
	Best   int `json:"best"`
}

// agentTaskDTO is a task, its data read as the app reads it. Days are YYYY-MM-DD, clocks HH:MM ("" for none).
type agentTaskDTO struct {
	ID              string              `json:"id"`
	SpaceID         string              `json:"space_id"`
	ProjectID       *string             `json:"project_id"`
	NoteID          *string             `json:"note_id"`
	ParentID        *string             `json:"parent_id"`
	Title           string              `json:"title"`
	Desc            string              `json:"desc"`
	Due             *string             `json:"due"`
	Time            string              `json:"time"`
	Deadline        *string             `json:"deadline"`
	DeadlineTime    string              `json:"deadline_time"`
	Prio            int                 `json:"prio"`
	DurationMinutes *int                `json:"duration_minutes"`
	Tags            []string            `json:"tags"`
	Who             string              `json:"who"`
	Location        string              `json:"location"`
	Done            bool                `json:"done"`
	Started         bool                `json:"started"`
	Recurrence      *agentRecurrenceDTO `json:"recurrence"`
	Habit           *agentHabitDTO      `json:"habit,omitempty"`
	UpdatedAt       time.Time           `json:"updated_at"`
	Revision        int64               `json:"revision"`
	UpdatedBy       *string             `json:"updated_by"`
}

func reachedFrom(r cloud.ReachedSpace) agentSpaceDTO {
	out := agentSpaceDTO{ID: r.Space.ID, Name: r.Space.Name, Role: r.Space.Role, MembershipID: r.Space.MembershipID, Members: []agentMemberDTO{}, Actions: grantDTO(r.Grant).Actions}
	for _, m := range r.Space.Members {
		out.Members = append(out.Members, agentMemberDTO{ID: m.ID, Name: m.Name, Role: m.Role})
	}
	return out
}

func agentProjectFrom(p cloud.Project) agentProjectDTO {
	return agentProjectDTO{ID: p.ID, SpaceID: p.SpaceID, Name: p.Name, Icon: p.Icon, UpdatedAt: p.UpdatedAt.UTC(), Revision: p.Revision}
}

func agentNoteFrom(n cloud.Note, withBody bool) agentNoteDTO {
	v := cloud.ReadNote(n.Data)
	out := agentNoteDTO{
		ID: n.ID, SpaceID: n.SpaceID, ProjectID: optionalID(n.ProjectID), Type: v.Type, Pinned: v.Pinned, Archived: v.Archived,
		Tags: v.Tags, CreatedAt: instant(v.CreatedAt), UpdatedAt: n.UpdatedAt.UTC(), Revision: n.Revision, UpdatedBy: optionalID(n.UpdatedBy),
	}
	if n.Text != nil {
		out.Title = n.Text.Title
		if withBody {
			body := n.Text.Body
			out.Body = &body
		}
	}
	return out
}

func dayOrNull(t time.Time) *string {
	if t.IsZero() {
		return nil
	}
	s := cloud.FormatDay(t)
	return &s
}

// The units of a recurrence on the wire, and in data.
var repeatUnits = map[string]string{"day": cloud.RepeatDay, "week": cloud.RepeatWeek, "month": cloud.RepeatMonth, "year": cloud.RepeatYear, "weekday": cloud.RepeatWeekday}

func agentTaskFrom(t cloud.Task) agentTaskDTO {
	v := cloud.ReadTask(t.Data)
	out := agentTaskDTO{
		ID: t.ID, SpaceID: t.SpaceID, ProjectID: optionalID(t.ProjectID), NoteID: optionalID(t.NoteID), ParentID: optionalID(t.ParentID),
		Title: v.Title, Desc: v.Desc, Due: dayOrNull(v.Due), Time: cloud.Clock(v.Time), Deadline: dayOrNull(v.Deadline),
		DeadlineTime: cloud.Clock(v.DeadlineTime), Prio: v.Prio, Tags: v.Tags, Who: v.Who, Location: v.Location,
		Done: v.Done, Started: v.Started, UpdatedAt: t.UpdatedAt.UTC(), Revision: t.Revision, UpdatedBy: optionalID(t.UpdatedBy),
	}
	if v.DurationMinutes > 0 {
		d := v.DurationMinutes
		out.DurationMinutes = &d
	}
	if r := v.Recurrence; r != nil {
		out.Recurrence = &agentRecurrenceDTO{Unit: strings.ToLower(r.Unit), Interval: r.Interval, FromCompletion: r.FromCompletion}
		out.Habit = &agentHabitDTO{Total: v.Habit.Total, Streak: v.Habit.Streak, Best: v.Habit.Best}
	}
	return out
}

func optionalID(id string) *string {
	if id == "" {
		return nil
	}
	return &id
}

// ---- what a key writes

// agentNoteFields are the fields a note is made and changed with.
type agentNoteFields struct {
	Title     optional[string]   `json:"title"`
	Body      optional[string]   `json:"body"`
	Pinned    optional[bool]     `json:"pinned"`
	Archived  optional[bool]     `json:"archived"`
	Tags      optional[[]string] `json:"tags"`
	ProjectID optional[string]   `json:"project_id"`
}

type agentNoteCreate struct {
	agentNoteFields
	Type string `json:"type"`
}

type agentNotePatch struct {
	agentNoteFields
	// Revision, when not 0, is the one the change was made from: another one on the server is 409 conflict.
	Revision int64 `json:"revision"`
}

// agentTaskFields are the fields a task is made and changed with. today is the caller's day, YYYY-MM-DD: what a
// recurring task is completed and scheduled on.
type agentTaskFields struct {
	Title           optional[string]             `json:"title"`
	Desc            optional[string]             `json:"desc"`
	Due             optional[string]             `json:"due"`
	Time            optional[string]             `json:"time"`
	Deadline        optional[string]             `json:"deadline"`
	DeadlineTime    optional[string]             `json:"deadline_time"`
	Prio            optional[int]                `json:"prio"`
	DurationMinutes optional[int]                `json:"duration_minutes"`
	Tags            optional[[]string]           `json:"tags"`
	Who             optional[string]             `json:"who"`
	Location        optional[string]             `json:"location"`
	Recurrence      optional[agentRecurrenceDTO] `json:"recurrence"`
	ProjectID       optional[string]             `json:"project_id"`
	NoteID          optional[string]             `json:"note_id"`
	ParentID        optional[string]             `json:"parent_id"`
	Today           optional[string]             `json:"today"`
}

type agentTaskPatch struct {
	agentTaskFields
	Done     optional[bool] `json:"done"`
	Started  optional[bool] `json:"started"`
	Revision int64          `json:"revision"`
}

// agentProjectRequest makes a project, with its name, or changes it: name, icon or both. A field absent or null
// is left as it is (a project made without an icon has none known).
type agentProjectRequest struct {
	Name     optional[string] `json:"name"`
	Icon     optional[string] `json:"icon"`
	Revision int64            `json:"revision"`
}

// given is the value of a field that is there and not null, or nil.
func given[T any](o optional[T]) *T {
	if !o.Set || o.Null {
		return nil
	}
	return &o.V
}

// converting turns the optional fields of a body into the domain's, keeping the first field that is wrong.
type converting struct{ fault string }

func (c *converting) wrong(field string) {
	if c.fault == "" {
		c.fault = field
	}
}

func (c *converting) err() error {
	if c.fault != "" {
		return cloud.InvalidField{Field: c.fault}
	}
	return nil
}

// plain is a field that can't be null.
func plain[T any](c *converting, o optional[T], field string) cloud.Opt[T] {
	if o.Set && o.Null {
		c.wrong(field)
	}
	return cloud.Opt[T]{Set: o.Set && !o.Null, V: o.V}
}

// nullable is a field that null clears.
func nullable[T any](o optional[T]) cloud.Opt[T] {
	return cloud.Opt[T]{Set: o.Set, Null: o.Null, V: o.V}
}

// clock is a clock that null and "" both clear.
func clock(o optional[string]) cloud.Opt[string] {
	if o.Null {
		return cloud.Value("")
	}
	return cloud.Opt[string]{Set: o.Set, V: o.V}
}

func (c *converting) day(o optional[string], field string) cloud.Opt[time.Time] {
	if !o.Set || o.Null {
		return cloud.Opt[time.Time]{Set: o.Set, Null: o.Null}
	}
	t, ok := cloud.ParseDay(o.V)
	if !ok {
		c.wrong(field)
	}
	return cloud.Value(t)
}

// link is an ID that null clears.
func (c *converting) link(o optional[string], field string) cloud.Opt[string] {
	if o.Set && !o.Null && !uuidPattern.MatchString(o.V) {
		c.wrong(field)
	}
	return cloud.Opt[string]{Set: o.Set, Null: o.Null, V: strings.ToLower(o.V)}
}

func (c *converting) tags(o optional[[]string]) cloud.Opt[[]string] {
	t := plain(c, o, "tags")
	if t.Set && t.V == nil {
		t.V = []string{}
	}
	return t
}

func (c *converting) note(f agentNoteFields) cloud.NoteChange {
	return cloud.NoteChange{
		Title: plain(c, f.Title, "title"), Body: plain(c, f.Body, "body"), Pinned: plain(c, f.Pinned, "pinned"),
		Archived: plain(c, f.Archived, "archived"), Tags: c.tags(f.Tags), ProjectID: c.link(f.ProjectID, "project_id"),
	}
}

func (c *converting) task(f agentTaskFields) cloud.TaskChange {
	out := cloud.TaskChange{
		Title: plain(c, f.Title, "title"), Desc: plain(c, f.Desc, "desc"), Due: c.day(f.Due, "due"), Deadline: c.day(f.Deadline, "deadline"),
		Time: clock(f.Time), DeadlineTime: clock(f.DeadlineTime), Prio: plain(c, f.Prio, "prio"), DurationMinutes: nullable(f.DurationMinutes),
		Tags: c.tags(f.Tags), Who: plain(c, f.Who, "who"), Location: plain(c, f.Location, "location"),
		ProjectID: c.link(f.ProjectID, "project_id"), NoteID: c.link(f.NoteID, "note_id"), ParentID: c.link(f.ParentID, "parent_id"),
	}
	// A membership travels in lowercase (DATA.md, "who").
	if uuidPattern.MatchString(out.Who.V) {
		out.Who.V = strings.ToLower(out.Who.V)
	}
	if f.Recurrence.Set {
		out.Recurrence = cloud.Cleared[cloud.Recurrence]()
		if !f.Recurrence.Null {
			r := f.Recurrence.V
			unit, ok := repeatUnits[r.Unit]
			if !ok {
				c.wrong("recurrence")
			}
			out.Recurrence = cloud.Value(cloud.Recurrence{Unit: unit, Interval: r.Interval, FromCompletion: r.FromCompletion})
		}
	}
	return out
}

// today is the caller's day: none, or one within a day of the server's in UTC, as a day somewhere on Earth is.
func (c *converting) today(o optional[string], now time.Time) time.Time {
	if !o.Set || o.Null {
		return time.Time{}
	}
	t, ok := cloud.ParseDay(o.V)
	utc := cloud.Today(now)
	if !ok || t.Before(utc.AddDate(0, 0, -1)) || t.After(utc.AddDate(0, 0, 1)) {
		c.wrong("today")
	}
	return t
}
