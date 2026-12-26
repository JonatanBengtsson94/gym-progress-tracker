# Code comments

Write comments for someone reading the code for the first time, not for someone reviewing the change that produced it. Don't write comments that explain why you made a change, justify a choice over an alternative, or only make sense if you know what the code looked like before. For example:

- `// Each row pads itself, so a completed set's colour reaches the edges of the card.`
- `// Expands in place like an HTML <details>, without starting the workout.`
- `// Fetched up front so the list is current by the time the user adds an exercise.`
- `// Ids are UUIDs, so the numbers older clients sent are rejected too.`

That reasoning belongs in the commit message.

A comment is still worth writing when it states what something is or does (a KDoc or Go doc comment), or when the code would mislead a reader or break if someone "simplified" it:

- `// The backend stores reps as a uint8, so three digits is the most it can take.`
- `// Keys must be saveable in instance state, which a Uuid isn't.`
- `// Added after the navigation's back handling, so system back closes the picker before the screen.`

When unsure, leave the comment out.

# App components

Things that look the same must behave the same, wherever they are in the app. A workout or a measurement is shown by one shared composable on every screen, with the same content, the same tap action and the same confirmation before something is lost. Anything else is confusing.

- Look for an existing component before writing one. Those that aren't about one kind of thing, such as `ConfirmationDialog`, `NameDialog` and `SecondaryText`, are directly in `ui/`.
- Extend the shared component instead of making a variant for one screen.
- When changing how something looks or behaves, change every screen that has it, even if only one was mentioned.

What a friend has logged looks the same as the user's own but can't be edited, so leave out those actions there.

# API design

The API exposes resources, such as `/workouts`, `/measurements` and `/exercises`, and knows nothing about the app's screens. The app fetches the resources it needs and puts them together itself.

- Don't add endpoints for a screen, such as `/feed` or `/history`. The feed is the friends' workouts and measurements, merged and sorted in the app.
- When a screen needs something the API can't give, add a general filter or field to the resource, such as `user_id`, `until` and `limit` on `GET /workouts`.
- Don't have two endpoints that return the same thing.
- `contract/openapi.yaml` describes every endpoint. Update it in the same change as the API. The tests find missing endpoints, fields and status codes, but not descriptions that are no longer true.

# App database version

Only raise the version in `GymDatabase.kt` when the current one has been released, i.e. is in the latest `v*` tag. Check with:

    git grep 'version =' "$(git tag --sort=-v:refname | head -1)" -- '*/GymDatabase.kt'

If the version in the code is already higher than the released one, add the change to it instead: edit the entities, delete that version's schema JSON in `android/app/schemas` and let the build generate it again. Never change a released version's schema file.

Development builds with the old layout crash on launch after this, so tell the user to clear the app's data or reinstall it.
