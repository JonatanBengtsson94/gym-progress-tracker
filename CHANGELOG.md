# Changelog

## 0.3.0 - 2026-12-20

### Added
- Calendar on the user screen that shows which days you worked out. Tap a day to see its workouts.
- Adding an exercise to a workout fills in the sets, reps and weight from the last time you did it.
- Records tab in the exercise history that shows the heaviest weight you've lifted for each number of reps, and when.
- Create your own exercises when adding an exercise to a workout, and rename or delete them from the same list, also offline.
- Edit the times, exercises and sets of a completed workout, or delete it, from its page in the history, also offline.
- 5 more global exercises.
- Friends on the user screen. Add someone by their username, and once they accept you can open each other's workouts, exercise history and records. Needs a connection.
- API: `DELETE /exercises/{exerciseId}` and `DELETE /workouts/{workoutId}`.
- API: `GET /friends`, `POST /friend-requests`, `PUT /friends/{userId}`, `DELETE /friends/{userId}` and `GET /users/{userId}/workouts`.

### Changed
- The backend runs database migrations itself when it starts, so they no longer have to be run by hand.

### Upgrading
1. Make sure `003_insert_global_exercises.sql` and `004_insert_global_exercises.sql` have been run, as for 0.2.0. The backend doesn't start otherwise.
2. The backend's database user must be allowed to create tables, and own the ones that exist.
3. Update the backend before the app. Friends don't load with the old backend, and it refuses to delete exercises and workouts.

## 0.2.0 - 2026-12-15

### Added
- History tab with your completed workouts, also available offline. Open one to see its times, exercises and sets.
- Tap an exercise's name to see every completed set of it, grouped by workout.
- Rename templates from the start workout screen, also offline.
- 14 more global exercises.

### Changed
- Changing a set's weight or reps also changes the exercise's other uncompleted sets.
- Tapping a weight or reps field selects its value, so typing replaces it.
- Workouts waiting to sync are only shown on the user screen.
- API: `PUT /templates/{templateId}` replaces `POST /templates`.
- API: `GET /workouts` includes each workout's exercises and sets.

### Fixed
- API: template names longer than 100 characters get 400 Bad Request instead of a server error.

### Security
- Updated Go and the backend's dependencies to fix eight known vulnerabilities.

### Upgrading
1. On an existing database, run `003_insert_global_exercises.sql` and `004_insert_global_exercises.sql` from `database/migrations` by hand, once each.
2. Update the backend before the app. The old backend rejects template renames from the new app, which then drops them.

## 0.1.1 - 2026-10-11

### Added
- Signed release builds of the app, which use the deployed backend.

### Changed
- The backend is built with Go 1.27.2.

## 0.1.0 - 2026-10-07

First version.

- Log workouts with exercises, sets, reps and weights, starting from scratch or from a template.
- Templates are made from the workouts you log, and show the latest workout done with each.
- Work offline from a fresh install, logging in only to sync.
- The workout in progress is timed, and kept when you leave the app.
- Backend image published to ghcr.io for each version.
