package config

import "testing"

func TestLoad(t *testing.T) {
	t.Setenv("DATABASE_URL", "postgres://localhost/pallino")
	t.Setenv("HTTP_ADDR", "")
	c, err := Load()
	if err != nil || c.Address != ":8080" {
		t.Fatalf("unexpected config: %+v %v", c, err)
	}
	t.Setenv("HTTP_ADDR", "invalid")
	if _, err := Load(); err == nil {
		t.Fatal("accepted invalid address")
	}
	t.Setenv("HTTP_ADDR", ":8080")
	t.Setenv("DATABASE_URL", "")
	if _, err := Load(); err == nil {
		t.Fatal("accepted missing database URL")
	}
}
