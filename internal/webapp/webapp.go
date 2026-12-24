// Package webapp serves Pallino's web app (pallino-web's build) next to the API, from the same origin: the app
// talks only to its own origin (its CSP's connect-src 'self'), so it needs no CORS and no cookie, and an invitation's
// link (PUBLIC_URL/invite#…) opens it.
package webapp

import (
	"errors"
	"io/fs"
	"mime"
	"net/http"
	"os"
	"path"
	"strings"
)

// The types the build has that Go's table may not know, or knows otherwise.
var types = map[string]string{
	".html":        "text/html; charset=utf-8",
	".js":          "text/javascript; charset=utf-8",
	".mjs":         "text/javascript; charset=utf-8",
	".css":         "text/css; charset=utf-8",
	".json":        "application/json",
	".webmanifest": "application/manifest+json",
	".wasm":        "application/wasm",
	".svg":         "image/svg+xml",
	".png":         "image/png",
	".ico":         "image/x-icon",
	".woff2":       "font/woff2",
	".txt":         "text/plain; charset=utf-8",
}

// Handler serves the build in dir: a file as it is, and the app's index.html for any other path that names no
// file (a single-page app: /tasks, /note/…, /invite). The hashed files under _app/immutable are cached for a year;
// everything else is asked again each time, so a new build is seen at once (its service worker decides what is
// kept offline). Files are read at each request: a new build needs no restart.
//
// dir must hold index.html; New refuses it otherwise, so that a wrong WEB_DIR fails at start, not at the first visit.
func New(dir string) (http.Handler, error) {
	info, err := os.Stat(dir)
	if err != nil || !info.IsDir() {
		return nil, errors.New("WEB_DIR is not a directory")
	}
	files := os.DirFS(dir)
	if _, err := fs.Stat(files, "index.html"); err != nil {
		return nil, errors.New("WEB_DIR has no index.html: build pallino-web (npm run build) and point WEB_DIR to its build directory")
	}
	return &handler{files: files}, nil
}

type handler struct {
	files fs.FS
}

func (h *handler) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet && r.Method != http.MethodHead {
		w.Header().Set("Allow", "GET, HEAD")
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	header := w.Header()
	header.Set("X-Content-Type-Options", "nosniff")
	header.Set("Referrer-Policy", "same-origin")
	// the page's own CSP is in its <meta> (with the hashes of its scripts); a header can add what a meta can't
	header.Set("Content-Security-Policy", "frame-ancestors 'none'")
	header.Set("X-Frame-Options", "DENY")
	header.Set("Cross-Origin-Opener-Policy", "same-origin")

	name := strings.TrimPrefix(path.Clean("/"+r.URL.Path), "/")
	if name == "" {
		name = "index.html"
	}
	file, ok := h.file(name)
	if !ok {
		// a missing script or picture is a 404, not the app's page: the browser would read HTML as code
		if path.Ext(name) != "" && !strings.HasSuffix(name, ".html") {
			http.NotFound(w, r)
			return
		}
		file = "index.html"
	}
	if strings.HasPrefix(file, "_app/immutable/") {
		header.Set("Cache-Control", "public, max-age=31536000, immutable")
	} else {
		header.Set("Cache-Control", "no-cache")
	}
	if t, known := types[path.Ext(file)]; known {
		header.Set("Content-Type", t)
	} else if t := mime.TypeByExtension(path.Ext(file)); t != "" {
		header.Set("Content-Type", t)
	}
	http.ServeFileFS(w, r, h.files, file)
}

// file is name as a file of the build, or name/index.html for a directory; never a directory itself, and never a
// hidden file or one in a hidden directory (a .env or .git left next to a build is not served), .well-known apart.
func (h *handler) file(name string) (string, bool) {
	if !fs.ValidPath(name) {
		return "", false
	}
	for i, part := range strings.Split(name, "/") {
		if strings.HasPrefix(part, ".") && (i > 0 || part != ".well-known") {
			return "", false
		}
	}
	info, err := fs.Stat(h.files, name)
	if err != nil {
		return "", false
	}
	if !info.IsDir() {
		return name, true
	}
	index := path.Join(name, "index.html")
	if info, err := fs.Stat(h.files, index); err == nil && !info.IsDir() {
		return index, true
	}
	return "", false
}

// Routes is the server's one handler: the API for /v1/, /health/ and /mcp, the web app for everything else (nil: none).
// The API also has the addresses where an MCP client looks for a sign-in: it answers 404, there is none, where the app
// would answer with its page.
func Routes(api http.Handler, web http.Handler) http.Handler {
	if web == nil {
		return api
	}
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		p := r.URL.Path
		if p == "/v1" || strings.HasPrefix(p, "/v1/") || strings.HasPrefix(p, "/health/") || p == "/mcp" ||
			strings.HasPrefix(p, "/.well-known/oauth-") || strings.HasPrefix(p, "/.well-known/openid-configuration") {
			api.ServeHTTP(w, r)
			return
		}
		web.ServeHTTP(w, r)
	})
}
