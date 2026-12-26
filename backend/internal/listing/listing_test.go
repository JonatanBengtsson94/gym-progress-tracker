package listing_test

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"reflect"
	"testing"
	"time"

	"github.com/JonatanBengtsson94/liftnotes/backend/internal/listing"
)

func TestParseFilter(t *testing.T) {
	until := time.Date(2026, 9, 30, 6, 30, 0, 123000000, time.UTC)
	for query, want := range map[string]listing.Filter{
		"user_id=2":           {UserIds: []uint32{2}},
		"user_id=2&user_id=3": {UserIds: []uint32{2, 3}},
		"user_id=2&until=2026-09-30T06:30:00.123Z":        {UserIds: []uint32{2}, Until: &until},
		"user_id=2&until=2026-09-30T08:30:00.123%2B02:00": {UserIds: []uint32{2}, Until: &until},
		"user_id=2&limit=30":                              {UserIds: []uint32{2}, Limit: new(30)},
	} {
		t.Run(query, func(t *testing.T) {
			rec := httptest.NewRecorder()

			got, ok := listing.ParseFilter(rec, httptest.NewRequest(http.MethodGet, "/workouts?"+query, nil))

			if !ok {
				t.Fatalf("expected the filter to be valid, got status %d", rec.Code)
			}
			if !reflect.DeepEqual(got, want) {
				t.Errorf("expected %+v, got %+v", want, got)
			}
		})
	}
}

func TestParseFilter_Invalid(t *testing.T) {
	for _, query := range []string{
		"", "limit=30", "user_id=", "user_id=abc", "user_id=me", "user_id=-1", "user_id=2&user_id=abc",
		"user_id=2&until=", "user_id=2&until=yesterday", "user_id=2&until=2026-09-30",
		"user_id=2&limit=", "user_id=2&limit=0", "user_id=2&limit=-1", "user_id=2&limit=many",
	} {
		t.Run(query, func(t *testing.T) {
			rec := httptest.NewRecorder()

			_, ok := listing.ParseFilter(rec, httptest.NewRequest(http.MethodGet, "/workouts?"+query, nil))

			if ok || rec.Code != http.StatusBadRequest {
				t.Errorf("expected status 400, got ok = %t and status %d", ok, rec.Code)
			}
		})
	}
}

type friendsFunc func(userId uint32, otherId uint32) (bool, error)

func (f friendsFunc) AreFriends(ctx context.Context, userId uint32, otherId uint32) (bool, error) {
	return f(userId, otherId)
}

func TestFilter_CheckAccess(t *testing.T) {
	dbErr := errors.New("db exploded")
	// User 1 is friends with 2 and 3, and it isn't known whether they are with 5.
	friends := friendsFunc(func(userId uint32, otherId uint32) (bool, error) {
		if otherId == 5 {
			return false, dbErr
		}
		return userId == 1 && (otherId == 2 || otherId == 3), nil
	})
	for name, tt := range map[string]struct {
		userIds []uint32
		want    error
	}{
		"oneself":              {[]uint32{1}, nil},
		"friends":              {[]uint32{2, 3}, nil},
		"oneself and a friend": {[]uint32{1, 2}, nil},
		"not a friend":         {[]uint32{4}, listing.ErrNotFriends},
		"not all are friends":  {[]uint32{2, 4}, listing.ErrNotFriends},
		"friendship unknown":   {[]uint32{5}, dbErr},
	} {
		t.Run(name, func(t *testing.T) {
			if err := (listing.Filter{UserIds: tt.userIds}).CheckAccess(t.Context(), friends, 1); !errors.Is(err, tt.want) {
				t.Errorf("expected error %v, got %v", tt.want, err)
			}
		})
	}
}
