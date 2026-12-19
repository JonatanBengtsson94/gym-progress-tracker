package friend

import (
	"context"
	"errors"
	"net/http"

	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/httpx"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/identity"
	"github.com/JonatanBengtsson94/gym-progress-tracker/backend/internal/user"
)

type FriendService interface {
	GetFriends(context.Context, uint32) (Friends, error)
	SendRequest(ctx context.Context, userId uint32, userName string) error
	AcceptRequest(ctx context.Context, userId uint32, otherId uint32) error
	RemoveFriend(ctx context.Context, userId uint32, otherId uint32) error
}

type FriendHandler struct {
	service FriendService
}

func NewFriendHandler(service FriendService) *FriendHandler {
	return &FriendHandler{service: service}
}

type FriendsResponse struct {
	Friends          []user.UserResponse `json:"friends"`
	IncomingRequests []user.UserResponse `json:"incoming_requests"`
	SentRequests     []user.UserResponse `json:"sent_requests"`
}

// toUserResponses never returns nil, so no users serializes as an empty array.
func toUserResponses(users []user.User) []user.UserResponse {
	responses := make([]user.UserResponse, len(users))
	for i, u := range users {
		responses[i] = user.UserResponse{UserId: u.UserId, UserName: u.UserName, FirstName: u.FirstName, LastName: u.LastName}
	}
	return responses
}

// GetFriends lists the user's friends, the users who have sent them a friend request and the users
// they have sent one to, each sorted by name.
func (h *FriendHandler) GetFriends(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	friends, err := h.service.GetFriends(r.Context(), userId)
	if err != nil {
		httpx.InternalError(w, err)
		return
	}

	httpx.WriteJSON(w, http.StatusOK, FriendsResponse{
		Friends:          toUserResponses(friends.Friends),
		IncomingRequests: toUserResponses(friends.IncomingRequests),
		SentRequests:     toUserResponses(friends.SentRequests),
	})
}

type sendRequestRequest struct {
	UserName string `json:"user_name"`
}

// SendRequest sends a friend request to the user with exactly the user_name in the body, and responds
// 204 No Content. If that user has already sent one, the two become friends instead. Sending a request
// again, or to a friend, changes nothing. An unknown user_name is 404 Not Found, and the user's own is
// 400 Bad Request.
func (h *FriendHandler) SendRequest(w http.ResponseWriter, r *http.Request) {
	userId, ok := identity.RequireUserId(w, r)
	if !ok {
		return
	}

	var req sendRequestRequest
	if !httpx.DecodeJSONBody(w, r, &req) {
		return
	}

	err := h.service.SendRequest(r.Context(), userId, req.UserName)
	switch {
	case errors.Is(err, user.ErrUserNotFound):
		http.Error(w, "User not found", http.StatusNotFound)
		return
	case errors.Is(err, ErrCannotBefriendSelf):
		http.Error(w, "Cannot send a friend request to yourself", http.StatusBadRequest)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}

// AcceptRequest accepts the friend request from the user with the user_id in the path, and responds
// 204 No Content. Accepting a friend again changes nothing. Without a request from them it is 404 Not
// Found, whether or not the user exists.
func (h *FriendHandler) AcceptRequest(w http.ResponseWriter, r *http.Request) {
	userId, otherId, ok := requireUserIds(w, r)
	if !ok {
		return
	}

	err := h.service.AcceptRequest(r.Context(), userId, otherId)
	switch {
	case errors.Is(err, ErrRequestNotFound):
		http.Error(w, "Friend request not found", http.StatusNotFound)
		return
	case err != nil:
		httpx.InternalError(w, err)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}

// RemoveFriend ends the friendship with the user with the user_id in the path, declines their friend
// request or cancels the one sent to them, and responds 204 No Content, also if there was nothing to
// remove.
func (h *FriendHandler) RemoveFriend(w http.ResponseWriter, r *http.Request) {
	userId, otherId, ok := requireUserIds(w, r)
	if !ok {
		return
	}

	if err := h.service.RemoveFriend(r.Context(), userId, otherId); err != nil {
		httpx.InternalError(w, err)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}

// requireUserIds returns the authenticated user's id and the one in the path. If either is missing or
// invalid, it writes the error response and returns ok=false.
func requireUserIds(w http.ResponseWriter, r *http.Request) (userId uint32, otherId uint32, ok bool) {
	userId, ok = identity.RequireUserId(w, r)
	if !ok {
		return 0, 0, false
	}
	otherId, err := user.ParseUserId(r.PathValue("userId"))
	if err != nil {
		http.Error(w, "Invalid user_id", http.StatusBadRequest)
		return 0, 0, false
	}
	return userId, otherId, true
}
