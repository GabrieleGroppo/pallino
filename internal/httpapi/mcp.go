package httpapi

import (
	"bytes"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"mime"
	"net/http"
	"net/url"
	"regexp"
	"slices"
	"strings"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/version"
)

// The MCP server (docs/API.md, "Server MCP"): POST /mcp, where an AI client uses Pallino with an API key. It is
// Streamable HTTP without sessions: a JSON-RPC message in, one JSON answer out, and nothing kept between the two.
//
// It speaks both eras of the protocol. A client of 2026-07-28 says its version in every request (_meta and headers);
// an earlier one opens with `initialize`, which here only answers which version to speak.
//
// A tool is a route of /v1/agent/... (mcp_tools.go): its handler is called in this process with the caller's key, so
// what a key may do, what a field accepts and what a refusal is are decided there, once.
//
// The idea and the set of tools come from pallino-mcp by Alessandro Gorla (THIRD_PARTY_NOTICES.md).

const mcpModern = "2026-07-28"

// mcpVersions are the protocol versions spoken, newest first; all but mcpModern open with initialize.
var mcpVersions = []string{mcpModern, "2025-11-25", "2025-06-18", "2025-03-26"}

// The errors of JSON-RPC, then those of MCP.
const (
	rpcParseError     = -32700
	rpcInvalidRequest = -32600
	rpcNoMethod       = -32601
	rpcInvalidParams  = -32602
	mcpHeaderMismatch = -32020
	mcpNoVersion      = -32022
)

type rpcRequest struct {
	JSONRPC string          `json:"jsonrpc"`
	ID      json.RawMessage `json:"id"`
	Method  string          `json:"method"`
	Params  json.RawMessage `json:"params"`
}

type rpcError struct {
	Code    int    `json:"code"`
	Message string `json:"message"`
	Data    any    `json:"data,omitempty"`
}

type rpcResponse struct {
	JSONRPC string          `json:"jsonrpc"`
	ID      json.RawMessage `json:"id,omitempty"`
	Result  any             `json:"result,omitempty"`
	Error   *rpcError       `json:"error,omitempty"`
}

// mcpParams are the params this server reads, of any method.
type mcpParams struct {
	Name            string                     `json:"name"`
	Arguments       map[string]json.RawMessage `json:"arguments"`
	ProtocolVersion string                     `json:"protocolVersion"`
	Meta            struct {
		Version      string          `json:"io.modelcontextprotocol/protocolVersion"`
		Capabilities json.RawMessage `json:"io.modelcontextprotocol/clientCapabilities"`
	} `json:"_meta"`
}

// mcpServer is what POST /mcp needs, made once.
type mcpServer struct {
	api      *API
	handlers map[string]http.HandlerFunc
	tools    map[string]mcpTool
	listed   []map[string]any
}

func (a *API) mcpRoutes(mux *http.ServeMux) {
	s := &mcpServer{api: a, handlers: a.agentHandlers(), tools: map[string]mcpTool{}}
	for _, t := range mcpTools() {
		s.tools[t.name] = t
		s.listed = append(s.listed, t.definition())
	}
	mux.HandleFunc("POST /mcp", a.limited(a.apiLimiter, false, s.serve))
}

// serve: POST /mcp. In order: 403 for a page of another origin; 401 without a key; 415 and 413; 400 for what is not
// a request of the protocol; 202 for a notification; then the answer of the method, 401 if the key is not valid.
func (s *mcpServer) serve(w http.ResponseWriter, r *http.Request) {
	if !s.originAllowed(r) {
		writeError(w, 403, "forbidden", "origin not allowed")
		return
	}
	key := apiKey(r)
	if key == "" {
		unauthorized(w)
		return
	}
	if contentType, _, err := mime.ParseMediaType(r.Header.Get("Content-Type")); err != nil || contentType != "application/json" {
		writeError(w, 415, "unsupported_media_type", "Content-Type must be application/json")
		return
	}
	// The largest message is a note's, inside its envelope.
	limit := s.api.noteBodyBytes() + 64<<10
	body, err := io.ReadAll(http.MaxBytesReader(w, r.Body, limit))
	if err != nil {
		decodeError(w, err, limit)
		return
	}
	var req rpcRequest
	if err := json.Unmarshal(body, &req); err != nil {
		var shape *json.UnmarshalTypeError
		if errors.As(err, &shape) {
			rpcRefuse(w, 400, nil, rpcInvalidRequest, "expected one JSON-RPC request; batches are not accepted", nil)
			return
		}
		rpcRefuse(w, 400, nil, rpcParseError, "invalid JSON", nil)
		return
	}
	if req.JSONRPC != "2.0" || req.Method == "" || !validRPCID(req.ID) {
		rpcRefuse(w, 400, nil, rpcInvalidRequest, "not a JSON-RPC 2.0 request", nil)
		return
	}
	if len(req.ID) == 0 {
		// A notification: none changes anything here.
		w.WriteHeader(http.StatusAccepted)
		return
	}
	var params mcpParams
	if len(req.Params) > 0 {
		if err := json.Unmarshal(req.Params, &params); err != nil {
			rpcRefuse(w, 400, req.ID, rpcInvalidParams, "invalid params", nil)
			return
		}
	}
	modern, fault := mcpEra(r.Header, req.Method, params)
	if fault != nil {
		rpcRefuse(w, 400, req.ID, fault.Code, fault.Message, fault.Data)
		return
	}

	if req.Method != "tools/call" {
		// A tool's route checks the key; the other methods say at once that it is not valid, so that a client
		// finds out when it connects.
		if _, err := s.api.store.KeySpaces(r.Context(), auth.TokenHash(key)); err != nil {
			s.api.refuse(w, err, "mcp")
			return
		}
	}
	var result map[string]any
	switch {
	case req.Method == "initialize" && !modern:
		result = map[string]any{"protocolVersion": negotiated(params.ProtocolVersion), "capabilities": mcpCapabilities(), "serverInfo": mcpServerInfo(), "instructions": mcpInstructions}
	case req.Method == "ping" && !modern:
		result = map[string]any{}
	case req.Method == "server/discover" && modern:
		result = cacheable(map[string]any{"supportedVersions": mcpVersions, "capabilities": mcpCapabilities(), "instructions": mcpInstructions})
	case req.Method == "tools/list":
		result = map[string]any{"tools": s.listed}
		if modern {
			cacheable(result)
		}
	case req.Method == "tools/call":
		tool, ok := s.tools[params.Name]
		if !ok {
			rpcRefuse(w, 200, req.ID, rpcInvalidParams, "unknown tool: "+params.Name, nil)
			return
		}
		if result, ok = s.call(r, tool, params.Arguments); !ok {
			unauthorized(w)
			return
		}
	default:
		status := 200
		if modern {
			status = 404
		}
		rpcRefuse(w, status, req.ID, rpcNoMethod, "method not found: "+req.Method, nil)
		return
	}
	if modern {
		result["resultType"] = "complete"
		result["_meta"] = map[string]any{"io.modelcontextprotocol/serverInfo": mcpServerInfo()}
	}
	writeJSON(w, 200, rpcResponse{JSONRPC: "2.0", ID: req.ID, Result: result})
}

func rpcRefuse(w http.ResponseWriter, status int, id json.RawMessage, code int, message string, data any) {
	writeJSON(w, status, rpcResponse{JSONRPC: "2.0", ID: id, Error: &rpcError{code, message, data}})
}

// validRPCID: absent (a notification), a string or a number.
func validRPCID(id json.RawMessage) bool {
	return len(id) == 0 || id[0] == '"' || id[0] == '-' || (id[0] >= '0' && id[0] <= '9')
}

// originAllowed: a browser says which page is calling, and only this server's pages and Claude's may. The key is
// never sent by a browser on its own; this is the check the protocol asks for against DNS rebinding.
func (s *mcpServer) originAllowed(r *http.Request) bool {
	origins := r.Header.Values("Origin")
	if len(origins) == 0 {
		return true
	}
	allowed := []string{"https://claude.ai", "https://claude.com"}
	if s.api.options.PublicURL != "" {
		allowed = append(allowed, s.api.options.PublicURL)
	}
	return len(origins) == 1 && slices.Contains(allowed, origins[0])
}

// mcpEra says whether a request is of 2026-07-28, or what is wrong with the version it speaks.
func mcpEra(h http.Header, method string, p mcpParams) (modern bool, fault *rpcError) {
	header := h.Get("MCP-Protocol-Version")
	if p.Meta.Version == "" && header != mcpModern {
		if method != "initialize" && header != "" && !slices.Contains(mcpVersions, header) {
			return false, unsupportedVersion(header)
		}
		return false, nil
	}
	mismatch := func(name string) *rpcError {
		return &rpcError{Code: mcpHeaderMismatch, Message: "Header mismatch: " + name + " is missing or is not what the body says"}
	}
	switch {
	case p.Meta.Version == "":
		return true, &rpcError{Code: rpcInvalidParams, Message: "_meta has no io.modelcontextprotocol/protocolVersion"}
	case header != p.Meta.Version:
		return true, mismatch("MCP-Protocol-Version")
	case p.Meta.Version != mcpModern:
		return true, unsupportedVersion(p.Meta.Version)
	case h.Get("Mcp-Method") != method:
		return true, mismatch("Mcp-Method")
	case method == "tools/call" && (h.Get("Mcp-Name") == "" || headerValue(h.Get("Mcp-Name")) != p.Name):
		return true, mismatch("Mcp-Name")
	case !bytes.HasPrefix(p.Meta.Capabilities, []byte("{")):
		return true, &rpcError{Code: rpcInvalidParams, Message: "_meta has no io.modelcontextprotocol/clientCapabilities"}
	}
	return true, nil
}

func unsupportedVersion(requested string) *rpcError {
	return &rpcError{Code: mcpNoVersion, Message: "Unsupported protocol version", Data: map[string]any{"supported": mcpVersions, "requested": requested}}
}

// headerValue is a mirrored header as it was before the encoding of the protocol, =?base64?...?=.
func headerValue(v string) string {
	if inner, ok := strings.CutPrefix(v, "=?base64?"); ok {
		if inner, ok = strings.CutSuffix(inner, "?="); ok {
			if b, err := base64.StdEncoding.DecodeString(inner); err == nil {
				return string(b)
			}
		}
	}
	return v
}

// negotiated is the version initialize answers: the one asked for if it is spoken here, or the newest that opens
// with initialize.
func negotiated(asked string) string {
	if asked != mcpModern && slices.Contains(mcpVersions, asked) {
		return asked
	}
	return mcpVersions[1]
}

func mcpCapabilities() map[string]any { return map[string]any{"tools": map[string]any{}} }

func mcpServerInfo() map[string]any {
	return map[string]any{"name": "pallino-cloud", "title": "Pallino", "version": version.String()}
}

// cacheable: the same for every key, until the server is updated.
func cacheable(result map[string]any) map[string]any {
	result["ttlMs"], result["cacheScope"] = 3600000, "public"
	return result
}

// ---- calling a tool

var pathSegment = regexp.MustCompile(`\{(\w+)\}`)

// call runs the tool's route with the arguments. What the route refuses is a result with isError, that the model
// reads and can put right; ok is false only when the key is not valid.
func (s *mcpServer) call(r *http.Request, tool mcpTool, arguments map[string]json.RawMessage) (result map[string]any, ok bool) {
	rest := map[string]json.RawMessage{}
	for name, value := range tool.defaults {
		rest[name] = json.RawMessage(value)
	}
	for name, value := range arguments {
		if !slices.ContainsFunc(tool.params, func(p mcpParam) bool { return p.name == name }) {
			return toolRefusal("invalid_input", name, "this tool has no such argument"), true
		}
		rest[name] = value
	}
	for _, p := range tool.params {
		if v, there := rest[p.name]; p.required && (!there || string(v) == "null") {
			return toolRefusal("invalid_input", p.name, "this argument is required"), true
		}
	}

	inner, err := http.NewRequestWithContext(r.Context(), tool.method(), "/", nil)
	if err != nil {
		return toolRefusal("internal_error", "", ""), true
	}
	inner.RemoteAddr = r.RemoteAddr
	inner.Header.Set("Authorization", r.Header.Get("Authorization"))
	for _, segment := range pathSegment.FindAllStringSubmatch(tool.route, -1) {
		name := segment[1] + "_id"
		var id string
		if json.Unmarshal(rest[name], &id) != nil || !uuidPattern.MatchString(id) {
			return toolRefusal("invalid_input", name, "expected a UUID"), true
		}
		inner.SetPathValue(segment[1], id)
		delete(rest, name)
	}
	if tool.method() == "GET" {
		query := url.Values{}
		for name, value := range rest {
			v, given, ok := queryValue(value)
			if !ok {
				return toolRefusal("invalid_input", name, "expected a single value"), true
			}
			if given {
				query.Set(name, v)
			}
		}
		inner.URL.RawQuery = query.Encode()
	} else {
		body, err := json.Marshal(rest)
		if err != nil {
			return toolRefusal("invalid_input", "", ""), true
		}
		inner.Header.Set("Content-Type", "application/json")
		inner.Body = io.NopCloser(bytes.NewReader(body))
	}

	answer := &captured{header: http.Header{}, status: 200}
	s.handlers[tool.route](answer, inner)
	switch {
	case answer.status == 401:
		return nil, false
	case answer.status == 204:
		return toolText(`{"deleted":true}`, false), true
	case answer.status >= 300:
		var e struct {
			Error struct{ Code, Field string }
		}
		_ = json.Unmarshal(answer.body.Bytes(), &e)
		return toolRefusal(e.Error.Code, e.Error.Field, ""), true
	}
	return toolText(readable(answer.body.Bytes()), false), true
}

// queryValue is a JSON string, number or boolean as a query parameter; null is as if it were not given.
func queryValue(raw json.RawMessage) (value string, given, ok bool) {
	var v any
	if err := json.Unmarshal(raw, &v); err != nil {
		return "", false, false
	}
	switch v := v.(type) {
	case nil:
		return "", false, true
	case string:
		return v, true, true
	case bool, float64:
		return string(raw), true, true
	}
	return "", false, false
}

// readable is JSON without the escapes that are there for HTML: a model has to see <!-- as it is in the note, to be
// able to write it back.
func readable(b []byte) string {
	decoder := json.NewDecoder(bytes.NewReader(b))
	decoder.UseNumber()
	var v any
	if err := decoder.Decode(&v); err != nil {
		return string(b)
	}
	var out bytes.Buffer
	encoder := json.NewEncoder(&out)
	encoder.SetEscapeHTML(false)
	if err := encoder.Encode(v); err != nil {
		return string(b)
	}
	return strings.TrimSpace(out.String())
}

func toolText(s string, isError bool) map[string]any {
	result := map[string]any{"content": []map[string]any{{"type": "text", "text": s}}}
	if isError {
		result["isError"] = true
	}
	return result
}

// mcpHints says what to do about a refusal, by its code.
var mcpHints = map[string]string{
	"forbidden":      "the API key is not granted this action in this space: see actions in pallino_list_spaces. Do not retry; tell the user.",
	"not_found":      "it does not exist, or this API key cannot read it.",
	"conflict":       "the record changed since that revision: read it again, make the change on what is there, and retry with the new revision.",
	"name_taken":     "the space already has a project with this name.",
	"body_too_large": "the text is over the server's limit.",
	"internal_error": "the server failed; try again later.",
}

func toolRefusal(code, field, hint string) map[string]any {
	if code == "" {
		code = "internal_error"
	}
	message := "Pallino refused the call: " + code
	if field != "" {
		message += " (" + field + ")"
	}
	if hint == "" {
		hint = mcpHints[code]
	}
	if hint != "" {
		message += ": " + hint
	}
	return toolText(message, true)
}

// captured is the answer of a route called in this process.
type captured struct {
	header http.Header
	status int
	body   bytes.Buffer
}

func (c *captured) Header() http.Header         { return c.header }
func (c *captured) WriteHeader(status int)      { c.status = status }
func (c *captured) Write(b []byte) (int, error) { return c.body.Write(b) }
