package main

import (
	"context"
	"log/slog"
	"net/http"
	"os"
	"time"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/auth"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/config"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/database"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/exercise"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/friend"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/health"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/measurement"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/server"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/template"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/workout"
)

// version is set at build time with -ldflags "-X main.version=...".
var version = "dev"

func main() {
	slog.Info("Starting gym-progress-tracker", "version", version)

	cfg, err := config.LoadConfig()
	if err != nil {
		slog.Error("Failed to load config", "error", err)
		os.Exit(1)
	}

	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	pool, err := database.NewPool(ctx, cfg.DB)
	if err != nil {
		slog.Error("Failed to setup database", "error", err)
		os.Exit(1)
	}
	defer pool.Close()
	slog.Info("Connected to database")

	if err := database.Migrate(ctx, pool); err != nil {
		slog.Error("Failed to migrate database", "error", err)
		os.Exit(1)
	}

	exerciseRepo, err := exercise.NewPostgresExerciseRepository(ctx, pool)
	if err != nil {
		slog.Error("Failed to create exercise repository", "error", err)
		os.Exit(1)
	}
	exerciseService := exercise.NewExerciseService(exerciseRepo)
	exerciseHandler := exercise.NewExerciseHandler(exerciseService)

	templateRepo := template.NewPostgresTemplateRepository(pool)
	templateService := template.NewTemplateService(templateRepo)
	templateHandler := template.NewTemplateHandler(templateService)

	friendRepo := friend.NewPostgresFriendRepository(pool)

	workoutRepo := workout.NewPostgresWorkoutRepository(pool)
	workoutService := workout.NewWorkoutService(workoutRepo, friendRepo)
	workoutHandler := workout.NewWorkoutHandler(workoutService)

	userRepo := user.NewPostgresUserRepository(pool)
	userService := user.NewUserService(userRepo)
	userHandler := user.NewUserHandler(userService)

	friendService := friend.NewFriendService(friendRepo, userRepo)
	friendHandler := friend.NewFriendHandler(friendService)

	measurementRepo := measurement.NewPostgresMeasurementRepository(pool)
	measurementService := measurement.NewMeasurementService(measurementRepo)
	measurementHandler := measurement.NewMeasurementHandler(measurementService)

	sessionRepo := auth.NewInMemorySessionRepository(cfg.Session.SessionDuration)
	authService := auth.NewAuthService(userRepo, sessionRepo)
	authHandler := auth.NewAuthHandler(authService)
	authMiddleware := auth.NewAuthMiddleware(authService)

	healthHandler := health.NewHealthHandler(pool)

	router := server.NewRouter(userHandler, exerciseHandler, workoutHandler, templateHandler, friendHandler, measurementHandler, authHandler, authMiddleware, healthHandler)

	slog.Info("Listening", "address", cfg.ListenAddr)
	if err := http.ListenAndServe(cfg.ListenAddr, router); err != nil {
		slog.Error("Server stopped", "error", err)
		os.Exit(1)
	}
}
