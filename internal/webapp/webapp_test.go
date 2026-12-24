package webapp

import (
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func build(t *testing.T) string {
	t.Helper()
	dir := t.TempDir()
	write := func(name, text string) {
		p := filepath.Join(dir, filepath.FromSlash(name))
		if err := os.MkdirAll(filepath.Dir(p), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(p, []byte(text), 0o644); err != nil {
			t.Fatal(err)
		}
	}
	write("index.html", "<!doctype html><title>Pallino</title>")
	write("service-worker.js", "self.x = 1")
	write("manifest.webmanifest", "{}")
	write("_app/immutable/entry/start.abc123.js", "export {}")
	write("_app/immutable/assets/sqlite3.wasm", "\x00asm")
	write("icons/icon-192.png", "png")
	write(".env", "SECRET=1")
	write(".git/config", "[core]")
	write(".well-known/assetlinks.json", "[]")
	return dir
}

func get(t *testing.T, h http.Handler, method, target string) *httptest.ResponseRecorder {
	t.Helper()
	w := httptest.NewRecorder()
	h.ServeHTTP(w, httptest.NewRequest(method, target, nil))
	return w
}

// The app's files as they are, its page for every path of the app, and the right caching for each.
func TestServesTheBuild(t *testing.T) {
	h, err := New(build(t))
	if err != nil {
		t.Fatal(err)
	}
	cases := []struct {
		target, body, cache, contentType string
		status                           int
	}{
		{"/", "<!doctype html>", "no-cache", "text/html; charset=utf-8", 200},
		{"/tasks", "<!doctype html>", "no-cache", "text/html; charset=utf-8", 200},
		{"/note/6f0c9a1e-0000-4000-8000-000000000000", "<!doctype html>", "no-cache", "text/html; charset=utf-8", 200},
		{"/invite", "<!doctype html>", "no-cache", "text/html; charset=utf-8", 200},
		{"/service-worker.js", "self.x", "no-cache", "text/javascript; charset=utf-8", 200},
		{"/manifest.webmanifest", "{}", "no-cache", "application/manifest+json", 200},
		{"/_app/immutable/entry/start.abc123.js", "export", "public, max-age=31536000, immutable", "text/javascript; charset=utf-8", 200},
		{"/_app/immutable/assets/sqlite3.wasm", "\x00asm", "public, max-age=31536000, immutable", "application/wasm", 200},
		// a missing script is not the page
		{"/_app/immutable/entry/gone.js", "", "", "", 404},
		// no way out of the directory, no listing of it
		{"/../../etc/passwd", "", "", "", 400},
		{"/icons/", "<!doctype html>", "no-cache", "text/html; charset=utf-8", 200},
		// hidden files left next to a build are not served
		{"/.env", "", "", "", 404},
		{"/.git/config", "<!doctype html>", "no-cache", "text/html; charset=utf-8", 200}, // the app, not the file
		{"/.git", "", "", "", 404},
		// but .well-known is public by definition (App Links, for instance)
		{"/.well-known/assetlinks.json", "[]", "no-cache", "application/json", 200},
	}
	for _, c := range cases {
		w := get(t, h, http.MethodGet, c.target)
		if w.Code != c.status {
			t.Errorf("%s: status %d, want %d", c.target, w.Code, c.status)
			continue
		}
		if c.status != 200 {
			continue
		}
		if !strings.HasPrefix(w.Body.String(), c.body) || w.Header().Get("Cache-Control") != c.cache || w.Header().Get("Content-Type") != c.contentType {
			t.Errorf("%s: %q, cache %q, type %q", c.target, w.Body.String(), w.Header().Get("Cache-Control"), w.Header().Get("Content-Type"))
		}
		if w.Header().Get("X-Content-Type-Options") != "nosniff" || w.Header().Get("X-Frame-Options") != "DENY" {
			t.Errorf("%s: security headers missing", c.target)
		}
	}
	if w := get(t, h, http.MethodPost, "/tasks"); w.Code != http.StatusMethodNotAllowed {
		t.Errorf("POST: %d", w.Code)
	}
	if w := get(t, h, http.MethodHead, "/tasks"); w.Code != 200 || w.Body.Len() != 0 {
		t.Errorf("HEAD: %d %q", w.Code, w.Body.String())
	}
}

// A WEB_DIR without a build fails at start.
func TestRefusesADirectoryWithoutTheApp(t *testing.T) {
	if _, err := New(t.TempDir()); err == nil {
		t.Fatal("accepted a directory without index.html")
	}
	if _, err := New(filepath.Join(t.TempDir(), "missing")); err == nil {
		t.Fatal("accepted a missing directory")
	}
}

// The API keeps its paths, JSON 404s included; the app has the rest.
func TestRoutes(t *testing.T) {
	web, err := New(build(t))
	if err != nil {
		t.Fatal(err)
	}
	api := http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { w.Header().Set("X-From", "api"); w.WriteHeader(404) })
	h := Routes(api, web)
	for _, p := range []string{"/v1/sync", "/v1/nothing", "/v1", "/health/ready", "/mcp", "/.well-known/oauth-protected-resource/mcp", "/.well-known/oauth-authorization-server"} {
		if w := get(t, h, http.MethodGet, p); w.Header().Get("X-From") != "api" {
			t.Errorf("%s did not reach the API", p)
		}
	}
	for _, p := range []string{"/", "/tasks", "/invite", "/v1x", "/healthz", "/mcpx"} {
		if w := get(t, h, http.MethodGet, p); w.Header().Get("X-From") == "api" || w.Code != 200 {
			t.Errorf("%s did not reach the app: %d", p, w.Code)
		}
	}
	if Routes(api, nil) == nil {
		t.Fatal("no handler without the app")
	}
}
