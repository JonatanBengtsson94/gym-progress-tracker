# Liftnotes

An easy way to keep track of progression in the gym.

## Local Development

### Backend

#### Requirements
- Docker
- Go 1.27 (only for running the tests; the backend itself runs in Docker)

#### Setup
Create `docker/.env`:

    DB_USER=gym
    DB_PWD=gym
    DB_NAME=gym
    SESSION_DURATION=2160h

`SESSION_DURATION` is how long a session may go unused before it expires; each request renews it. Sessions are kept in memory, so restarting the backend logs everyone out.

The backend listens on `:8080`, every interface, unless `LISTEN_ADDR` says otherwise. Running the binary directly on a server, set `LISTEN_ADDR=127.0.0.1:8080` so only a reverse proxy on the same machine can reach it. In Docker the default is fine, as the compose files decide which host addresses the port is published on.

Then, from the `docker/` directory:

    VERSION=$(git describe --tags --always --dirty) docker compose up -d --build

`VERSION` is baked into the backend and logged at startup; without it the version is `dev`.

| Service    | URL / port                                        |
|------------|---------------------------------------------------|
| Backend    | `localhost:8080`                                  |
| Swagger UI | `localhost:8081`                                  |
| Postgres   | `localhost:5432`                                  |
| pgAdmin    | `localhost:5050` (`admin@example.com` / `admin`)  |

These credentials are for local development only.

#### API documentation
[`contract/openapi.yaml`](contract/openapi.yaml) describes every endpoint, with its parameters, bodies and errors. Swagger UI shows it at `localhost:8081`; reload the page after editing the file. It's for reading only, so send requests with `curl`, as below.

#### Create a user
There is intentionally no registration endpoint. Create users with the `createuser` command, which stores only a bcrypt hash of the password (from `docker/`):

    docker compose exec backend createuser -username alice -first-name Alice -last-name Anderson

You will be prompted for the password twice. When stdin is not a terminal, the password is read from the first line of input instead:

    echo 'secret' | docker compose exec -T backend createuser -username alice -first-name Alice -last-name Anderson

Then log in and use the returned `session_id` and `user_id`:

    curl -X POST localhost:8080/login -d '{"username":"alice","password":"secret"}'
    curl "localhost:8080/workouts?user_id=<user_id>" -H "Authorization: Bearer <session_id>"

#### Database migrations
The backend runs the migrations in `backend/migrations` that the database hasn't had yet each time it starts, with [golang-migrate](https://github.com/golang-migrate/migrate), which keeps the version in the `schema_migrations` table. If one fails, the backend logs why and doesn't start.

To change the schema, add a file with the next number, such as `006_add_something.up.sql`, and rebuild the backend. Don't change a migration that has been released, as databases that have had it won't run it again.

A failed migration is rolled back, but leaves the database marked as dirty, and the backend won't start until that is cleared. Fix the migration, then set the version back to the one before it, here for a failed `006`:

    UPDATE schema_migrations SET version = 5, dirty = false;

To start over with an empty local database (this deletes all data), from `docker/`:

    docker compose down -v && docker compose up -d --build

#### Tests
From `backend/`, with Docker running (tests start their own Postgres container):

    go test ./...

### Android app
The app lives in `android/` and needs a device or emulator running Android 16 (API 36) or newer.

#### Requirements
- Android Studio, or JDK 25 and the Android SDK

#### Backend URL
Debug builds talk to `http://10.0.2.2:8080`, which is the host machine as seen from the emulator. To use a physical device, point it at your machine's LAN address in `android/local.properties`:

    api.baseUrl=http://192.168.1.10:8080

Plain HTTP is only allowed in debug builds.

On Android 17 (API 37) or newer, both the emulator and a physical device need permission to reach your machine, or logging in fails with "Could not reach the server". Grant it once the app is installed, and again if you clear its data or reinstall it:

    adb shell pm grant com.jonatanbengtsson.gymprogresstracker.debug android.permission.ACCESS_LOCAL_NETWORK

#### Run
Open `android/` in Android Studio and run the `app` configuration, or from `android/`:

    ./gradlew installDebug

#### Tests
From `android/`, unit tests:

    ./gradlew testDebugUnitTest

UI tests, on a connected device or a running emulator:

    ./gradlew connectedDebugAndroidTest

#### Releases
Pushing a `v*` tag makes CI publish a GitHub release for the tag, with that version's section of `CHANGELOG.md` as the notes. It holds:

- the signed APK, `liftnotes-vX.Y.Z.apk`
- the backend and the `createuser` tool as static Linux binaries for amd64 and arm64, such as `liftnotes-server-linux-amd64`, which need nothing else installed; the migrations are built in
- `SHA256SUMS`, to check the downloads with `sha256sum -c SHA256SUMS --ignore-missing`

The backend is also pushed as the image `ghcr.io/jonatanbengtsson94/liftnotes-backend:vX.Y.Z`.

The APK is signed with the keystore in these repository secrets:

- `RELEASE_KEYSTORE_BASE64`: the keystore, from `base64 -w0 release.jks`
- `RELEASE_KEYSTORE_PASSWORD`: its password, which the key `release` shares

To build one locally, point `RELEASE_KEYSTORE` at the keystore and set `RELEASE_KEYSTORE_PASSWORD`, then run `./gradlew assembleRelease`. Without them the release build is unsigned.
