package httpapi

import (
	"encoding/json"
	"go/ast"
	"go/parser"
	"go/token"
	"io"
	"log/slog"
	"net/http/httptest"
	"os"
	"reflect"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/version"
)

// documentNode is the OpenAPI document, or a part of it.
type documentNode = map[string]any

func readDocument(t *testing.T) documentNode {
	t.Helper()
	b, err := os.ReadFile("openapi.json")
	if err != nil {
		t.Fatal(err)
	}
	var d documentNode
	if err := json.Unmarshal(b, &d); err != nil {
		t.Fatal(err)
	}
	return d
}

// The routes of the code, and those of the document.
//
// A route is a pattern of net/http in the sources of this package: "METHOD /path", as a whole string.
//   - Every route is an operation of the document, and every operation a route. HEAD is the route of its GET.
//   - Every operation has an operationId of its own.
func TestOpenAPIHasEveryRoute(t *testing.T) {
	pattern := regexp.MustCompile(`^(GET|POST|PUT|PATCH|DELETE) (/\S*)$`)
	code := map[string]bool{}
	entries, err := os.ReadDir(".")
	if err != nil {
		t.Fatal(err)
	}
	for _, e := range entries {
		if !strings.HasSuffix(e.Name(), ".go") || strings.HasSuffix(e.Name(), "_test.go") {
			continue
		}
		file, err := parser.ParseFile(token.NewFileSet(), e.Name(), nil, 0)
		if err != nil {
			t.Fatal(err)
		}
		ast.Inspect(file, func(n ast.Node) bool {
			if lit, ok := n.(*ast.BasicLit); ok && lit.Kind == token.STRING {
				if s, err := strconv.Unquote(lit.Value); err == nil && pattern.MatchString(s) {
					code[s] = true
				}
			}
			return true
		})
	}
	if len(code) < 50 {
		t.Fatalf("only %d routes found in the sources: the way they are registered changed", len(code))
	}

	documented, ids := map[string]bool{}, map[string]string{}
	for path, item := range readDocument(t)["paths"].(documentNode) {
		for method, op := range item.(documentNode) {
			name := strings.ToUpper(method) + " " + path
			id, _ := op.(documentNode)["operationId"].(string)
			if id == "" || ids[id] != "" {
				t.Errorf("%s: operationId %q is empty or also %s's", name, id, ids[id])
			}
			ids[id] = name
			if method == "head" {
				if !code["GET "+path] {
					t.Errorf("%s is documented and has no GET", name)
				}
				continue
			}
			documented[name] = true
		}
	}
	for route := range code {
		if !documented[route] {
			t.Errorf("%s is not in openapi.json", route)
		}
	}
	for route := range documented {
		if !code[route] {
			t.Errorf("%s is in openapi.json and not in the code", route)
		}
	}
}

// The fields of the document are those of the DTOs.
//
// Each schema has the properties of its DTO, by name and JSON type. What a request accepts is closed
// (additionalProperties false: an unknown field is 400). In an answer a field without omitempty is required, one
// with it is not, and a pointer that is always written may be null.
func TestOpenAPIHasTheFieldsOfTheDTOs(t *testing.T) {
	requests := map[string]any{
		"RegisterRequest": registerRequest{}, "LoginRequest": loginRequest{}, "ProfileRequest": profileRequest{}, "PasswordRequest": passwordRequest{},
		"ForgotPasswordRequest": forgotPasswordRequest{}, "ResetPasswordRequest": resetPasswordRequest{},
		"DeleteAccountRequest": deleteAccountRequest{}, "RefreshRequest": refreshRequest{}, "SpaceCreate": spaceInput{}, "SpaceUpdate": spaceInput{},
		"SpaceState": syncSpaceDTO{}, "SpaceLookInput": lookInput{}, "SpacesSyncRequest": syncRequestDTO{}, "InvitationTokenRequest": invitationTokenRequest{},
		"InvitationAcceptRequest": invitationAcceptRequest{}, "MemberNameRequest": memberNameRequest{}, "BlobRef": blobRefDTO{}, "ProjectInput": projectInput{},
		"NoteTextInput": noteTextInput{}, "NoteInput": noteInput{}, "TaskInput": taskInput{}, "DeletionInput": deletionInput{}, "SyncRequest": roundRequest{},
		"KeyGrant": keyGrantDTO{}, "KeyCreateRequest": createKeyRequest{}, "KeyUpdateRequest": updateKeyRequest{}, "AgentProjectCreate": agentProjectRequest{},
		"AgentProjectRename": agentProjectRequest{}, "AgentNoteCreate": agentNoteCreate{}, "AgentNotePatch": agentNotePatch{}, "Recurrence": agentRecurrenceDTO{},
		"AgentTaskCreate": agentTaskFields{}, "AgentTaskPatch": agentTaskPatch{},
	}
	// Fields a DTO shared by two routes has for the other one: they are accepted, and not read.
	unread := map[string]string{"SpaceCreate": "version", "AgentProjectCreate": "revision"}
	answers := map[string]any{
		"Limits": limitsDTO{}, "SyncCapabilities": syncCapabilitiesDTO{}, "AgentCapabilities": agentCapabilitiesDTO{}, "Capabilities": capabilitiesDTO{},
		"User": userDTO{}, "Tokens": tokensDTO{}, "Login": loginResponseDTO{}, "SpaceMember": spaceMemberDTO{}, "Space": spaceDTO{}, "SpaceLook": lookDTO{}, "SpaceTombstone": tombstoneDTO{},
		"SpacesSync": syncResponseDTO{}, "InvitationCreated": invitationCreatedDTO{}, "Invitation": invitationDTO{}, "InvitationOwner": previewOwnerDTO{},
		"InvitationPreview": invitationPreviewDTO{}, "Member": memberDTO{}, "Project": projectDTO{}, "NoteText": noteTextDTO{}, "Note": noteDTO{}, "Task": taskDTO{},
		"Deletion": deletionDTO{}, "Outcome": roundOutcomeDTO{}, "SyncResponse": roundResponse{}, "VersionAuthor": versionAuthorDTO{}, "NoteVersion": noteVersionDTO{},
		"RestoredNote": restoredNoteDTO{}, "Key": keyDTO{}, "KeyCreated": keyCreatedDTO{}, "AgentMember": agentMemberDTO{}, "AgentSpace": agentSpaceDTO{},
		"AgentProject": agentProjectDTO{}, "AgentNote": agentNoteDTO{}, "Habit": agentHabitDTO{}, "AgentTask": agentTaskDTO{},
	}
	// No DTO of their own: the error, the health checks, a listing's wrapper, the push token.
	bare := []string{"Error", "Live", "Ready", "AgentSpaces", "AgentProjects", "AgentNotes", "AgentTasks", "DeviceRequest"}

	schemas := readDocument(t)["components"].(documentNode)["schemas"].(documentNode)
	for name := range schemas {
		if requests[name] == nil && answers[name] == nil && !has(bare, name) {
			t.Errorf("%s has no DTO in this test", name)
		}
	}
	check := func(name string, dto any, answer bool) {
		schema, ok := schemas[name].(documentNode)
		if !ok {
			t.Errorf("%s is not in openapi.json", name)
			return
		}
		properties := schema["properties"].(documentNode)
		required := stringsOf(schema["required"])
		fields := jsonFields(reflect.TypeOf(dto))
		for field := range properties {
			if _, ok := fields[field]; !ok {
				t.Errorf("%s.%s is not in %T", name, field, dto)
			}
		}
		if !answer && schema["additionalProperties"] != false {
			t.Errorf("%s accepts fields the server refuses", name)
		}
		for field, f := range fields {
			raw, ok := properties[field].(documentNode)
			if !ok {
				if unread[name] != field {
					t.Errorf("%s.%s, of %T, is not in openapi.json", name, field, dto)
				}
				continue
			}
			property := resolved(schemas, raw)
			if got, want := property["type"], jsonType(f.typ); got != want {
				t.Errorf("%s.%s is %v in openapi.json and %s in %T", name, field, got, want, dto)
			}
			if !answer {
				continue
			}
			if has(required, field) == f.omitempty {
				t.Errorf("%s.%s: required %v, omitempty %v", name, field, has(required, field), f.omitempty)
			}
			null, _ := property["nullable"].(bool)
			if want := f.typ.Kind() == reflect.Pointer && !f.omitempty; null != want {
				t.Errorf("%s.%s: nullable %v, want %v", name, field, null, want)
			}
		}
	}
	for name, dto := range requests {
		check(name, dto, false)
	}
	for name, dto := range answers {
		check(name, dto, true)
	}
}

// Everything a $ref names is there, and everything of components is named by something.
func TestOpenAPIRefs(t *testing.T) {
	d := readDocument(t)
	named := map[string]bool{}
	var walk func(v any)
	walk = func(v any) {
		switch v := v.(type) {
		case documentNode:
			if ref, ok := v["$ref"].(string); ok {
				named[ref] = true
			}
			for _, x := range v {
				walk(x)
			}
		case []any:
			for _, x := range v {
				walk(x)
			}
		}
	}
	walk(d)
	components := d["components"].(documentNode)
	for _, kind := range []string{"schemas", "parameters", "responses"} {
		for name := range components[kind].(documentNode) {
			ref := "#/components/" + kind + "/" + name
			if !named[ref] {
				t.Errorf("%s is used by nothing", ref)
			}
			delete(named, ref)
		}
	}
	for ref := range named {
		t.Errorf("%s is missing", ref)
	}
}

// GET /v1/api is the document, to anyone, with the version of the server that answers.
func TestOpenAPIIsServed(t *testing.T) {
	response := httptest.NewRecorder()
	New(nil, slog.New(slog.NewTextHandler(io.Discard, nil))).ServeHTTP(response, httptest.NewRequest("GET", "/v1/api", nil))
	var d struct {
		OpenAPI string
		Info    struct{ Version string }
	}
	if err := json.Unmarshal(response.Body.Bytes(), &d); err != nil {
		t.Fatal(err)
	}
	if response.Code != 200 || response.Header().Get("Content-Type") != "application/json" || d.OpenAPI != "3.0.3" || d.Info.Version != version.String() {
		t.Fatalf("status %d, %s, %+v, want 3.0.3 and %s", response.Code, response.Header().Get("Content-Type"), d, version.String())
	}
}

// ---- helpers

func has(list []string, s string) bool {
	for _, v := range list {
		if v == s {
			return true
		}
	}
	return false
}

func stringsOf(v any) []string {
	list, _ := v.([]any)
	out := make([]string, 0, len(list))
	for _, x := range list {
		out = append(out, x.(string))
	}
	sort.Strings(out)
	return out
}

// resolved is a schema, or the one its $ref, alone or in an allOf of one, names.
func resolved(schemas documentNode, s documentNode) documentNode {
	if all, ok := s["allOf"].([]any); ok && len(all) == 1 {
		s = all[0].(documentNode)
	}
	if ref, ok := s["$ref"].(string); ok {
		s, _ = schemas[strings.TrimPrefix(ref, "#/components/schemas/")].(documentNode)
	}
	return s
}

type jsonField struct {
	typ       reflect.Type
	omitempty bool
}

// jsonFields are the fields of a DTO as JSON names them, with those of the structs it embeds.
func jsonFields(t reflect.Type) map[string]jsonField {
	out := map[string]jsonField{}
	for i := range t.NumField() {
		f := t.Field(i)
		if f.Anonymous {
			for name, v := range jsonFields(f.Type) {
				out[name] = v
			}
			continue
		}
		name, rest, _ := strings.Cut(f.Tag.Get("json"), ",")
		out[name] = jsonField{f.Type, rest == "omitempty"}
	}
	return out
}

// jsonType is the JSON type a Go field is written as, or read from.
func jsonType(t reflect.Type) string {
	if t.Kind() == reflect.Pointer {
		return jsonType(t.Elem())
	}
	if t == reflect.TypeOf(time.Time{}) {
		return "string"
	}
	if t == reflect.TypeOf(json.RawMessage{}) {
		return "object"
	}
	if t.Kind() == reflect.Struct && strings.HasPrefix(t.Name(), "optional[") {
		v, _ := t.FieldByName("V")
		return jsonType(v.Type)
	}
	switch t.Kind() {
	case reflect.String:
		return "string"
	case reflect.Bool:
		return "boolean"
	case reflect.Int, reflect.Int64:
		return "integer"
	case reflect.Slice:
		return "array"
	}
	return "object"
}
