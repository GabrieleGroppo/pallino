package httpapi_test

import (
	"encoding/json"
	"io"
	"net/http"
	"strings"
	"testing"
	"time"
)

// The contract of POST /mcp (docs/API.md, "Server MCP"), as an AI client reads it.

type rpcJSON struct {
	ID     json.RawMessage `json:"id"`
	Result json.RawMessage `json:"result"`
	Error  *struct {
		Code int `json:"code"`
		Data struct {
			Supported []string `json:"supported"`
		} `json:"data"`
	} `json:"error"`
}

type toolResultJSON struct {
	Content []struct {
		Type string `json:"type"`
		Text string `json:"text"`
	} `json:"content"`
	IsError    bool   `json:"isError"`
	ResultType string `json:"resultType"`
}

// mcp sends a body to POST /mcp with the headers given, and wants that status.
func (f *fixture) mcp(key, body string, headers map[string]string, status int) rpcJSON {
	f.t.Helper()
	req, err := http.NewRequest("POST", f.server.URL+"/mcp", strings.NewReader(body))
	if err != nil {
		f.t.Fatal(err)
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json, text/event-stream")
	if key != "" {
		req.Header.Set("Authorization", "Bearer "+key)
	}
	for name, value := range headers {
		req.Header.Set(name, value)
	}
	res, err := f.server.Client().Do(req)
	if err != nil {
		f.t.Fatal(err)
	}
	defer res.Body.Close()
	out, _ := io.ReadAll(res.Body)
	if res.StatusCode != status {
		f.t.Fatalf("POST /mcp %s: got %d want %d: %s", body, res.StatusCode, status, out)
	}
	if status == 202 {
		if len(out) != 0 {
			f.t.Fatalf("a notification was answered: %s", out)
		}
		return rpcJSON{}
	}
	if status == 401 && res.Header.Get("WWW-Authenticate") == "" {
		f.t.Fatal("401 without WWW-Authenticate")
	}
	if status == 401 || status == 403 || status == 413 || status == 415 {
		return rpcJSON{}
	}
	return parse[rpcJSON](f.t, out)
}

// tool calls a tool as a client of 2025-11-25 does, and gives its text; refused says whether it has to be an error.
func (f *fixture) tool(key, name string, arguments map[string]any, refused bool) string {
	f.t.Helper()
	body, _ := json.Marshal(map[string]any{"jsonrpc": "2.0", "id": 7, "method": "tools/call", "params": map[string]any{"name": name, "arguments": arguments}})
	answer := f.mcp(key, string(body), map[string]string{"MCP-Protocol-Version": "2025-11-25"}, 200)
	if answer.Error != nil || string(answer.ID) != "7" {
		f.t.Fatalf("%s: %+v", name, answer)
	}
	result := parse[toolResultJSON](f.t, answer.Result)
	if len(result.Content) != 1 || result.Content[0].Type != "text" || result.IsError != refused {
		f.t.Fatalf("%s: isError %v, want %v: %+v", name, result.IsError, refused, result.Content)
	}
	return result.Content[0].Text
}

func (f *fixture) refusedTool(key, name string, arguments map[string]any, words ...string) {
	f.t.Helper()
	text := f.tool(key, name, arguments, true)
	for _, w := range words {
		if !strings.Contains(text, w) {
			f.t.Fatalf("%s: %q does not say %q", name, text, w)
		}
	}
}

const everything = "note:read,create,edit,organize,delete"

// A client that opens with initialize gets a version it speaks, the tools and the instructions.
//
//   - A version spoken here is answered as asked; an unknown one, and 2026-07-28, which has no initialize, with
//     2025-11-25.
//   - The notification that follows is 202 with no body; ping answers.
//   - tools/list has the 16 tools, each with a schema that refuses unknown arguments.
//   - An unknown method is -32601, an unknown tool -32602; a batch is 400 -32600, broken JSON 400 -32700.
//   - An unknown version in the header is 400 -32022, with those spoken.
func TestMCPWithInitialize(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	key := f.key(owner.AccessToken).Secret
	for asked, want := range map[string]string{"2025-06-18": "2025-06-18", "2025-11-25": "2025-11-25", "1999-01-01": "2025-11-25", "2026-07-28": "2025-11-25"} {
		answer := f.mcp(key, `{"jsonrpc":"2.0","id":"a","method":"initialize","params":{"protocolVersion":"`+asked+`","capabilities":{},"clientInfo":{"name":"t","version":"1"}}}`, nil, 200)
		got := parse[struct {
			ProtocolVersion string
			Instructions    string
			Capabilities    map[string]any
			ServerInfo      map[string]string
		}](t, answer.Result)
		if got.ProtocolVersion != want || got.Instructions == "" || got.Capabilities["tools"] == nil || got.ServerInfo["version"] == "" || string(answer.ID) != `"a"` {
			t.Fatalf("initialize %s: %+v", asked, got)
		}
	}
	f.mcp(key, `{"jsonrpc":"2.0","method":"notifications/initialized"}`, nil, 202)
	if a := f.mcp(key, `{"jsonrpc":"2.0","id":1,"method":"ping"}`, nil, 200); string(a.Result) != "{}" {
		t.Fatalf("ping: %s", a.Result)
	}
	list := parse[struct {
		Tools []struct {
			Name        string
			InputSchema struct {
				Type                 string
				AdditionalProperties *bool
			}
		}
	}](t, f.mcp(key, `{"jsonrpc":"2.0","id":1,"method":"tools/list"}`, nil, 200).Result)
	if len(list.Tools) != 16 {
		t.Fatalf("%d tools", len(list.Tools))
	}
	for _, tool := range list.Tools {
		if tool.InputSchema.Type != "object" || tool.InputSchema.AdditionalProperties == nil || *tool.InputSchema.AdditionalProperties {
			t.Errorf("%s: schema %+v", tool.Name, tool.InputSchema)
		}
	}
	for _, c := range []struct {
		body         string
		status, code int
	}{
		{`{"jsonrpc":"2.0","id":1,"method":"resources/list"}`, 200, -32601},
		{`{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"nothing"}}`, 200, -32602},
		{`[{"jsonrpc":"2.0","id":1,"method":"ping"}]`, 400, -32600},
		{`{"jsonrpc":"2.0","id":null,"method":"ping"}`, 400, -32600},
		{`{"jsonrpc":`, 400, -32700},
	} {
		if a := f.mcp(key, c.body, nil, c.status); a.Error == nil || a.Error.Code != c.code {
			t.Errorf("%s: %+v, want %d", c.body, a.Error, c.code)
		}
	}
	a := f.mcp(key, `{"jsonrpc":"2.0","id":1,"method":"ping"}`, map[string]string{"MCP-Protocol-Version": "1999-01-01"}, 400)
	if a.Error == nil || a.Error.Code != -32022 || len(a.Error.Data.Supported) != 4 {
		t.Fatalf("unknown version: %+v", a.Error)
	}
}

// A client of 2026-07-28 says its version in each request, in the body and in the headers.
//
//   - server/discover, tools/list and tools/call answer with resultType complete, without initialize.
//   - Headers that are missing or differ from the body are 400 -32020; Mcp-Name may come in Base64.
//   - Another version is 400 -32022; no client capabilities 400 -32602; an unknown method, initialize too, 404 -32601.
func TestMCPWithoutInitialize(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	key := f.key(owner.AccessToken).Secret
	send := func(version, method, params string, headers map[string]string, status int) rpcJSON {
		t.Helper()
		h := map[string]string{"MCP-Protocol-Version": version, "Mcp-Method": method}
		for k, v := range headers {
			h[k] = v
		}
		return f.mcp(key, `{"jsonrpc":"2.0","id":1,"method":"`+method+`","params":{`+params+`"_meta":{"io.modelcontextprotocol/protocolVersion":"`+version+`","io.modelcontextprotocol/clientCapabilities":{}}}}`, h, status)
	}
	const v = "2026-07-28"
	for _, method := range []string{"server/discover", "tools/list"} {
		got := parse[map[string]any](t, send(v, method, "", nil, 200).Result)
		if got["resultType"] != "complete" || got["ttlMs"] == nil || got["cacheScope"] != "public" || got["_meta"] == nil {
			t.Fatalf("%s: %v", method, got)
		}
	}
	call := `"name":"pallino_list_spaces","arguments":{},`
	for _, name := range []string{"pallino_list_spaces", "=?base64?cGFsbGlub19saXN0X3NwYWNlcw==?="} {
		if r := parse[toolResultJSON](t, send(v, "tools/call", call, map[string]string{"Mcp-Name": name}, 200).Result); r.ResultType != "complete" || r.IsError {
			t.Fatalf("call: %+v", r)
		}
	}
	code := func(what string, a rpcJSON, want int) {
		t.Helper()
		if a.Error == nil || a.Error.Code != want {
			t.Errorf("%s: %+v, want %d", what, a.Error, want)
		}
	}
	code("no Mcp-Name", send(v, "tools/call", call, nil, 400), -32020)
	code("another Mcp-Name", send(v, "tools/call", call, map[string]string{"Mcp-Name": "pallino_delete_note"}, 400), -32020)
	code("another Mcp-Method", send(v, "tools/list", "", map[string]string{"Mcp-Method": "ping"}, 400), -32020)
	code("another version in the header", send(v, "tools/list", "", map[string]string{"MCP-Protocol-Version": "2025-11-25"}, 400), -32020)
	code("a version to come", send("2030-01-01", "tools/list", "", nil, 400), -32022)
	code("unknown method", send(v, "prompts/list", "", nil, 404), -32601)
	code("initialize", send(v, "initialize", "", nil, 404), -32601)
	code("no capabilities", f.mcp(key, `{"jsonrpc":"2.0","id":1,"method":"tools/list","params":{"_meta":{"io.modelcontextprotocol/protocolVersion":"`+v+`"}}}`, map[string]string{"MCP-Protocol-Version": v, "Mcp-Method": "tools/list"}, 400), -32602)
	code("no version in the body", f.mcp(key, `{"jsonrpc":"2.0","id":1,"method":"tools/list"}`, map[string]string{"MCP-Protocol-Version": v, "Mcp-Method": "tools/list"}, 400), -32602)
}

// Only a valid key gets in, and only from where it may.
//
//   - No key, a session's token, or a key that was revoked: 401, on a tool as on any other method.
//   - A page of another site is 403; this server's own and Claude's are not.
//   - A body that is not declared JSON is 415; one over the limit is 413.
func TestMCPAsksForAKey(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	k := f.key(owner.AccessToken)
	ping := `{"jsonrpc":"2.0","id":1,"method":"ping"}`
	call := `{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"pallino_list_spaces"}}`
	f.mcp("", ping, nil, 401)
	f.mcp(owner.AccessToken, ping, nil, 401)
	f.mcp(k.Secret, ping, map[string]string{"Origin": "https://example.com"}, 403)
	for _, origin := range []string{"https://claude.ai", publicURL} {
		f.mcp(k.Secret, ping, map[string]string{"Origin": origin}, 200)
	}
	f.mcp(k.Secret, ping, map[string]string{"Content-Type": "text/plain"}, 415)
	f.mcp(k.Secret, `{"jsonrpc":"2.0","id":1,"method":"`+strings.Repeat("a", 3<<20)+`"}`, nil, 413)
	f.mcp(k.Secret, call, nil, 200)
	f.call("DELETE", "/v1/keys/"+k.ID, nil, owner.AccessToken, 204)
	f.mcp(k.Secret, ping, nil, 401)
	f.mcp(k.Secret, call, nil, 401)
}

// A model works on notes and projects through the tools, and the marks of the app reach it as they are.
//
//   - A project is made with its icon, which can be changed alone.
//   - A note written with the app's marks is read back the same, without HTML escapes in the text of the answer.
//   - A change with a revision that is over is refused with conflict, and changes nothing.
//   - The list finds it by its text, and has no body; once deleted it is not found.
func TestMCPNotesAndProjects(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	key := f.key(owner.AccessToken, grant(space, everything, "project:read,create,rename,delete")).Secret

	if spaces := f.tool(key, "pallino_list_spaces", nil, false); !strings.Contains(spaces, space) {
		t.Fatalf("spaces: %s", spaces)
	}
	project := parse[agentProjectJSON](t, []byte(f.tool(key, "pallino_create_project", map[string]any{"space_id": space, "name": "Thesis", "icon": "school"}, false)))
	if project.Icon == nil || *project.Icon != "school" {
		t.Fatalf("project: %+v", project)
	}
	project = parse[agentProjectJSON](t, []byte(f.tool(key, "pallino_rename_project", map[string]any{"project_id": project.ID, "icon": "travel"}, false)))
	if *project.Icon != "travel" || project.Name != "Thesis" {
		t.Fatalf("project: %+v", project)
	}

	body := "<!-- pallino: done-last -->\n- [ ] a & b\n[[ts:0b8f5d0e-0000-4000-8000-000000000001|Run]]"
	made := parse[agentNoteJSON](t, []byte(f.tool(key, "pallino_create_note", map[string]any{"space_id": space, "title": "List", "body": body, "project_id": project.ID}, false)))
	raw := f.tool(key, "pallino_get_note", map[string]any{"note_id": made.ID}, false)
	if !strings.Contains(raw, "<!-- pallino: done-last -->") || !strings.Contains(raw, "a & b") {
		t.Fatalf("the marks are escaped: %s", raw)
	}
	if read := parse[agentNoteJSON](t, []byte(raw)); read.Body == nil || *read.Body != body || read.ProjectID == nil || *read.ProjectID != project.ID {
		t.Fatalf("read: %+v", read)
	}
	changed := parse[agentNoteJSON](t, []byte(f.tool(key, "pallino_update_note", map[string]any{"note_id": made.ID, "title": "Shopping", "revision": made.Revision}, false)))
	if changed.Title != "Shopping" || *changed.Body != body {
		t.Fatalf("changed: %+v", changed)
	}
	f.refusedTool(key, "pallino_update_note", map[string]any{"note_id": made.ID, "title": "Late", "revision": made.Revision}, "conflict", "read it again")

	list := parse[struct {
		Notes []agentNoteJSON
		More  bool
	}](t, []byte(f.tool(key, "pallino_list_notes", map[string]any{"space_id": space, "q": "a & b", "archived": false, "limit": 1, "type": nil}, false)))
	if len(list.Notes) != 1 || list.Notes[0].Title != "Shopping" || list.Notes[0].Body != nil || list.More {
		t.Fatalf("list: %+v", list)
	}
	f.tool(key, "pallino_delete_note", map[string]any{"note_id": made.ID}, false)
	f.refusedTool(key, "pallino_get_note", map[string]any{"note_id": made.ID}, "not_found")
}

// A model completes a recurring task on the user's day, and what it may not do it is told.
//
//   - pallino_complete_task needs no `done`: the task goes to its next date after `today`, and stays to do.
//   - Without the action: forbidden, and nothing changes.
//   - An argument that is unknown, missing, or not valid is refused by its name, and the call is not an error of the
//     protocol.
func TestMCPTasksAndRefusals(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Home").ID
	key := f.key(owner.AccessToken, grant(space, "task:read,create,complete")).Secret
	today := time.Now().UTC()
	date := func(days int) string { return today.AddDate(0, 0, days).Format(time.DateOnly) }

	made := parse[agentTaskJSON](t, []byte(f.tool(key, "pallino_create_task", map[string]any{
		"space_id": space, "title": "Run", "due": date(0), "time": "07:30", "today": date(0), "recurrence": map[string]any{"unit": "day", "interval": 1},
	}, false)))
	done := parse[agentTaskJSON](t, []byte(f.tool(key, "pallino_complete_task", map[string]any{"task_id": made.ID, "today": date(0)}, false)))
	if done.Done || done.Due == nil || *done.Due != date(1) || done.Habit == nil || (*done.Habit)["total"] != 1 {
		t.Fatalf("completed: %+v", done)
	}
	f.refusedTool(key, "pallino_update_task", map[string]any{"task_id": made.ID, "title": "Walk"}, "forbidden", "not granted")
	f.refusedTool(key, "pallino_delete_task", map[string]any{"task_id": made.ID}, "forbidden")
	f.refusedTool(key, "pallino_create_task", map[string]any{"space_id": space}, "title", "required")
	f.refusedTool(key, "pallino_create_task", map[string]any{"space_id": space, "title": "x", "color": "red"}, "color", "no such argument")
	f.refusedTool(key, "pallino_create_task", map[string]any{"space_id": space, "title": "x", "due": "tomorrow"}, "invalid_input", "due")
	f.refusedTool(key, "pallino_list_tasks", map[string]any{"space_id": "../../keys"}, "space_id", "UUID")
	f.refusedTool(key, "pallino_list_tasks", map[string]any{"space_id": space, "q": []string{"a"}}, "invalid_input", "q")
	if task := parse[agentTaskJSON](t, []byte(f.tool(key, "pallino_get_task", map[string]any{"task_id": made.ID}, false))); task.Title != "Run" {
		t.Fatalf("a refused change was made: %+v", task)
	}
}
