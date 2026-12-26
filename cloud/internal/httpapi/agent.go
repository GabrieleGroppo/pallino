package httpapi

import (
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/cloud"
)

// agentRoutes: what an API key does with the content of the spaces it reaches (docs/API.md, "Chiavi API"). They
// are the ground an MCP server stands on: one route per thing a person would ask of their notes and tasks, each
// checked against the key's grants.
//
// Every handler here follows these steps:
//  1. path IDs through uuidPattern, or 400 invalid_input; they go to the store in lowercase;
//  2. apiKey, or 401: a session's token is not a key;
//  3. the query or the body, into the domain's types: 400 invalid_json for a body that is not the DTO, 400
//     invalid_input with `field` for a value that is wrong, or a query parameter that is unknown;
//  4. one call to a.store with auth.TokenHash of the key;
//  5. cloudError for a refusal, logging what isDomainError does not know; otherwise the DTO.
func (a *API) agentRoutes(mux *http.ServeMux) {
	for pattern, handler := range a.agentHandlers() {
		mux.HandleFunc(pattern, a.limited(a.apiLimiter, false, handler))
	}
}

// agentHandlers are the routes by their pattern; the tools of POST /mcp (mcp.go) call them too.
func (a *API) agentHandlers() map[string]http.HandlerFunc {
	return map[string]http.HandlerFunc{
		"GET /v1/agent/spaces":                   a.agentSpaces,
		"GET /v1/agent/spaces/{space}/projects":  a.agentProjects,
		"POST /v1/agent/spaces/{space}/projects": a.agentCreateProject,
		"PATCH /v1/agent/projects/{project}":     a.agentRenameProject,
		"DELETE /v1/agent/projects/{project}":    a.agentDeleteProject,
		"GET /v1/agent/spaces/{space}/notes":     a.agentNotes,
		"POST /v1/agent/spaces/{space}/notes":    a.agentCreateNote,
		"GET /v1/agent/notes/{note}":             a.agentNote,
		"PATCH /v1/agent/notes/{note}":           a.agentChangeNote,
		"DELETE /v1/agent/notes/{note}":          a.agentDeleteNote,
		"GET /v1/agent/spaces/{space}/tasks":     a.agentTasks,
		"POST /v1/agent/spaces/{space}/tasks":    a.agentCreateTask,
		"GET /v1/agent/tasks/{task}":             a.agentTask,
		"PATCH /v1/agent/tasks/{task}":           a.agentChangeTask,
		"DELETE /v1/agent/tasks/{task}":          a.agentDeleteTask,
	}
}

// agentIn reads the path IDs named, in that order (400 when one is not a UUID), then the key (401).
func (a *API) agentIn(w http.ResponseWriter, r *http.Request, names ...string) (key []byte, ids []string, ok bool) {
	for _, name := range names {
		id := r.PathValue(name)
		if !uuidPattern.MatchString(id) {
			cloudError(w, cloud.ErrInvalid)
			return nil, nil, false
		}
		ids = append(ids, strings.ToLower(id))
	}
	k := apiKey(r)
	if k == "" {
		unauthorized(w)
		return nil, nil, false
	}
	return auth.TokenHash(k), ids, true
}

// answer writes the DTO of a result, or the refusal.
func (a *API) answer(w http.ResponseWriter, status int, body any, err error, operation string) {
	if err != nil {
		a.refuse(w, err, operation)
		return
	}
	if body == nil {
		w.WriteHeader(status)
		return
	}
	writeJSON(w, status, body)
}

// query reads the parameters of a listing: each is known, appears once and is valid, or the first that is not is
// the field of a 400.
type query struct {
	values url.Values
	c      converting
}

func newQuery(r *http.Request, known ...string) *query {
	q := &query{values: r.URL.Query()}
	for name, values := range q.values {
		found := false
		for _, k := range known {
			found = found || k == name
		}
		if !found || len(values) != 1 {
			q.c.wrong(name)
		}
	}
	return q
}

func (q *query) text(name string) string { return q.values.Get(name) }

func (q *query) boolean(name string) cloud.Opt[bool] {
	switch q.values.Get(name) {
	case "":
		return cloud.Opt[bool]{}
	case "true":
		return cloud.Value(true)
	case "false":
		return cloud.Value(false)
	}
	q.c.wrong(name)
	return cloud.Opt[bool]{}
}

func (q *query) id(name string) string {
	v := q.values.Get(name)
	if v != "" && !uuidPattern.MatchString(v) {
		q.c.wrong(name)
	}
	return strings.ToLower(v)
}

func (q *query) day(name string) time.Time {
	v := q.values.Get(name)
	if v == "" {
		return time.Time{}
	}
	t, ok := cloud.ParseDay(v)
	if !ok {
		q.c.wrong(name)
	}
	return t
}

func (q *query) number(name string, def, lo, hi int) int {
	v := q.values.Get(name)
	if v == "" {
		return def
	}
	n, err := strconv.Atoi(v)
	if err != nil || n < lo || n > hi {
		q.c.wrong(name)
	}
	return n
}

// page is limit (1 to Limits.KeyPage, 50 when absent) and offset (0 to 100000).
func (q *query) page(l cloud.Limits) (limit, offset int) {
	return q.number("limit", min(50, l.KeyPage), 1, l.KeyPage), q.number("offset", 0, 0, 100000)
}

// ---- spaces and projects

// agentSpaces: GET /v1/agent/spaces. 200 {"spaces": []agentSpaceDTO}: the spaces the key reaches.
func (a *API) agentSpaces(w http.ResponseWriter, r *http.Request) {
	key, _, ok := a.agentIn(w, r)
	if !ok {
		return
	}
	list, err := a.store.KeySpaces(r.Context(), key)
	out := make([]agentSpaceDTO, 0, len(list))
	for _, s := range list {
		out = append(out, reachedFrom(s))
	}
	a.answer(w, 200, map[string]any{"spaces": out}, err, "agent spaces")
}

// agentProjects: GET /v1/agent/spaces/{space}/projects (read). 200 {"projects": []agentProjectDTO}, by name.
func (a *API) agentProjects(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "space")
	if !ok {
		return
	}
	list, err := a.store.KeyProjects(r.Context(), key, ids[0])
	out := make([]agentProjectDTO, 0, len(list))
	for _, p := range list {
		out = append(out, agentProjectFrom(p))
	}
	a.answer(w, 200, map[string]any{"projects": out}, err, "agent projects")
}

// agentCreateProject: POST /v1/agent/spaces/{space}/projects (create), {"name", "icon"}. 201 agentProjectDTO; 409
// name_taken when the space has a project with that name.
func (a *API) agentCreateProject(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "space")
	if !ok {
		return
	}
	var in agentProjectRequest
	if !decodeJSON(w, r, &in) {
		return
	}
	p, err := a.store.KeyCreateProject(r.Context(), key, ids[0], in.Name.V, given(in.Icon), a.options.Limits)
	a.answer(w, 201, agentProjectFrom(p), err, "agent project create")
}

// agentRenameProject: PATCH /v1/agent/projects/{project} (rename), {"name", "icon", "revision"}, each name or icon
// absent left as it is. 200 agentProjectDTO.
func (a *API) agentRenameProject(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "project")
	if !ok {
		return
	}
	var in agentProjectRequest
	if !decodeJSON(w, r, &in) {
		return
	}
	p, err := a.store.KeyRenameProject(r.Context(), key, ids[0], given(in.Name), given(in.Icon), in.Revision, a.options.Limits)
	a.answer(w, 200, agentProjectFrom(p), err, "agent project rename")
}

// agentDeleteProject: DELETE /v1/agent/projects/{project} (delete). 204.
func (a *API) agentDeleteProject(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "project")
	if !ok {
		return
	}
	a.answer(w, 204, nil, a.store.KeyDeleteProject(r.Context(), key, ids[0], a.options.Limits), "agent project delete")
}

// ---- notes

// noteBodyBytes is how large the body of a note's request may be: its text at the limit, escaped as JSON.
func (a *API) noteBodyBytes() int64 { return 2*a.options.Limits.NoteTextBytes + 64<<10 }

// agentNotes: GET /v1/agent/spaces/{space}/notes (read), with q, type, archived, project_id, limit and offset.
// 200 {"notes": []agentNoteDTO without body, "more"}, newest change first.
func (a *API) agentNotes(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "space")
	if !ok {
		return
	}
	q := newQuery(r, "q", "type", "archived", "project_id", "limit", "offset")
	nq := cloud.NoteQuery{SpaceID: ids[0], Text: q.text("q"), Type: q.text("type"), Archived: q.boolean("archived"), ProjectID: q.id("project_id")}
	switch nq.Type {
	case "", cloud.NoteTypeNote, cloud.NoteTypeList, cloud.NoteTypeTemplate, cloud.NoteTypeBookmark:
	default:
		q.c.wrong("type")
	}
	nq.Limit, nq.Offset = q.page(a.options.Limits)
	if err := q.c.err(); err != nil {
		cloudError(w, err)
		return
	}
	list, more, err := a.store.KeyNotes(r.Context(), key, nq)
	out := make([]agentNoteDTO, 0, len(list))
	for _, n := range list {
		out = append(out, agentNoteFrom(n, false))
	}
	a.answer(w, 200, map[string]any{"notes": out, "more": more}, err, "agent notes")
}

// agentNote: GET /v1/agent/notes/{note} (read). 200 agentNoteDTO with body.
func (a *API) agentNote(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "note")
	if !ok {
		return
	}
	n, err := a.store.KeyNote(r.Context(), key, ids[0])
	a.answer(w, 200, agentNoteFrom(n, true), err, "agent note")
}

// agentCreateNote: POST /v1/agent/spaces/{space}/notes (create), agentNoteCreate. 201 agentNoteDTO with body.
func (a *API) agentCreateNote(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "space")
	if !ok {
		return
	}
	var in agentNoteCreate
	if !decodeJSONBytes(w, r, &in, a.noteBodyBytes()) {
		return
	}
	var c converting
	change := c.note(in.agentNoteFields)
	change.Type = in.Type
	if err := c.err(); err != nil {
		cloudError(w, err)
		return
	}
	n, err := a.store.KeyCreateNote(r.Context(), key, ids[0], change, a.options.Limits)
	a.answer(w, 201, agentNoteFrom(n, true), err, "agent note create")
}

// agentChangeNote: PATCH /v1/agent/notes/{note}, agentNotePatch: title and body need edit; pinned, archived,
// tags and project_id need organize. 200 agentNoteDTO with body.
func (a *API) agentChangeNote(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "note")
	if !ok {
		return
	}
	var in agentNotePatch
	if !decodeJSONBytes(w, r, &in, a.noteBodyBytes()) {
		return
	}
	var c converting
	change := c.note(in.agentNoteFields)
	if err := c.err(); err != nil {
		cloudError(w, err)
		return
	}
	n, err := a.store.KeyChangeNote(r.Context(), key, ids[0], change, in.Revision, a.options.Limits)
	a.answer(w, 200, agentNoteFrom(n, true), err, "agent note change")
}

// agentDeleteNote: DELETE /v1/agent/notes/{note} (delete). 204.
func (a *API) agentDeleteNote(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "note")
	if !ok {
		return
	}
	a.answer(w, 204, nil, a.store.KeyDeleteNote(r.Context(), key, ids[0], a.options.Limits), "agent note delete")
}

// ---- tasks

// agentTasks: GET /v1/agent/spaces/{space}/tasks (read), with q, done, due_from, due_to, project_id, note_id,
// parent_id, limit and offset. 200 {"tasks": []agentTaskDTO, "more"}, by due day (none last), then newest.
func (a *API) agentTasks(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "space")
	if !ok {
		return
	}
	q := newQuery(r, "q", "done", "due_from", "due_to", "project_id", "note_id", "parent_id", "limit", "offset")
	tq := cloud.TaskQuery{
		SpaceID: ids[0], Text: q.text("q"), Done: q.boolean("done"), DueFrom: q.day("due_from"), DueTo: q.day("due_to"),
		ProjectID: q.id("project_id"), NoteID: q.id("note_id"), ParentID: q.id("parent_id"),
	}
	tq.Limit, tq.Offset = q.page(a.options.Limits)
	if err := q.c.err(); err != nil {
		cloudError(w, err)
		return
	}
	list, more, err := a.store.KeyTasks(r.Context(), key, tq)
	out := make([]agentTaskDTO, 0, len(list))
	for _, t := range list {
		out = append(out, agentTaskFrom(t))
	}
	a.answer(w, 200, map[string]any{"tasks": out, "more": more}, err, "agent tasks")
}

// agentTask: GET /v1/agent/tasks/{task} (read). 200 agentTaskDTO.
func (a *API) agentTask(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "task")
	if !ok {
		return
	}
	t, err := a.store.KeyTask(r.Context(), key, ids[0])
	a.answer(w, 200, agentTaskFrom(t), err, "agent task")
}

// agentCreateTask: POST /v1/agent/spaces/{space}/tasks (create), agentTaskFields with a title. 201 agentTaskDTO.
func (a *API) agentCreateTask(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "space")
	if !ok {
		return
	}
	var in agentTaskFields
	if !decodeJSONUpTo(w, r, &in, 64) {
		return
	}
	var c converting
	change := c.task(in)
	today := c.today(in.Today, time.Now())
	if err := c.err(); err != nil {
		cloudError(w, err)
		return
	}
	t, err := a.store.KeyCreateTask(r.Context(), key, ids[0], change, today, a.options.Limits)
	a.answer(w, 201, agentTaskFrom(t), err, "agent task create")
}

// agentChangeTask: PATCH /v1/agent/tasks/{task}, agentTaskPatch: done needs complete; due, time, deadline and
// deadline_time need reschedule; the rest needs edit. 200 agentTaskDTO.
func (a *API) agentChangeTask(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "task")
	if !ok {
		return
	}
	var in agentTaskPatch
	if !decodeJSONUpTo(w, r, &in, 64) {
		return
	}
	var c converting
	change := c.task(in.agentTaskFields)
	change.Done = plain(&c, in.Done, "done")
	change.Started = plain(&c, in.Started, "started")
	today := c.today(in.Today, time.Now())
	if err := c.err(); err != nil {
		cloudError(w, err)
		return
	}
	t, err := a.store.KeyChangeTask(r.Context(), key, ids[0], change, in.Revision, today, a.options.Limits)
	a.answer(w, 200, agentTaskFrom(t), err, "agent task change")
}

// agentDeleteTask: DELETE /v1/agent/tasks/{task} (delete). 204.
func (a *API) agentDeleteTask(w http.ResponseWriter, r *http.Request) {
	key, ids, ok := a.agentIn(w, r, "task")
	if !ok {
		return
	}
	a.answer(w, 204, nil, a.store.KeyDeleteTask(r.Context(), key, ids[0], a.options.Limits), "agent task delete")
}
