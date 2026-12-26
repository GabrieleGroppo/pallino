package httpapi

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"mime"
	"net/http"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

func decodeJSON(w http.ResponseWriter, r *http.Request, dst any) bool {
	return decodeJSONUpTo(w, r, dst, 16)
}

// decodeJSONUpTo reads one JSON object of at most limitKiB KiB.
func decodeJSONUpTo(w http.ResponseWriter, r *http.Request, dst any, limitKiB int64) bool {
	return decodeJSONBytes(w, r, dst, limitKiB*1024)
}

// decodeJSONBytes reads one JSON object of at most limit bytes.
func decodeJSONBytes(w http.ResponseWriter, r *http.Request, dst any, limit int64) bool {
	contentType, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if err != nil || contentType != "application/json" {
		writeError(w, 415, "unsupported_media_type", "Content-Type must be application/json")
		return false
	}
	r.Body = http.MaxBytesReader(w, r.Body, limit)
	decoder := json.NewDecoder(r.Body)
	decoder.DisallowUnknownFields()
	if err := decoder.Decode(dst); err != nil {
		decodeError(w, err, limit)
		return false
	}
	if err := decoder.Decode(new(any)); err != io.EOF {
		decodeError(w, err, limit)
		return false
	}
	return true
}

func decodeError(w http.ResponseWriter, err error, limit int64) {
	var tooLarge *http.MaxBytesError
	if errors.As(err, &tooLarge) {
		writeError(w, 413, "body_too_large", fmt.Sprintf("request body exceeds %d bytes", limit))
		return
	}
	writeError(w, 400, "invalid_json", "expected one JSON object with supported fields")
}

func writeJSON(w http.ResponseWriter, status int, body any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(body)
}

func writeError(w http.ResponseWriter, status int, code, message string) {
	writeJSON(w, status, map[string]any{"error": map[string]string{"code": code, "message": message}})
}

func unauthorized(w http.ResponseWriter) {
	w.Header().Set("WWW-Authenticate", `Bearer realm="pallino"`)
	writeError(w, 401, "unauthorized", "valid bearer token required")
}

func invalidCredentials(w http.ResponseWriter) {
	writeError(w, 401, "invalid_credentials", "invalid username, email or password")
}

func (a *API) internalError(w http.ResponseWriter, operation string) {
	// Database error strings can contain user input; keep them out of logs.
	a.logger.Error("request failed", "operation", operation)
	writeError(w, 500, "internal_error", "an internal error occurred")
}

func cloudError(w http.ResponseWriter, err error) {
	status, code := 500, "internal_error"
	var reset cloud.ResetRequired
	if errors.As(err, &reset) {
		// The client keeps its data, forgets cursor and bases, and syncs from zero with this epoch.
		writeJSON(w, 409, map[string]any{"error": map[string]string{"code": "reset_required", "message": "reset_required"}, "epoch": reset.Epoch})
		return
	}
	if errors.Is(err, cloud.ErrUnauthorized) {
		unauthorized(w)
		return
	}
	var invalid cloud.InvalidField
	if errors.As(err, &invalid) {
		// A request of an API key is told which field it got wrong: a program, or a model, can fix it.
		writeJSON(w, 400, map[string]any{"error": map[string]string{"code": "invalid_input", "message": invalid.Error(), "field": invalid.Field}})
		return
	}
	for _, r := range refusals {
		if errors.Is(err, r.err) {
			status, code = r.status, r.code
			break
		}
	}
	writeError(w, status, code, code)
}

// refusals is how each refusal of the domain reads over HTTP: the error table of docs/API.md. ErrUnauthorized
// and ResetRequired have answers of their own in cloudError.
var refusals = []struct {
	err    error
	status int
	code   string
}{
	{cloud.ErrForbidden, 403, "forbidden"},
	{cloud.ErrNotFound, 404, "not_found"},
	{cloud.ErrConflict, 409, "conflict"},
	{cloud.ErrInvalid, 400, "invalid_input"},
	{cloud.ErrGone, 410, "gone"},
	{cloud.ErrAlreadyMember, 409, "already_member"},
	{cloud.ErrSpaceFull, 409, "space_full"},
	{cloud.ErrTooLarge, 413, "blob_too_large"},
	{cloud.ErrQuota, 413, "quota_exceeded"},
	{cloud.ErrHashMismatch, 400, "hash_mismatch"},
	{cloud.ErrUnsupportedMedia, 415, "unsupported_media_type"},
	{cloud.ErrDisabled, 503, "disabled"},
	{cloud.ErrTooManyKeys, 409, "too_many_keys"},
	{cloud.ErrNameTaken, 409, "name_taken"},
	{cloud.ErrNotImplemented, 501, "not_implemented"},
}

// isDomainError tells a refusal, which is an answer, from a failure, which is logged.
func isDomainError(err error) bool {
	var reset cloud.ResetRequired
	if errors.As(err, &reset) || errors.Is(err, cloud.ErrUnauthorized) {
		return true
	}
	for _, r := range refusals {
		if errors.Is(err, r.err) {
			return true
		}
	}
	return false
}
