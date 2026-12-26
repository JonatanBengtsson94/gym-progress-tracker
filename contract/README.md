# API contract

`openapi.yaml` describes every endpoint, in the OpenAPI (Swagger) format. The
backend's tests check that it has exactly the endpoints that exist, and that the
responses they get, and the requests that succeed, are as it says.

The JSON files are example requests and responses for the endpoints the app
uses, and also have to be as `openapi.yaml` says. The backend's tests check that
its handlers produce and accept exactly these, and the app's tests should parse
and send them, so the two can't drift apart.

`global_exercises.json` is the names of the global exercises, which the backend's
migrations insert and the app has built in, for use before it has logged in.

Change a file here when the API changes, and both sides' tests will say what
needs updating.
