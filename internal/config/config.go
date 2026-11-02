package config

import (
	"errors"
	"net"
	"net/url"
	"os"
	"strings"
)

type Config struct {
	Address              string
	DatabaseURL          string
	DirectDatabaseURL    string
	PublicURL            string
	RegistrationDisabled bool
}

func Load() (Config, error) {
	c := Config{Address: os.Getenv("HTTP_ADDR"), DatabaseURL: os.Getenv("DATABASE_URL"), DirectDatabaseURL: os.Getenv("DIRECT_DATABASE_URL"), PublicURL: os.Getenv("PUBLIC_URL")}
	if c.Address == "" {
		c.Address = ":8080"
	}
	if c.DatabaseURL == "" {
		return c, errors.New("DATABASE_URL is required")
	}
	if _, _, err := net.SplitHostPort(c.Address); err != nil {
		return c, errors.New("HTTP_ADDR must be host:port")
	}
	if c.DirectDatabaseURL == "" {
		c.DirectDatabaseURL = c.DatabaseURL
	}
	if c.PublicURL == "" {
		c.PublicURL = "http://localhost:8080"
	}
	u, err := url.Parse(c.PublicURL)
	if err != nil || u.Hostname() == "" || u.User != nil || u.RawQuery != "" || u.Fragment != "" || u.Path != "" && u.Path != "/" || u.Scheme != "http" && u.Scheme != "https" {
		return c, errors.New("PUBLIC_URL must be an HTTP(S) origin without credentials, path, query or fragment")
	}
	c.PublicURL = strings.TrimRight(c.PublicURL, "/")
	switch os.Getenv("REGISTRATION_MODE") {
	case "", "open":
	case "disabled":
		c.RegistrationDisabled = true
	default:
		return c, errors.New("REGISTRATION_MODE must be open or disabled")
	}
	return c, nil
}
