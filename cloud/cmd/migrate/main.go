package main

import (
	"context"
	"log/slog"
	"os"
	"time"

	"github.com/GabrieleGroppo/pallino/cloud/internal/postgres"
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
	defer store.DB.Close()
	// migrate rotate-epochs: after restoring a backup, every client starts its sync again from zero.
	if len(os.Args) > 1 {
		if os.Args[1] != "rotate-epochs" || len(os.Args) > 2 {
			logger.Error("unknown command; usage: migrate [rotate-epochs]")
			os.Exit(2)
		}
		accounts, err := store.RotateEpochs(ctx)
		if err != nil {
			logger.Error("epoch rotation failed", "error", err)
			os.Exit(1)
		}
		logger.Info("sync epochs rotated", "accounts", accounts)
		return
	}
	if err = postgres.Migrate(ctx, store.DB); err != nil {
		logger.Error("migration failed", "error", err)
		os.Exit(1)
	}
	logger.Info("migrations applied")
}
