package database_test

import (
	"context"
	"errors"
	"log"
	"os"
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/database"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/testutil"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/migrations"
	"github.com/jackc/pgx/v5/pgxpool"
)

var testPool *pgxpool.Pool

func TestMain(m *testing.M) {
	pool, teardown, err := testutil.StartEmptyPostgres(context.Background())
	if err != nil {
		log.Fatalf("failed to set up test database: %v", err)
	}
	testPool = pool

	code := m.Run()

	teardown()
	os.Exit(code)
}

// emptyDatabase removes every table, then runs files by hand.
func emptyDatabase(t *testing.T, files ...string) {
	t.Helper()
	mustExec(t, `DROP SCHEMA public CASCADE; CREATE SCHEMA public`)
	for _, name := range files {
		sql, err := migrations.Files.ReadFile(name)
		if err != nil {
			t.Fatalf("failed to read migration: %v", err)
		}
		mustExec(t, string(sql))
	}
}

func mustExec(t *testing.T, sql string) {
	t.Helper()
	if _, err := testPool.Exec(t.Context(), sql); err != nil {
		t.Fatalf("failed to run %q: %v", sql, err)
	}
}

func count(t *testing.T, table string) int {
	t.Helper()
	var n int
	if err := testPool.QueryRow(t.Context(), `SELECT count(*) FROM `+table).Scan(&n); err != nil {
		t.Fatalf("failed to count %s: %v", table, err)
	}
	return n
}

func TestMigrate_EmptyDatabase(t *testing.T) {
	emptyDatabase(t)

	// The second time there is nothing left to run.
	for range 2 {
		if err := database.Migrate(t.Context(), testPool); err != nil {
			t.Fatalf("Migrate returned error: %v", err)
		}
	}

	if got := count(t, "exercises"); got != 62 {
		t.Errorf("expected the 62 global exercises, got %d", got)
	}
	count(t, "friendships")
}

func TestMigrate_DatabaseMigratedByHand(t *testing.T) {
	emptyDatabase(t,
		"001_initial_schema.up.sql",
		"002_insert_global_exercises.up.sql",
		"003_insert_global_exercises.up.sql",
		"004_insert_global_exercises.up.sql",
	)
	mustExec(t, `INSERT INTO users (username, password_hash, first_name, last_name) VALUES ('alice', 'hash', 'Alice', 'Anderson')`)

	if err := database.Migrate(t.Context(), testPool); err != nil {
		t.Fatalf("Migrate returned error: %v", err)
	}

	if got := count(t, "users"); got != 1 {
		t.Errorf("expected the user to be kept, got %d users", got)
	}
	if got := count(t, "exercises"); got != 62 {
		t.Errorf("expected the 62 global exercises, got %d", got)
	}
	count(t, "friendships")
}

func TestMigrate_DatabaseMigratedByHand_MissingMigrations(t *testing.T) {
	emptyDatabase(t,
		"001_initial_schema.up.sql",
		"002_insert_global_exercises.up.sql",
		"003_insert_global_exercises.up.sql",
	)

	// Starting the backend again doesn't get past it either.
	for range 2 {
		if err := database.Migrate(t.Context(), testPool); !errors.Is(err, database.ErrUnknownSchemaVersion) {
			t.Fatalf("expected ErrUnknownSchemaVersion, got %v", err)
		}
	}
}
