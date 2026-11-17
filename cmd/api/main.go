package main

import (
	"context"
	"errors"
	"log/slog"
	"net"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/config"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
	"github.com/GabrieleGroppo/pallino-cloud/internal/push"
)

func main() {
	logger := slog.New(slog.NewJSONHandler(os.Stdout, nil))
	if err := run(logger); err != nil {
		logger.Error("API stopped", "error", err)
		os.Exit(1)
	}
}

func run(logger *slog.Logger) error {
	cfg, err := config.Load()
	if err != nil {
		return err
	}
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	startup, cancel := context.WithTimeout(ctx, 10*time.Second)
	store, err := postgres.Open(startup, cfg.DatabaseURL)
	cancel()
	if err != nil {
		return err
	}
	defer store.DB.Close()
	listenerDone := make(chan struct{})
	go func() { defer close(listenerDone); store.Listen(ctx, cfg.DirectDatabaseURL, logger) }()
	defer func() { stop(); <-listenerDone }()
	var pushProject string
	if cfg.FCMCredentialsFile != "" {
		sender, err := push.New(cfg.FCMCredentialsFile)
		if err != nil {
			return err
		}
		pushProject = sender.ProjectID
		done := make(chan struct{})
		go func() { defer close(done); sender.Run(ctx, store, logger) }()
		defer func() { stop(); <-done }()
	}
	// ReadTimeout and WriteTimeout hold for every route but two: POST /v1/sync moves both deadlines of its own
	// request past its 60 seconds (httpapi/api.go), and the event stream moves the write deadline at every event.
	server := &http.Server{Addr: cfg.Address, Handler: httpapi.NewWithOptions(store, logger, httpapi.Options{RegistrationDisabled: cfg.RegistrationDisabled, PushProjectID: pushProject, PublicURL: cfg.PublicURL}), ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout: 10 * time.Second, WriteTimeout: 15 * time.Second, IdleTimeout: 60 * time.Second, MaxHeaderBytes: 16 * 1024, BaseContext: func(net.Listener) context.Context { return ctx }}
	result := make(chan error, 1)
	go func() { result <- server.ListenAndServe() }()
	logger.Info("API listening", "address", cfg.Address)
	ticker := time.NewTicker(time.Hour)
	defer ticker.Stop()
	for {
		select {
		case err := <-result:
			if errors.Is(err, http.ErrServerClosed) {
				return nil
			}
			return err
		case <-ctx.Done():
			shutdown, cancel := context.WithTimeout(context.Background(), 10*time.Second)
			defer cancel()
			if err := server.Shutdown(shutdown); err != nil {
				_ = server.Close()
				return err
			}
			return nil
		case <-ticker.C:
			cleanup, cancel := context.WithTimeout(ctx, 5*time.Second)
			if err := store.PruneSessions(cleanup); err != nil {
				logger.Error("session cleanup failed")
			}
			cancel()
		}
	}
}
