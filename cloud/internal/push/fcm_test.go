package push

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"strings"
	"testing"
	"time"
)

type transportFunc func(*http.Request) (*http.Response, error)

func (f transportFunc) RoundTrip(r *http.Request) (*http.Response, error) { return f(r) }
func TestSendUsesOnlyAChangeHint(t *testing.T) {
	sender := &Sender{ProjectID: "dev", token: "access", expires: time.Now().Add(time.Hour)}
	sender.http = &http.Client{Transport: transportFunc(func(r *http.Request) (*http.Response, error) {
		if r.Header.Get("Authorization") != "Bearer access" || r.URL.Path != "/v1/projects/dev/messages:send" {
			t.Fatal("wrong authenticated destination")
		}
		var payload struct {
			Message struct {
				Token   string            `json:"token"`
				Data    map[string]string `json:"data"`
				Android struct {
					Priority string `json:"priority"`
				} `json:"android"`
			} `json:"message"`
		}
		if err := json.NewDecoder(r.Body).Decode(&payload); err != nil {
			t.Fatal(err)
		}
		if payload.Message.Token != "device" || len(payload.Message.Data) != 2 || payload.Message.Data["changed"] != "true" || payload.Message.Data["revision"] != "42" || payload.Message.Android.Priority != "normal" {
			t.Fatalf("unexpected payload: %+v", payload)
		}
		return &http.Response{StatusCode: 200, Body: io.NopCloser(strings.NewReader(`{"name":"message"}`))}, nil
	})}
	gone, err := sender.Send(context.Background(), "device", 42)
	if gone || err != nil {
		t.Fatalf("send failed: %v %v", gone, err)
	}
}
func TestOnlyAnUnregisteredDeviceIsRemoved(t *testing.T) {
	for _, test := range []struct {
		body string
		gone bool
	}{{`{"error":{"status":"NOT_FOUND"}}`, false}, {`{"error":{"details":[{"errorCode":"UNREGISTERED"}]}}`, true}} {
		sender := &Sender{ProjectID: "dev", token: "access", expires: time.Now().Add(time.Hour), http: &http.Client{Transport: transportFunc(func(*http.Request) (*http.Response, error) {
			return &http.Response{StatusCode: 404, Body: io.NopCloser(strings.NewReader(test.body))}, nil
		})}}
		gone, err := sender.Send(context.Background(), "device", 1)
		if gone != test.gone || (!gone && err == nil) {
			t.Fatalf("bad invalidation: gone=%v err=%v", gone, err)
		}
	}
}
