package database

import (
	"context"
	"errors"
	"fmt"
	"log/slog"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/migrations"
	"github.com/golang-migrate/migrate/v4"
	migratepgx "github.com/golang-migrate/migrate/v4/database/pgx/v5"
	"github.com/golang-migrate/migrate/v4/source/iofs"
	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/jackc/pgx/v5/stdlib"
)

// lastManualVersion is the last migration that was run by hand, before the backend ran them itself
// and kept track of the version.
const lastManualVersion = 4

var ErrUnknownSchemaVersion = errors.New("the database has tables but no migration version, and lacks the global exercises that migrations 003 and 004 add")

// Migrate runs the migrations the database hasn't had yet. A database whose migrations were run by
// hand is taken to be at lastManualVersion if it has what they add, and is ErrUnknownSchemaVersion
// otherwise.
func Migrate(ctx context.Context, pool *pgxpool.Pool) (err error) {
	source, err := iofs.New(migrations.Files, ".")
	if err != nil {
		return fmt.Errorf("Failed to read migrations: %w", err)
	}
	driver, err := migratepgx.WithInstance(stdlib.OpenDBFromPool(pool), &migratepgx.Config{})
	if err != nil {
		return fmt.Errorf("Failed to prepare database for migrations: %w", err)
	}
	migrator, err := migrate.NewWithInstance("iofs", source, "pgx5", driver)
	if err != nil {
		return fmt.Errorf("Failed to create migrator: %w", err)
	}
	defer func() {
		sourceErr, databaseErr := migrator.Close()
		err = errors.Join(err, sourceErr, databaseErr)
	}()

	_, _, err = migrator.Version()
	if errors.Is(err, migrate.ErrNilVersion) {
		err = adoptManualSchema(ctx, pool, migrator)
	}
	if err != nil {
		return fmt.Errorf("Failed to get database version: %w", err)
	}

	if err := migrator.Up(); err != nil && !errors.Is(err, migrate.ErrNoChange) {
		return fmt.Errorf("Failed to migrate database: %w", err)
	}

	version, _, err := migrator.Version()
	if err != nil {
		return fmt.Errorf("Failed to get database version: %w", err)
	}
	slog.Info("Database is up to date", "version", version)
	return nil
}

// adoptManualSchema sets the version of a database whose migrations were run by hand. An empty
// database is left without one.
func adoptManualSchema(ctx context.Context, pool *pgxpool.Pool, migrator *migrate.Migrate) error {
	var hasTables bool
	if err := pool.QueryRow(ctx, `SELECT to_regclass('users') IS NOT NULL`).Scan(&hasTables); err != nil {
		return err
	}
	if !hasTables {
		return nil
	}

	// One exercise from 003 and one from 004.
	query := `
		SELECT count(*) = 2
		FROM exercises
		WHERE user_id IS NULL AND exercise_name IN ('Bulgarian Split Squat (Barbell)', 'Chest Press (Machine)')
	`
	var isAtLastManualVersion bool
	if err := pool.QueryRow(ctx, query).Scan(&isAtLastManualVersion); err != nil {
		return err
	}
	if !isAtLastManualVersion {
		return ErrUnknownSchemaVersion
	}
	return migrator.Force(lastManualVersion)
}
