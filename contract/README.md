# API contract

Example requests and responses for the endpoints the app uses. The backend's
tests check that its handlers produce and accept exactly these, and the app's
tests should parse and send them, so the two can't drift apart.

`global_exercises.json` is the names of the global exercises, which the backend's
migrations insert and the app has built in, for use before it has logged in.

Change a file here when the API changes, and both sides' tests will say what
needs updating.
