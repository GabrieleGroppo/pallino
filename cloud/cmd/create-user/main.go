// create-user bootstraps an account without enabling public registration.
package main

import (
	"bufio"
	"context"
	"errors"
	"flag"
	"fmt"
	"io"
	"os"
	"strings"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino/cloud/internal/postgres"
)

func main() {
	if err := run(); err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
}
func run() error {
	email := flag.String("email", "", "account email")
	username := flag.String("username", "", "unique username")
	first := flag.String("first-name", "", "first name")
	last := flag.String("last-name", "", "last name")
	flag.Parse()
	normalizedEmail, normalizedFirst, normalizedLast, err := auth.NormalizeProfile(*email, *first, *last)
	if err != nil {
		return err
	}
	normalizedUsername, err := auth.NormalizeUsername(*username)
	if err != nil {
		return err
	}
	// Require redirected stdin: terminals echo passwords, and argv/env leak them.
	info, err := os.Stdin.Stat()
	if err != nil {
		return err
	}
	if info.Mode()&os.ModeCharDevice != 0 {
		return errors.New("provide password through redirected stdin, not an interactive terminal")
	}
	data, err := io.ReadAll(io.LimitReader(bufio.NewReader(os.Stdin), 1026))
	if err != nil {
		return err
	}
	password := strings.TrimSuffix(strings.TrimSuffix(string(data), "\n"), "\r")
	if err = auth.ValidatePassword(password); err != nil {
		return err
	}
	dsn := os.Getenv("DATABASE_URL")
	if dsn == "" {
		return errors.New("DATABASE_URL is required")
	}
	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	store, err := postgres.Open(ctx, dsn)
	if err != nil {
		return err
	}
	defer store.DB.Close()
	user, err := store.CreateUserWithUsername(ctx, normalizedEmail, normalizedFirst, normalizedLast, auth.HashPassword(password), normalizedUsername)
	if err != nil {
		return errors.New("account creation failed (check migrations and duplicate username/email)")
	}
	fmt.Printf("Created account %s (%s)\n", user.Username, user.ID)
	return nil
}
