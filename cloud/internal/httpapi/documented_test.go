package httpapi_test

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"regexp"
	"strings"
	"sync"
	"testing"
	"time"
)

// Every answer the tests of this package receive is also held against openapi.json: documented puts a check
// in the client of every fixture's server. Whatever a test is about, the document has to have said it.
//   - A request that reaches a route reaches a documented one, and its status is one the operation lists.
//   - A JSON answer is of the schema of its status: the fields required are there, none is unknown, each has its type.
//   - A JSON body the server accepted (2xx) is of the schema of the request, and its query has documented parameters.
//     POST /v1/sync accepts a request with a record that is not, and says so in its outcome, "invalid": that body is
//     not checked.
//
// 500 is a failure, not an answer, and the stream of GET /v1/events has no end: neither is checked.
func documented(t *testing.T, server *httptest.Server) *httptest.Server {
	client := server.Client()
	client.Transport = &documentedTransport{client.Transport, t, openAPI()}
	return server
}

type documentedTransport struct {
	http.RoundTripper
	t *testing.T
	d *openAPIDocument
}

func (c *documentedTransport) RoundTrip(r *http.Request) (*http.Response, error) {
	res, err := c.RoundTripper.RoundTrip(r)
	if err != nil || res.StatusCode == 500 || r.URL.Path == "/v1/events" {
		return res, err
	}
	_, pattern := c.d.mux.Handler(r)
	operation := c.d.operations[pattern]
	if operation == nil {
		if res.StatusCode != 404 && res.StatusCode != 405 {
			c.t.Errorf("openapi.json has no %s %s, which answered %d", r.Method, r.URL.Path, res.StatusCode)
		}
		return res, nil
	}
	response := c.d.resolve(node(operation["responses"])[fmt.Sprint(res.StatusCode)])
	if response == nil {
		c.t.Errorf("openapi.json: %s does not list %d", pattern, res.StatusCode)
		return res, nil
	}
	var answer struct{ Outcomes []struct{ Code string } }
	if schema := jsonSchema(response); schema != nil {
		body, err := io.ReadAll(res.Body)
		res.Body.Close()
		if err != nil {
			return nil, err
		}
		res.Body = io.NopCloser(bytes.NewReader(body))
		c.d.check(c.t, fmt.Sprintf("%s %d", pattern, res.StatusCode), schema, body)
		_ = json.Unmarshal(body, &answer) // an answer without outcomes has none
	}
	if res.StatusCode/100 != 2 {
		return res, nil
	}
	for _, o := range answer.Outcomes {
		if o.Code == "invalid" {
			return res, nil
		}
	}
	if schema := jsonSchema(c.d.resolve(operation["requestBody"])); schema != nil && r.GetBody != nil {
		sent, err := r.GetBody()
		if err != nil {
			return nil, err
		}
		body, _ := io.ReadAll(sent)
		c.d.check(c.t, pattern+" request", schema, body)
	}
	for name := range r.URL.Query() {
		known := false
		parameters, _ := operation["parameters"].([]any)
		for _, p := range parameters {
			p := c.d.resolve(p)
			known = known || (p["in"] == "query" && p["name"] == name)
		}
		if !known {
			c.t.Errorf("openapi.json: %s has no parameter %s", pattern, name)
		}
	}
	return res, nil
}

// CloseIdleConnections is how httptest.Server.Close lets go of its client.
func (c *documentedTransport) CloseIdleConnections() {
	if t, ok := c.RoundTripper.(interface{ CloseIdleConnections() }); ok {
		t.CloseIdleConnections()
	}
}

// The check above finds what is wrong: without this, a check that finds nothing would look like a document that is
// right.
func TestDocumentedFindsWhatIsWrong(t *testing.T) {
	d := openAPI()
	const id, at = "6f0c9a8e-1b2c-4d3e-8f4a-5b6c7d8e9f01", "2026-11-16T10:00:00Z"
	for _, tc := range []struct{ schema, value, fault string }{
		{"Habit", `{"total":1,"streak":1,"best":1}`, ""},
		{"Habit", `{"total":1,"streak":1}`, "best is missing"},
		{"Habit", `{"total":1,"streak":1,"best":1,"worst":0}`, "worst is not documented"},
		{"Habit", `{"total":1.5,"streak":1,"best":1}`, "total is not an integer"},
		{"Habit", `null`, "is null"},
		{"Recurrence", `null`, ""},
		{"Recurrence", `{"unit":"Day","interval":1}`, "unit is not one of"},
		{"InvitationOwner", `{"username":"anna","name":null}`, "name is null"},
		{"Project", `{"id":"` + id + `","space_id":"` + id + `","name":"Tesi","icon":"school","updated_at":"` + at + `","revision":1}`, ""},
		{"Project", `{"id":"` + id + `","space_id":"` + id + `","name":"Tesi","icon":null,"updated_at":"` + at + `","revision":1}`, ""},
		{"Project", `{"id":"` + id + `","space_id":"` + id + `","name":"Tesi","updated_at":"` + at + `","revision":1}`, "icon is missing"},
		{"Project", `{"id":"1","space_id":"` + id + `","name":"Tesi","icon":null,"updated_at":"` + at + `","revision":1}`, "id is not a uuid"},
		{"Project", `{"id":"` + id + `","space_id":"` + id + `","name":"Tesi","icon":null,"updated_at":"today","revision":1}`, "updated_at is not a date-time"},
		{"AgentSpaces", `{"spaces":[{"id":"` + id + `"}]}`, "spaces[0].name is missing"},
		{"Invitation", `{"id":"` + id + `","status":"pending","created_at":"` + at + `","expires_at":"` + at + `","accepted_by":null,"accepted_at":null}`, ""},
	} {
		var v any
		if err := json.Unmarshal([]byte(tc.value), &v); err != nil {
			t.Fatal(err)
		}
		faults := strings.Join(d.faults(map[string]any{"$ref": "#/components/schemas/" + tc.schema}, v, ""), "; ")
		if (tc.fault == "") != (faults == "") || !strings.Contains(faults, tc.fault) {
			t.Errorf("%s %s: %q, want %q", tc.schema, tc.value, faults, tc.fault)
		}
	}
}

// ---- the document

type openAPIDocument struct {
	root map[string]any
	// operations are by the pattern net/http has for them ("GET /v1/spaces/{space}"), which mux finds.
	operations map[string]map[string]any
	mux        *http.ServeMux
}

var openAPI = sync.OnceValue(func() *openAPIDocument {
	b, err := os.ReadFile("openapi.json")
	if err != nil {
		panic(err)
	}
	d := &openAPIDocument{operations: map[string]map[string]any{}, mux: http.NewServeMux()}
	if err := json.Unmarshal(b, &d.root); err != nil {
		panic(err)
	}
	for path, item := range node(d.root["paths"]) {
		for method, operation := range node(item) {
			pattern := strings.ToUpper(method) + " " + path
			d.operations[pattern] = node(operation)
			d.mux.HandleFunc(pattern, func(http.ResponseWriter, *http.Request) {})
		}
	}
	return d
})

// resolve is an object of the document, or the one its $ref names; nil when there is none.
func (d *openAPIDocument) resolve(v any) map[string]any {
	o := node(v)
	ref, ok := o["$ref"].(string)
	if !ok {
		return o
	}
	var at any = d.root
	for _, name := range strings.Split(strings.TrimPrefix(ref, "#/"), "/") {
		at = node(at)[name]
	}
	return node(at)
}

// jsonSchema is the schema of the JSON of a request or of an answer; nil when it has none.
func jsonSchema(message map[string]any) map[string]any {
	return node(node(node(message["content"])["application/json"])["schema"])
}

func (d *openAPIDocument) check(t *testing.T, what string, schema map[string]any, body []byte) {
	if schema == nil {
		return
	}
	var v any
	decoder := json.NewDecoder(bytes.NewReader(body))
	if err := decoder.Decode(&v); err != nil {
		t.Errorf("openapi.json: %s is not JSON: %v", what, err)
		return
	}
	for _, fault := range d.faults(schema, v, "") {
		t.Errorf("openapi.json: %s: %s", what, fault)
	}
}

// faults says where a value is not of a schema, with the words of OpenAPI 3.0 the document uses. An object has only
// the properties its schema names, unless the schema says what others are.
func (d *openAPIDocument) faults(s map[string]any, v any, at string) []string {
	s = d.resolve(s)
	if all, ok := s["allOf"].([]any); ok {
		var out []string
		for _, part := range all {
			out = append(out, d.faults(node(part), v, at)...)
		}
		return out
	}
	if v == nil {
		if null, _ := s["nullable"].(bool); null {
			return nil
		}
		return []string{at + " is null"}
	}
	fault := func(format string, args ...any) []string {
		return []string{strings.TrimPrefix(at+" ", " ") + fmt.Sprintf(format, args...)}
	}
	if list, ok := s["enum"].([]any); ok {
		known := false
		for _, e := range list {
			known = known || e == v
		}
		if !known {
			return fault("is not one of %v: %v", list, v)
		}
	}
	switch s["type"] {
	case "string":
		text, ok := v.(string)
		if !ok {
			return fault("is not a string: %v", v)
		}
		if format, ok := formats[fmt.Sprint(s["format"])]; ok && !format(text) {
			return fault("is not a %v: %s", s["format"], text)
		}
	case "boolean":
		if _, ok := v.(bool); !ok {
			return fault("is not a boolean: %v", v)
		}
	case "integer":
		if n, ok := v.(float64); !ok || n != float64(int64(n)) {
			return fault("is not an integer: %v", v)
		}
	case "array":
		list, ok := v.([]any)
		if !ok {
			return fault("is not an array: %v", v)
		}
		var out []string
		for i, x := range list {
			out = append(out, d.faults(node(s["items"]), x, fmt.Sprintf("%s[%d]", at, i))...)
		}
		return out
	case "object":
		o, ok := v.(map[string]any)
		if !ok {
			return fault("is not an object: %v", v)
		}
		var out []string
		inside := func(name string) string { return strings.TrimPrefix(at+"."+name, ".") }
		required, _ := s["required"].([]any)
		for _, name := range required {
			if _, ok := o[name.(string)]; !ok {
				out = append(out, inside(name.(string))+" is missing")
			}
		}
		properties := node(s["properties"])
		for name, x := range o {
			switch other := s["additionalProperties"].(type) {
			case map[string]any:
				if properties[name] == nil {
					out = append(out, d.faults(other, x, inside(name))...)
					continue
				}
			case bool:
				if other && properties[name] == nil {
					continue
				}
			}
			if properties[name] == nil {
				if len(s) > 1 { // {"type": "object"} alone is any object
					out = append(out, inside(name)+" is not documented")
				}
				continue
			}
			out = append(out, d.faults(node(properties[name]), x, inside(name))...)
		}
		return out
	}
	return nil
}

var uuidFormat = regexp.MustCompile(`^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$`)

var formats = map[string]func(string) bool{
	"uuid":      uuidFormat.MatchString,
	"date-time": func(s string) bool { _, err := time.Parse(time.RFC3339, s); return err == nil },
	"date":      func(s string) bool { _, err := time.Parse(time.DateOnly, s); return err == nil },
}

// node is a part of the document that is an object, or nil.
func node(v any) map[string]any {
	o, _ := v.(map[string]any)
	return o
}
