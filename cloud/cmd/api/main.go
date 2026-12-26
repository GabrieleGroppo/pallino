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

	"github.com/GabrieleGroppo/pallino/cloud/internal/blob"
	"github.com/GabrieleGroppo/pallino/cloud/internal/config"
	"github.com/GabrieleGroppo/pallino/cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino/cloud/internal/mail"
	"github.com/GabrieleGroppo/pallino/cloud/internal/postgres"
	"github.com/GabrieleGroppo/pallino/cloud/internal/push"
	"github.com/GabrieleGroppo/pallino/cloud/internal/recovery"
	"github.com/GabrieleGroppo/pallino/cloud/internal/version"
	"github.com/GabrieleGroppo/pallino/cloud/internal/webapp"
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
	options := httpapi.Options{RegistrationDisabled: cfg.RegistrationDisabled, PushProjectID: pushProject, PublicURL: cfg.PublicURL}
	if cfg.Mail.Host != "" {
		mailer, err := mail.NewSMTP(cfg.Mail)
		if err != nil {
			return err
		}
		links := recovery.New(store, mailer, cfg.PublicURL, logger)
		options.PasswordLinks = links
		done := make(chan struct{})
		go func() { defer close(done); links.Run(ctx) }()
		defer func() { stop(); <-done }()
		if cfg.WebDir == "" {
			logger.Warn("links for a new password open the web app: without WEB_DIR, PUBLIC_URL/reset has to be served by something else")
		}
	}
	var files *blob.Dir
	if cfg.BlobDir != "" {
		if files, err = blob.NewDir(cfg.BlobDir); err != nil {
			return err
		}
		options.Blobs = files
	}
	// Pallino Web's build (web/), from the same origin as the API (WEB_DIR): no CORS, and invitation links open the app
	var web http.Handler
	if cfg.WebDir != "" {
		if web, err = webapp.New(cfg.WebDir); err != nil {
			return err
		}
		logger.Info("web app served", "directory", cfg.WebDir)
	}
	// ReadTimeout and WriteTimeout hold for every route but the longer ones: POST /v1/sync and the images move both
	// deadlines of their own request past their 60 seconds (httpapi/api.go), and the event stream moves the write
	// deadline at every event.
	server := &http.Server{Addr: cfg.Address, Handler: webapp.Routes(httpapi.NewWithOptions(store, logger, options), web), ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout: 10 * time.Second, WriteTimeout: 15 * time.Second, IdleTimeout: 60 * time.Second, MaxHeaderBytes: 16 * 1024, BaseContext: func(net.Listener) context.Context { return ctx }}
	result := make(chan error, 1)
	go func() { result <- server.ListenAndServe() }()
	logger.Info("API listening", "address", cfg.Address, "version", version.String())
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
			if files != nil {
				cleanup, cancel = context.WithTimeout(ctx, time.Minute)
				removeUnusedBlobs(cleanup, store, files, logger)
				cancel()
			}
		}
	}
}

// unusedBlobAge is how long an image no note uses is kept: longer than a note stays in a device's trash, from
// which it can come back with its images.
const unusedBlobAge = 45 * 24 * time.Hour

// removeUnusedBlobs is the hourly cleanup of the images (docs/architecture.md, "Immagini"): the rows no note uses
// go, and so does the file of each hash that no space holds any more, asked again just before deleting it.
func removeUnusedBlobs(ctx context.Context, store *postgres.Store, files blob.Store, logger *slog.Logger) {
	hashes, err := store.UnusedBlobs(ctx, unusedBlobAge)
	if err != nil {
		logger.Error("image cleanup failed")
		return
	}
	removed := 0
	for _, hash := range hashes {
		// A file is deleted only when the index says, now, that nobody holds it.
		if held, err := store.BlobHeld(ctx, hash); err != nil || held {
			if err != nil {
				logger.Error("image cleanup failed")
			}
			continue
		}
		if err := files.Delete(ctx, hash); err != nil {
			logger.Error("image cleanup failed")
			continue
		}
		removed++
	}
	if removed > 0 {
		logger.Info("unused images removed", "count", removed)
	}
}
