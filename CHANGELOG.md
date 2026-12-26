# Changelog

## Unreleased

### Added
- Feed tab on the friends screen with your friends' workouts and measurements, newest first. Tap a workout to open it, and pull down to check for new ones.
- The user screen and your friends' profiles show the total number of workouts performed and measurements taken.
- API: `GET /workouts` and `GET /measurements` can list friends' too, by their `user_id`, which can be repeated. `until` and `limit` list only some of them. All can be combined, also with `template_id`.
- API: workouts and measurements have the `user_id` of who logged them.
- API: `POST /login` returns your `user_id` next to the `session_id`.
- API: `contract/openapi.yaml` describes every endpoint, with its parameters, bodies and errors.

### Changed
- Friends can see each other's measurements, not only their workouts. That includes the ones logged before this version.
- The measurements history and the calendar say how many things you measured each time, and expand to show them when tapped. A single one, such as only your weight, is shown right away.
- A workout or template with a single exercise shows its name right away instead of "1 exercise".
- Tapping a measurement in the calendar opens it for editing, as in the history.
- The button that confirms deleting, removing or discarding something is red everywhere.
- A friend's profile works like your own: tap a day in the calendar to see what they logged that day, now with their measurements too. It used to list every workout below the calendar.
- You can rename and delete your own exercises when adding one to a completed workout, as when logging one.
- Removing an exercise that has sets from a completed workout asks first, as when logging one.
- An exercise's history has the trophies for sets that beat a record, as the completed workout does. Tap a workout in it to open it.
- Typing replaces the old name when you rename an exercise, as when you rename a template.
- The friends tab has a button to try again when your friends couldn't be fetched.
- The app has the global exercises built in, so you can log your first workout without having been online.
- API: `GET /workouts` and `GET /measurements` need a `user_id`, also for your own. Without one they get 400 Bad Request.
- API: `GET /exercises` lists the global exercises too, not only your own. Every exercise has a `user_id`, which is `null` for a global one.
- API: `GET /workouts/{workoutId}` can get a friend's workout too.
- API: `PUT /workouts/{workoutId}` moves an existing workout to the `template_id` it's sent, instead of ignoring it.
- API: `PUT /workouts/{workoutId}` with an unknown `template_id` gets 400 Bad Request instead of 404 Not Found, as with an unknown `exercise_id`.

### Removed
- API: `GET /global-exercises`. The global exercises are in `GET /exercises`, which needs you to be logged in.
- API: `GET /users/me`. `POST /login` returns your `user_id`.
- API: `GET /users/{userId}/workouts`. Use `GET /workouts?user_id={userId}` instead.

### Fixed
- API: exercise names longer than 100 characters get 400 Bad Request instead of a server error.

### Upgrading
1. Update the backend, then the app right after. Until both are updated the app can't sync, and an older version says that syncing went wrong. What you log in the meantime stays on the device and is sent afterwards.
2. Log in again in the app once it's updated.

## 0.5.0 - 2026-12-25

### Added
- Measurements tab where you log your weight and the size of your shoulders, chest, waist, hips, arms, forearms, thighs and calves, and edit or delete what you've logged, also offline. The calendar on the user screen has a dot on days with measurements, and tapping a day shows them together with its workouts.
- 2 more global exercises: standing and lying leg curl.
- API: `GET /measurements`, `PUT /measurements/{measurementId}` and `DELETE /measurements/{measurementId}`.
- Exercises tab that lists every exercise. Open one to see its history and records, or create, rename and delete your own, without starting a workout.
- Saving a workout that beats your record for a number of reps congratulates you, and shows the old record and when you set it. The first time you do a number of reps doesn't count.
- A trophy in the completed workout marks each set that beat a record when you did it.

### Changed
- The app is now called Liftnotes. It installs as an update to Gym Progress Tracker and keeps your data.
- The backend image is now `ghcr.io/jonatanbengtsson94/liftnotes-backend`, and the files attached to each release start with `liftnotes` instead of `gym-progress-tracker`.
- Your completed workouts are in a History tab on the workout screen, instead of having their own place in the navigation bar.
- Every day in the calendar can be tapped. A day without a workout says so, and a day in the future says it hasn't happened yet.

### Fixed
- API: workout times sent with a UTC offset, such as `2026-12-24T20:00:00+02:00`, are converted to UTC instead of saved as if they already were. The app always sends UTC, so its workouts aren't affected.

### Upgrading
1. Update the backend before the app. Measurements don't sync with the old backend, and the app says that syncing went wrong.
2. If you run the backend with Docker, take the new `docker-compose.prod.yml` when you set `VERSION` to this release. Earlier versions only exist under the old image name.

## 0.4.0 - 2026-12-22

### Added
- Each GitHub release has the signed APK, the backend and `createuser` as static Linux binaries for amd64 and arm64, and a `SHA256SUMS` file.
- `LISTEN_ADDR` sets the address the backend listens on. It defaults to `:8080`.

### Changed
- The app syncs by itself when it opens, when you log in and when something changes on the device, instead of with a button. A line under your name on the user screen shows whether it's syncing, how many changes are waiting, or why the last sync failed.
- The count of changes waiting to sync includes renamed templates and created, renamed or deleted exercises, not just workouts.
- Friends have their own tab, between History and User.
- Sessions are renewed on each request, so they only expire after going unused for `SESSION_DURATION`. The suggested value is now `2160h` (90 days).

### Upgrading
1. Set `SESSION_DURATION=2160h` in `docker/.env`. With the old `24h`, a session still expires after a day without use.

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
