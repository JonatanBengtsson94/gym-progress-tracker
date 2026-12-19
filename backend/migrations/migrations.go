// Package migrations holds the SQL files that build the database's schema, run in order of the
// number in their names.
package migrations

import "embed"

//go:embed *.sql
var Files embed.FS
