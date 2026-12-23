package server

import (
	"net/http"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/auth"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/exercise"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/friend"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/health"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/httpx"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/measurement"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/template"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/workout"
)

func NewRouter(
	userHandler *user.UserHandler,
	exerciseHandler *exercise.ExerciseHandler,
	workoutHandler *workout.WorkoutHandler,
	templateHandler *template.TemplateHandler,
	friendHandler *friend.FriendHandler,
	measurementHandler *measurement.MeasurementHandler,
	authHandler *auth.AuthHandler,
	authMiddleware *auth.AuthMiddleware,
	healthHandler *health.HealthHandler,
) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /health", healthHandler.GetHealth)
	mux.Handle("GET /users/me", authMiddleware.RequireAuth(http.HandlerFunc(userHandler.GetUserFromSession)))
	mux.Handle("GET /users/{userId}/workouts", authMiddleware.RequireAuth(http.HandlerFunc(workoutHandler.GetWorkoutsOfUser)))
	mux.HandleFunc("GET /global-exercises", exerciseHandler.GetGlobalExercises)
	mux.Handle("GET /exercises", authMiddleware.RequireAuth(http.HandlerFunc(exerciseHandler.GetExercises)))
	mux.Handle("POST /exercises", authMiddleware.RequireAuth(http.HandlerFunc(exerciseHandler.CreateExercise)))
	mux.Handle("PUT /exercises/{exerciseId}", authMiddleware.RequireAuth(http.HandlerFunc(exerciseHandler.ModifyExercise)))
	mux.Handle("DELETE /exercises/{exerciseId}", authMiddleware.RequireAuth(http.HandlerFunc(exerciseHandler.DeleteExercise)))
	mux.Handle("GET /workouts", authMiddleware.RequireAuth(http.HandlerFunc(workoutHandler.GetWorkouts)))
	mux.Handle("GET /workouts/{workoutId}", authMiddleware.RequireAuth(http.HandlerFunc(workoutHandler.GetWorkout)))
	mux.Handle("PUT /workouts/{workoutId}", authMiddleware.RequireAuth(http.HandlerFunc(workoutHandler.PutWorkout)))
	mux.Handle("DELETE /workouts/{workoutId}", authMiddleware.RequireAuth(http.HandlerFunc(workoutHandler.DeleteWorkout)))
	mux.Handle("GET /templates", authMiddleware.RequireAuth(http.HandlerFunc(templateHandler.GetTemplates)))
	mux.Handle("PUT /templates/{templateId}", authMiddleware.RequireAuth(http.HandlerFunc(templateHandler.PutTemplate)))
	mux.Handle("GET /friends", authMiddleware.RequireAuth(http.HandlerFunc(friendHandler.GetFriends)))
	mux.Handle("PUT /friends/{userId}", authMiddleware.RequireAuth(http.HandlerFunc(friendHandler.AcceptRequest)))
	mux.Handle("DELETE /friends/{userId}", authMiddleware.RequireAuth(http.HandlerFunc(friendHandler.RemoveFriend)))
	mux.Handle("POST /friend-requests", authMiddleware.RequireAuth(http.HandlerFunc(friendHandler.SendRequest)))
	mux.Handle("GET /measurements", authMiddleware.RequireAuth(http.HandlerFunc(measurementHandler.GetMeasurements)))
	mux.Handle("PUT /measurements/{measurementId}", authMiddleware.RequireAuth(http.HandlerFunc(measurementHandler.PutMeasurement)))
	mux.Handle("DELETE /measurements/{measurementId}", authMiddleware.RequireAuth(http.HandlerFunc(measurementHandler.DeleteMeasurement)))
	mux.HandleFunc("POST /login", authHandler.Login)
	return httpx.LoggingMiddleware(mux)
}
