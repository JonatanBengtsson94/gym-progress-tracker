package measurement_test

import (
	"context"
	"errors"
	"log"
	"os"
	"path/filepath"
	"reflect"
	"testing"
	"time"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/measurement"
	"github.com/JonatanBengtsson94/liftnotes/backend/internal/testutil"
	"github.com/jackc/pgx/v5/pgxpool"
)

var testPool *pgxpool.Pool

// The seeded users.
const (
	aliceId = 1
	bobId   = 2
)

func TestMain(m *testing.M) {
	pool, teardown, err := testutil.StartPostgres(context.Background(), filepath.Join("testdata", "seed.sql"))
	if err != nil {
		log.Fatalf("failed to set up test database: %v", err)
	}
	testPool = pool

	code := m.Run()

	teardown()
	os.Exit(code)
}

// newRepo returns a repository over a database without measurements.
func newRepo(t *testing.T) *measurement.PostgresMeasurementRepository {
	t.Helper()
	if _, err := testPool.Exec(t.Context(), `DELETE FROM measurements`); err != nil {
		t.Fatalf("failed to clear measurements: %v", err)
	}
	return measurement.NewPostgresMeasurementRepository(testPool)
}

// weighIn is a measurement of only the weight, in September 2026.
func weighIn(id int, day int, grams uint32) measurement.Measurement {
	return measurement.Measurement{
		MeasurementId: testutil.Id(id),
		MeasuredAt:    time.Date(2026, 9, day, 7, 30, 0, 0, time.UTC),
		Values:        measurement.Values{WeightGrams: new(grams)},
	}
}

func mustPut(t *testing.T, repo *measurement.PostgresMeasurementRepository, userId uint32, m measurement.Measurement) (created bool) {
	t.Helper()
	created, err := repo.PutMeasurement(t.Context(), userId, m)
	if err != nil {
		t.Fatalf("PutMeasurement returned error: %v", err)
	}
	return created
}

// assertMeasurements checks that the user's measurements are want, whose UserId doesn't have to be set.
func assertMeasurements(t *testing.T, repo *measurement.PostgresMeasurementRepository, userId uint32, want ...measurement.Measurement) {
	t.Helper()
	got, err := repo.GetMeasurements(t.Context(), listing.Filter{UserIds: []uint32{userId}})
	if err != nil {
		t.Fatalf("GetMeasurements returned error: %v", err)
	}
	for i := range want {
		want[i].UserId = userId
	}
	if got == nil {
		t.Error("expected a list that isn't nil")
	}
	if len(got) == 0 && len(want) == 0 {
		return
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("expected measurements %+v, got %+v", want, got)
	}
}

func TestMeasurementRepository_StoresEveryValue(t *testing.T) {
	repo := newRepo(t)
	all := weighIn(1, 30, 82500)
	all.Values = measurement.Values{
		WeightGrams:             new(uint32(82500)),
		ShouldersMillimeters:    new(uint32(1001)),
		ChestMillimeters:        new(uint32(1002)),
		WaistMillimeters:        new(uint32(1003)),
		HipsMillimeters:         new(uint32(1004)),
		LeftArmMillimeters:      new(uint32(1005)),
		RightArmMillimeters:     new(uint32(1006)),
		LeftForearmMillimeters:  new(uint32(1011)),
		RightForearmMillimeters: new(uint32(1012)),
		LeftThighMillimeters:    new(uint32(1007)),
		RightThighMillimeters:   new(uint32(1008)),
		LeftCalfMillimeters:     new(uint32(1009)),
		RightCalfMillimeters:    new(uint32(1010)),
	}

	if created := mustPut(t, repo, aliceId, all); !created {
		t.Error("expected the measurement to be created")
	}

	assertMeasurements(t, repo, aliceId, all)
}

func TestMeasurementRepository_ListsNewestFirst(t *testing.T) {
	repo := newRepo(t)
	oldest, middle, newest := weighIn(3, 16, 84000), weighIn(1, 23, 83100), weighIn(2, 30, 82500)
	for _, m := range []measurement.Measurement{middle, newest, oldest} {
		mustPut(t, repo, aliceId, m)
	}

	assertMeasurements(t, repo, aliceId, newest, middle, oldest)
}

func TestMeasurementRepository_GetMeasurements_Filter(t *testing.T) {
	repo := newRepo(t)
	mustPut(t, repo, aliceId, weighIn(1, 16, 63000))
	mustPut(t, repo, bobId, weighIn(2, 23, 83100))
	mustPut(t, repo, aliceId, weighIn(3, 30, 62500))
	until := weighIn(2, 23, 83100).MeasuredAt

	for name, tt := range map[string]struct {
		filter listing.Filter
		want   []int
	}{
		"several users":           {listing.Filter{UserIds: []uint32{aliceId, bobId}}, []int{3, 2, 1}},
		"until includes the time": {listing.Filter{UserIds: []uint32{aliceId, bobId}, Until: &until}, []int{2, 1}},
		"limit":                   {listing.Filter{UserIds: []uint32{aliceId, bobId}, Limit: new(2)}, []int{3, 2}},
		"all at once":             {listing.Filter{UserIds: []uint32{aliceId}, Until: &until, Limit: new(1)}, []int{1}},
	} {
		t.Run(name, func(t *testing.T) {
			got, err := repo.GetMeasurements(t.Context(), tt.filter)
			if err != nil {
				t.Fatalf("GetMeasurements returned error: %v", err)
			}

			if len(got) != len(tt.want) {
				t.Fatalf("expected measurements %v, got %+v", tt.want, got)
			}
			for i, id := range tt.want {
				wantUserId := map[int]uint32{1: aliceId, 2: bobId, 3: aliceId}[id]
				if got[i].MeasurementId != testutil.Id(id) || got[i].UserId != wantUserId {
					t.Errorf("expected user %d's measurement %d at %d, got %+v", wantUserId, id, i, got[i])
				}
			}
		})
	}
}

func TestMeasurementRepository_PutReplacesTheTimeAndEveryValue(t *testing.T) {
	repo := newRepo(t)
	mustPut(t, repo, aliceId, weighIn(1, 23, 83100))
	replacement := weighIn(1, 24, 0)
	replacement.Values = measurement.Values{
		ShouldersMillimeters:    new(uint32(2001)),
		ChestMillimeters:        new(uint32(2002)),
		WaistMillimeters:        new(uint32(2003)),
		HipsMillimeters:         new(uint32(2004)),
		LeftArmMillimeters:      new(uint32(2005)),
		RightArmMillimeters:     new(uint32(2006)),
		LeftForearmMillimeters:  new(uint32(2011)),
		RightForearmMillimeters: new(uint32(2012)),
		LeftThighMillimeters:    new(uint32(2007)),
		RightThighMillimeters:   new(uint32(2008)),
		LeftCalfMillimeters:     new(uint32(2009)),
		RightCalfMillimeters:    new(uint32(2010)),
	}

	if created := mustPut(t, repo, aliceId, replacement); created {
		t.Error("expected the measurement to be replaced, not created")
	}

	assertMeasurements(t, repo, aliceId, replacement)
}

func TestMeasurementRepository_StoresTimesFromOtherTimeZones(t *testing.T) {
	repo := newRepo(t)
	want := weighIn(1, 30, 82500)
	sent := want
	sent.MeasuredAt = want.MeasuredAt.In(time.FixedZone("", 2*60*60))

	mustPut(t, repo, aliceId, sent)

	assertMeasurements(t, repo, aliceId, want)
}

func TestMeasurementRepository_PutIdOfAnotherUser(t *testing.T) {
	repo := newRepo(t)
	alices := weighIn(1, 30, 62500)
	mustPut(t, repo, aliceId, alices)

	_, err := repo.PutMeasurement(t.Context(), bobId, weighIn(1, 30, 82500))

	if !errors.Is(err, measurement.ErrMeasurementIdTaken) {
		t.Errorf("expected ErrMeasurementIdTaken, got %v", err)
	}
	assertMeasurements(t, repo, aliceId, alices)
	assertMeasurements(t, repo, bobId)
}

func TestMeasurementRepository_DeleteLeavesTheOthers(t *testing.T) {
	repo := newRepo(t)
	kept, deleted, bobs := weighIn(1, 23, 83100), weighIn(2, 30, 82500), weighIn(3, 30, 90000)
	mustPut(t, repo, aliceId, kept)
	mustPut(t, repo, aliceId, deleted)
	mustPut(t, repo, bobId, bobs)

	// The second deletion of alice's finds nothing to delete, and bob's isn't hers to delete.
	for _, m := range []measurement.Measurement{deleted, deleted, bobs} {
		if err := repo.DeleteMeasurement(t.Context(), aliceId, m.MeasurementId); err != nil {
			t.Fatalf("DeleteMeasurement returned error: %v", err)
		}
	}

	assertMeasurements(t, repo, aliceId, kept)
	assertMeasurements(t, repo, bobId, bobs)
}
