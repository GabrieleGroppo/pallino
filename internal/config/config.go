package config

import (
	"errors"
	"net"
	"net/url"
	"os"
)

type Config struct {
	Address              string
	DatabaseURL          string
	DirectDatabaseURL    string
	RegistrationDisabled bool
	FCMCredentialsFile   string

	// PublicURL (PUBLIC_URL) is the origin invitation links start with: http or https, a host, no path,
	// query or trailing slash. Default http://localhost:8080.
	PublicURL string
	// BlobDir (BLOB_DIR) is the directory of the images, created when missing. Empty: the server keeps no images,
	// and says so in its capabilities.
	BlobDir string
	// WebDir (WEB_DIR) is pallino-web's build, served at the server's origin next to the API. Empty: no web app.
	WebDir string
}

func Load() (Config, error) {
	c := Config{FCMCredentialsFile: os.Getenv("FCM_CREDENTIALS_FILE"), Address: os.Getenv("HTTP_ADDR"), DatabaseURL: os.Getenv("DATABASE_URL"), DirectDatabaseURL: os.Getenv("DIRECT_DATABASE_URL"),
		BlobDir: os.Getenv("BLOB_DIR"), WebDir: os.Getenv("WEB_DIR")}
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
	c.PublicURL = os.Getenv("PUBLIC_URL")
	if c.PublicURL == "" {
		c.PublicURL = "http://localhost:8080"
	}
	if u, err := url.Parse(c.PublicURL); err != nil || (u.Scheme != "http" && u.Scheme != "https") || u.Host == "" || u.Hostname() == "" ||
		u.User != nil || u.Path != "" || u.RawQuery != "" || u.Fragment != "" || u.Opaque != "" || u.ForceQuery || u.String() != c.PublicURL {
		return c, errors.New("PUBLIC_URL must be an http or https origin, with no path")
	}
	switch os.Getenv("REGISTRATION_MODE") {
	case "", "open":
	case "disabled":
		c.RegistrationDisabled = true
	default:
		return c, errors.New("REGISTRATION_MODE must be open or disabled")
	}
	return c, nil
}
