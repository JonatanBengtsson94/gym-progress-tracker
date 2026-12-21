package config_test

import (
	"testing"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/config"
)

func setRequiredEnv(t *testing.T) {
	t.Helper()
	t.Setenv("SESSION_DURATION", "1h")
	t.Setenv("DB_NAME", "gym")
	t.Setenv("DB_USER", "gym")
	t.Setenv("DB_PWD", "gym")
	t.Setenv("DB_HOST", "localhost")
	t.Setenv("DB_PORT", "5432")
}

func TestLoadConfig_ListenAddrDefaultsToAllInterfaces(t *testing.T) {
	setRequiredEnv(t)
	t.Setenv("LISTEN_ADDR", "")

	cfg, err := config.LoadConfig()
	if err != nil {
		t.Fatalf("LoadConfig returned error: %v", err)
	}

	if cfg.ListenAddr != ":8080" {
		t.Errorf("ListenAddr = %q, want %q", cfg.ListenAddr, ":8080")
	}
}

func TestLoadConfig_ListenAddrFromEnv(t *testing.T) {
	setRequiredEnv(t)
	t.Setenv("LISTEN_ADDR", "127.0.0.1:9000")

	cfg, err := config.LoadConfig()
	if err != nil {
		t.Fatalf("LoadConfig returned error: %v", err)
	}

	if cfg.ListenAddr != "127.0.0.1:9000" {
		t.Errorf("ListenAddr = %q, want %q", cfg.ListenAddr, "127.0.0.1:9000")
	}
}
