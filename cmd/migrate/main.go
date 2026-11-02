package main

import (
	"context"
	"log/slog"
	"os"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
)

func main() {
	logger := slog.New(slog.NewJSONHandler(os.Stdout, nil))
	url := os.Getenv("DIRECT_DATABASE_URL")
	if url == "" {
		url = os.Getenv("DATABASE_URL")
	}
	if url == "" {
		logger.Error("DATABASE_URL is required")
		os.Exit(1)
	}
	ctx, cancel := context.WithTimeout(context.Background(), time.Minute)
	defer cancel()
	store, err := postgres.Open(ctx, url)
	if err != nil {
		logger.Error("database connection failed")
		os.Exit(1)
	}
	err = postgres.Migrate(ctx, store.DB)
	_ = store.DB.Close()
	if err != nil {
		logger.Error("migration failed", "error", err)
		os.Exit(1)
	}
	logger.Info("migrations applied")
}
