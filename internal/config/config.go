package config

import (
	"errors"
	"net"
	"os"
)

type Config struct {
	Address              string
	DatabaseURL          string
	DirectDatabaseURL    string
	RegistrationDisabled bool
	FCMCredentialsFile   string
}

func Load() (Config, error) {
	c := Config{FCMCredentialsFile: os.Getenv("FCM_CREDENTIALS_FILE"), Address: os.Getenv("HTTP_ADDR"), DatabaseURL: os.Getenv("DATABASE_URL"), DirectDatabaseURL: os.Getenv("DIRECT_DATABASE_URL")}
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
	switch os.Getenv("REGISTRATION_MODE") {
	case "", "open":
	case "disabled":
		c.RegistrationDisabled = true
	default:
		return c, errors.New("REGISTRATION_MODE must be open or disabled")
	}
	return c, nil
}
