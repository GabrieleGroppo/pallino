package httpapi

import (
	"bytes"
	_ "embed"
	"net/http"

	"github.com/GabrieleGroppo/pallino-cloud/internal/version"
)

// openapi is the contract of docs/API.md as an OpenAPI 3.0 document; "{{version}}" stands for the server's version.
//
//go:embed openapi.json
var openapi []byte

// openapiRoutes: the API described by the server itself (docs/API.md, "Documento OpenAPI"). It asks for no token:
// it says how the API is made, never what an account holds.
func (a *API) openapiRoutes(mux *http.ServeMux) {
	document := bytes.Replace(openapi, []byte("{{version}}"), []byte(version.String()), 1)
	mux.HandleFunc("GET /v1/api", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write(document)
	})
}
