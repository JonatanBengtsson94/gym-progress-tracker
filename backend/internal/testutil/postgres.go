// Package testutil provides shared test infrastructure for repository and
// integration tests that need a real Postgres database.
package testutil

import (
	"context"
	"fmt"
	"os"
	"time"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/database"
	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/testcontainers/testcontainers-go"
	"github.com/testcontainers/testcontainers-go/modules/postgres"
	"github.com/testcontainers/testcontainers-go/wait"
)

// StartPostgres starts a Postgres testcontainer, migrates it, runs seedFile if
// it is non-empty, and returns a connected pool along with a teardown func
// that closes the pool and terminates the container. Callers are expected to
// call StartPostgres from TestMain and invoke the returned teardown func
// after m.Run().
func StartPostgres(ctx context.Context, seedFile string) (*pgxpool.Pool, func(), error) {
	pool, teardown, err := StartEmptyPostgres(ctx)
	if err != nil {
		return nil, nil, err
	}

	if err := database.Migrate(ctx, pool); err != nil {
		teardown()
		return nil, nil, err
	}

	if seedFile != "" {
		seed, err := os.ReadFile(seedFile)
		if err != nil {
			teardown()
			return nil, nil, fmt.Errorf("failed to read seed file: %w", err)
		}
		if _, err := pool.Exec(ctx, string(seed)); err != nil {
			teardown()
			return nil, nil, fmt.Errorf("failed to seed database: %w", err)
		}
	}

	return pool, teardown, nil
}

// StartEmptyPostgres is StartPostgres without any tables.
func StartEmptyPostgres(ctx context.Context) (*pgxpool.Pool, func(), error) {
	pgContainer, err := postgres.Run(ctx,
		"docker.io/postgres:latest",
		postgres.WithDatabase("testDB"),
		postgres.WithUsername("testUser"),
		postgres.WithPassword("testPass"),
		testcontainers.WithWaitStrategy(
			wait.ForLog("database system is ready to accept connections").
				WithOccurrence(2).
				WithStartupTimeout(30*time.Second),
		),
	)
	if err != nil {
		return nil, nil, fmt.Errorf("failed to start postgres testcontainer: %w", err)
	}

	connStr, err := pgContainer.ConnectionString(ctx, "sslmode=disable")
	if err != nil {
		_ = pgContainer.Terminate(ctx)
		return nil, nil, fmt.Errorf("failed to get connection string: %w", err)
	}

	pool, err := pgxpool.New(ctx, connStr)
	if err != nil {
		_ = pgContainer.Terminate(ctx)
		return nil, nil, fmt.Errorf("failed to connect pool: %w", err)
	}

	if err := pool.Ping(ctx); err != nil {
		pool.Close()
		_ = pgContainer.Terminate(ctx)
		return nil, nil, fmt.Errorf("failed to ping postgres: %w", err)
	}

	teardown := func() {
		pool.Close()
		_ = pgContainer.Terminate(ctx)
	}

	return pool, teardown, nil
}
