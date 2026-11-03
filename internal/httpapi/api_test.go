package httpapi

import (
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestRequestValidationAndAuthentication(t *testing.T) {
	handler := New(nil, slog.New(slog.NewTextHandler(io.Discard, nil)))
	for _, tc := range []struct {
		method, path, body, contentType string
		status                          int
	}{
		{"GET", "/health/live", "", "", 200},
		{"GET", "/v1/users/me", "", "", 401},
		{"POST", "/v1/auth/login", `{}`, "text/plain", 415},
		{"POST", "/v1/auth/login", `{"unexpected":true}`, "application/json", 400},
		{"POST", "/v1/auth/login", `{} {}`, "application/json", 400},
		{"POST", "/v1/auth/register", `{"email":"broken"}`, "application/json", 400},
		{"POST", "/v1/auth/login", `{"email":"` + strings.Repeat("a", 17*1024) + `"}`, "application/json", 413},
	} {
		request := httptest.NewRequest(tc.method, tc.path, strings.NewReader(tc.body))
		request.Header.Set("Content-Type", tc.contentType)
		response := httptest.NewRecorder()
		handler.ServeHTTP(response, request)
		if response.Code != tc.status {
			t.Errorf("%s %s: status %d, want %d", tc.method, tc.path, response.Code, tc.status)
		}
		if response.Header().Get("Cache-Control") != "no-store" {
			t.Fatal("missing no-store")
		}
	}
}

func TestIPLimiter(t *testing.T) {
	limiter := newIPLimiter(20)
	now := time.Now()
	for range 20 {
		if !limiter.allow("127.0.0.1", now) {
			t.Fatal("limited too early")
		}
	}
	if limiter.allow("127.0.0.1", now) {
		t.Fatal("did not limit")
	}
	if !limiter.allow("127.0.0.2", now) {
		t.Fatal("limited another IP")
	}
	if !limiter.allow("127.0.0.1", now.Add(time.Minute)) {
		t.Fatal("did not reset")
	}
	for range 10001 {
		limiter.allow(time.Now().String(), now)
	}
	if len(limiter.entries) > 10000 {
		t.Fatal("unbounded limiter")
	}
}

func TestHashConcurrencyLimit(t *testing.T) {
	a := &API{limiter: newIPLimiter(20), hashSlots: make(chan struct{}, 1)}
	a.hashSlots <- struct{}{}
	called := false
	handler := a.expensive(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { called = true }))
	response := httptest.NewRecorder()
	request := httptest.NewRequest("POST", "/v1/auth/login", nil)
	handler.ServeHTTP(response, request)
	if called || response.Code != 429 {
		t.Fatal("hash limit not enforced")
	}
	<-a.hashSlots
	response = httptest.NewRecorder()
	handler.ServeHTTP(response, request)
	if !called || len(a.hashSlots) != 0 {
		t.Fatal("hash slot leaked")
	}
}
