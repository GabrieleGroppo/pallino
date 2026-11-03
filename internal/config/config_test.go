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

func TestDirectDatabaseAndRegistrationConfig(t *testing.T) {
	t.Setenv("DATABASE_URL", "postgres://localhost/pallino")
	t.Setenv("DIRECT_DATABASE_URL", "")
	t.Setenv("HTTP_ADDR", ":8080")
	t.Setenv("REGISTRATION_MODE", "open")
	c, err := Load()
	if err != nil || c.RegistrationDisabled {
		t.Fatalf("registration not open by default: %+v %v", c, err)
	}
	t.Setenv("REGISTRATION_MODE", "disabled")
	c, err = Load()
	if err != nil || !c.RegistrationDisabled || c.DirectDatabaseURL != c.DatabaseURL {
		t.Fatalf("bad configuration: %+v %v", c, err)
	}
	t.Setenv("DIRECT_DATABASE_URL", "postgres://direct/pallino")
	c, err = Load()
	if err != nil || c.DirectDatabaseURL != "postgres://direct/pallino" {
		t.Fatal("direct DSN ignored")
	}
	t.Setenv("REGISTRATION_MODE", "invalid")
	if _, err = Load(); err == nil {
		t.Fatal("accepted invalid registration mode")
	}
}
