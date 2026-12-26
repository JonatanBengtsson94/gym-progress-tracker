package server_test

import (
	"bytes"
	"encoding/json"
	"go/ast"
	"go/parser"
	"go/token"
	"io"
	"maps"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"slices"
	"strconv"
	"strings"
	"sync"
	"testing"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/testutil"
	"github.com/getkin/kin-openapi/openapi3"
	"github.com/getkin/kin-openapi/openapi3filter"
	"github.com/getkin/kin-openapi/routers/gorillamux"
)

var contractDir = filepath.Join("..", "..", "..", "contract")

// loadApiDocument reads contract/openapi.yaml and makes it strict: an object can only have the properties
// it describes, so that validating against it finds the ones it lacks.
var loadApiDocument = sync.OnceValues(func() (*openapi3.T, error) {
	doc, err := openapi3.NewLoader().LoadFromFile(filepath.Join(contractDir, "openapi.yaml"))
	if err != nil {
		return nil, err
	}
	// The servers are not where the tests send their requests.
	doc.Servers = nil

	data, err := json.Marshal(doc)
	if err != nil {
		return nil, err
	}
	var tree any
	if err := json.Unmarshal(data, &tree); err != nil {
		return nil, err
	}
	forbidUnknownProperties(tree)
	if data, err = json.Marshal(tree); err != nil {
		return nil, err
	}
	return openapi3.NewLoader().LoadFromData(data)
})

func forbidUnknownProperties(node any) {
	switch node := node.(type) {
	case map[string]any:
		if _, ok := node["properties"]; ok {
			node["additionalProperties"] = false
		}
		for _, child := range node {
			forbidUnknownProperties(child)
		}
	case []any:
		for _, child := range node {
			forbidUnknownProperties(child)
		}
	}
}

func apiDocument(t *testing.T) *openapi3.T {
	t.Helper()
	doc, err := loadApiDocument()
	if err != nil {
		t.Fatalf("failed to load openapi.yaml: %v", err)
	}
	return doc
}

// checkedAgainstDocument returns handler, but fails t when a response isn't as contract/openapi.yaml
// describes it, or when a request succeeds that the document says is invalid.
func checkedAgainstDocument(t *testing.T, handler http.Handler) http.Handler {
	t.Helper()
	router, err := gorillamux.NewRouter(apiDocument(t))
	if err != nil {
		t.Fatalf("failed to route by openapi.yaml: %v", err)
	}

	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, err := io.ReadAll(r.Body)
		if err != nil {
			t.Errorf("failed to read the request body: %v", err)
		}
		documented := r.Clone(r.Context())
		documented.Body = io.NopCloser(bytes.NewReader(body))
		documented.Header.Set("Content-Type", "application/json")
		r.Body = io.NopCloser(bytes.NewReader(body))

		rec := httptest.NewRecorder()
		handler.ServeHTTP(rec, r)
		maps.Copy(w.Header(), rec.Header())
		w.WriteHeader(rec.Code)
		w.Write(rec.Body.Bytes())

		route, pathParams, err := router.FindRoute(documented)
		if err != nil {
			if rec.Code != http.StatusNotFound && rec.Code != http.StatusMethodNotAllowed {
				t.Errorf("%s %s isn't in openapi.yaml", r.Method, r.URL)
			}
			return
		}
		input := &openapi3filter.RequestValidationInput{
			Request:    documented,
			PathParams: pathParams,
			Route:      route,
			Options: &openapi3filter.Options{
				AuthenticationFunc:    openapi3filter.NoopAuthenticationFunc,
				IncludeResponseStatus: true,
			},
		}
		if rec.Code < 300 {
			if err := openapi3filter.ValidateRequest(r.Context(), input); err != nil {
				t.Errorf("%s %s got %d, but its request isn't as in openapi.yaml: %v", r.Method, r.URL, rec.Code, err)
			}
			for name := range r.URL.Query() {
				if route.Operation.Parameters.GetByInAndName(openapi3.ParameterInQuery, name) == nil {
					t.Errorf("%s %s got %d, but openapi.yaml doesn't have its parameter %s", r.Method, r.URL, rec.Code, name)
				}
			}
		}
		if err := openapi3filter.ValidateResponse(r.Context(), &openapi3filter.ResponseValidationInput{
			RequestValidationInput: input,
			Status:                 rec.Code,
			Header:                 rec.Header(),
			Body:                   io.NopCloser(bytes.NewReader(rec.Body.Bytes())),
			Options:                input.Options,
		}); err != nil {
			t.Errorf("%s %s got a %d response that isn't as in openapi.yaml: %v", r.Method, r.URL, rec.Code, err)
		}
	})
}

func TestOpenApi_IsValid(t *testing.T) {
	if err := apiDocument(t).Validate(t.Context()); err != nil {
		t.Errorf("openapi.yaml is invalid: %v", err)
	}
}

func TestOpenApi_HasEveryEndpoint(t *testing.T) {
	var documented []string
	for path, item := range apiDocument(t).Paths.Map() {
		for method := range item.Operations() {
			documented = append(documented, method+" "+path)
		}
	}
	registered := registeredEndpoints(t)

	for _, endpoint := range registered {
		if !slices.Contains(documented, endpoint) {
			t.Errorf("%s isn't in openapi.yaml", endpoint)
		}
	}
	for _, endpoint := range documented {
		if !slices.Contains(registered, endpoint) {
			t.Errorf("%s is in openapi.yaml but doesn't exist", endpoint)
		}
	}
}

// registeredEndpoints returns the patterns in routes.go, such as "GET /workouts/{workoutId}". It reads them
// from the source, as http.ServeMux can't list its patterns.
func registeredEndpoints(t *testing.T) []string {
	t.Helper()
	file, err := parser.ParseFile(token.NewFileSet(), "routes.go", nil, 0)
	if err != nil {
		t.Fatalf("failed to parse routes.go: %v", err)
	}

	var endpoints []string
	ast.Inspect(file, func(node ast.Node) bool {
		call, ok := node.(*ast.CallExpr)
		if !ok {
			return true
		}
		function, ok := call.Fun.(*ast.SelectorExpr)
		if !ok || (function.Sel.Name != "Handle" && function.Sel.Name != "HandleFunc") {
			return true
		}
		pattern, ok := call.Args[0].(*ast.BasicLit)
		if !ok {
			t.Fatal("expected every pattern in routes.go to be a string literal")
		}
		endpoint, err := strconv.Unquote(pattern.Value)
		if err != nil {
			t.Fatalf("failed to read the pattern %s: %v", pattern.Value, err)
		}
		endpoints = append(endpoints, endpoint)
		return true
	})
	if len(endpoints) == 0 {
		t.Fatal("found no endpoints in routes.go")
	}
	return endpoints
}

func TestOpenApi_SaysWhichEndpointsNeedLogin(t *testing.T) {
	doc := apiDocument(t)
	router := newTestRouter(t)

	for path, item := range doc.Paths.Map() {
		for method, operation := range item.Operations() {
			security := doc.Security
			if operation.Security != nil {
				security = *operation.Security
			}
			needsLogin := len(security) > 0

			rec := send(router, method, "", path)
			if got := rec.Code == http.StatusUnauthorized; got != needsLogin {
				t.Errorf("%s %s without a token got status %d, but openapi.yaml says needs login = %t", method, path, rec.Code, needsLogin)
			}
		}
	}
}

func TestOpenApi_DescribesTheContractFiles(t *testing.T) {
	// A status of 0 is the request.
	files := map[string]struct {
		method string
		path   string
		status int
	}{
		"login.request.json":                {http.MethodPost, "/login", 0},
		"login.response.json":               {http.MethodPost, "/login", http.StatusOK},
		"get_exercises.response.json":       {http.MethodGet, "/exercises", http.StatusOK},
		"post_exercises.request.json":       {http.MethodPost, "/exercises", 0},
		"post_exercises.response.json":      {http.MethodPost, "/exercises", http.StatusCreated},
		"get_templates.response.json":       {http.MethodGet, "/templates", http.StatusOK},
		"put_template.request.json":         {http.MethodPut, "/templates/{templateId}", 0},
		"put_template.response.json":        {http.MethodPut, "/templates/{templateId}", http.StatusCreated},
		"get_workouts.response.json":        {http.MethodGet, "/workouts", http.StatusOK},
		"workout.response.json":             {http.MethodGet, "/workouts/{workoutId}", http.StatusOK},
		"put_workout.request.json":          {http.MethodPut, "/workouts/{workoutId}", 0},
		"get_measurements.response.json":    {http.MethodGet, "/measurements", http.StatusOK},
		"measurement.response.json":         {http.MethodPut, "/measurements/{measurementId}", http.StatusCreated},
		"put_measurement.request.json":      {http.MethodPut, "/measurements/{measurementId}", 0},
		"get_friends.response.json":         {http.MethodGet, "/friends", http.StatusOK},
		"post_friend_requests.request.json": {http.MethodPost, "/friend-requests", 0},
	}

	paths, err := filepath.Glob(filepath.Join(contractDir, "*.json"))
	if err != nil {
		t.Fatal(err)
	}
	for _, path := range paths {
		name := filepath.Base(path)
		// The names of the global exercises aren't something the API is sent or answers.
		if _, ok := files[name]; !ok && name != "global_exercises.json" {
			t.Errorf("%s isn't checked against openapi.yaml", name)
		}
	}

	doc := apiDocument(t)
	for name, file := range files {
		t.Run(strings.TrimSuffix(name, ".json"), func(t *testing.T) {
			operation := doc.Paths.Value(file.path).GetOperation(file.method)
			var content openapi3.Content
			if file.status == 0 {
				content = operation.RequestBody.Value.Content
			} else {
				content = operation.Responses.Status(file.status).Value.Content
			}

			var value any
			if err := json.Unmarshal(testutil.ContractFile(t, name), &value); err != nil {
				t.Fatalf("failed to parse %s: %v", name, err)
			}
			if err := doc.ValidateSchemaJSON(content["application/json"].Schema.Value, value); err != nil {
				t.Errorf("%s isn't as in openapi.yaml: %v", name, err)
			}
		})
	}
}
