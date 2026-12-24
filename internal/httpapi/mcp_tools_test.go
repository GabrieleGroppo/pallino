package httpapi

import (
	"reflect"
	"strings"
	"testing"
)

// The tools are the routes of a key, all of them, and their arguments are the fields those routes read.
//
//   - Every route of agentHandlers has a tool, and every tool a route that exists; no two tools have the same name.
//   - Every segment of a route's path is a required argument.
//   - The arguments sent in a body are the fields of its DTO, none missing and none unknown (pallino_complete_task is
//     a shorter way to one of them, so it may have fewer).
func TestToolsAreTheRoutesOfAKey(t *testing.T) {
	handlers := (&API{}).agentHandlers()
	bodies := map[string]any{
		"POST /v1/agent/spaces/{space}/projects": agentProjectRequest{}, "PATCH /v1/agent/projects/{project}": agentProjectRequest{},
		"POST /v1/agent/spaces/{space}/notes": agentNoteCreate{}, "PATCH /v1/agent/notes/{note}": agentNotePatch{},
		"POST /v1/agent/spaces/{space}/tasks": agentTaskFields{}, "PATCH /v1/agent/tasks/{task}": agentTaskPatch{},
	}
	reached, names := map[string]bool{}, map[string]bool{}
	for _, tool := range mcpTools() {
		if handlers[tool.route] == nil {
			t.Errorf("%s: no route %s", tool.name, tool.route)
		}
		if names[tool.name] || !strings.HasPrefix(tool.name, "pallino_") {
			t.Errorf("%s: name repeated, or without its prefix", tool.name)
		}
		names[tool.name], reached[tool.route] = true, true

		arguments, required := map[string]bool{}, map[string]bool{}
		for _, p := range tool.params {
			if arguments[p.name] {
				t.Errorf("%s: argument %s twice", tool.name, p.name)
			}
			arguments[p.name], required[p.name] = true, p.required
		}
		for _, segment := range pathSegment.FindAllStringSubmatch(tool.route, -1) {
			if !required[segment[1]+"_id"] {
				t.Errorf("%s: %s_id is not a required argument", tool.name, segment[1])
			}
			delete(arguments, segment[1]+"_id")
		}
		dto, hasBody := bodies[tool.route]
		if !hasBody {
			continue
		}
		fields := jsonFields(reflect.TypeOf(dto))
		for name := range arguments {
			if _, ok := fields[name]; !ok {
				t.Errorf("%s: %T has no field %s", tool.name, dto, name)
			}
		}
		for name := range fields {
			// A new project has no revision to compare: the field is there for the other route.
			if !arguments[name] && tool.name != "pallino_complete_task" && (tool.name != "pallino_create_project" || name != "revision") {
				t.Errorf("%s: no argument for %T's %s", tool.name, dto, name)
			}
		}
	}
	for route := range handlers {
		if !reached[route] {
			t.Errorf("%s has no tool", route)
		}
	}
}
