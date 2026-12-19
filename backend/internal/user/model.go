package user

import (
	"errors"
	"strconv"
)

var ErrUserNotFound = errors.New("user not found")
var ErrUsernameTaken = errors.New("username is already taken")
var ErrUserFieldsRequired = errors.New("username, first name and last name are required")

type User struct {
	UserId       uint32
	UserName     string
	PasswordHash string
	FirstName    string
	LastName     string
}

// ParseUserId parses a user id from a request path.
func ParseUserId(value string) (uint32, error) {
	// Ids are stored in an int4 column, so 31 bits is the most they can take.
	userId, err := strconv.ParseUint(value, 10, 31)
	return uint32(userId), err
}
