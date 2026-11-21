package cloud

import "time"

// Limits are the numbers a client has to respect before sending. GET /v1/capabilities announces them, so they are
// part of the contract: change one here, in docs/API.md and in its test together.
type Limits struct {
	// One POST /v1/sync.
	BodyBytes   int64 // request body
	Writes      int   // projects + notes + tasks + deleted in one request
	PageRecords int   // records and deletions in one page of the pull
	PageBytes   int64 // note text and data in one page; a page always holds at least one record

	// One record.
	NoteTitleChars int   // runes
	NoteTextBytes  int64 // title + body, UTF-8
	NoteDataBytes  int   // the `data` object of a note, as sent
	TaskDataBytes  int   // the `data` object of a task, as sent
	NoteBlobs      int   // images one note's text declares

	// Images.
	BlobBytes      int64 // one image
	SpaceBlobBytes int64 // all the images of one space

	// Sharing.
	SpaceMembers     int // memberships of one space, owner included
	SpaceInvitations int // pending invitations of one space
	InvitationLife   time.Duration

	// Versions of a note's text.
	NoteVersions int // kept for one note; the oldest go first
	// VersionWindow: the same account overwriting its own text again within this time is still writing it, and no
	// version is kept in between.
	VersionWindow time.Duration

	// API keys.
	AccountKeys int // keys of one account, expired ones included
	KeyPage     int // records one listing of a key returns at most
}

// DefaultLimits are the limits of this release.
var DefaultLimits = Limits{
	BodyBytes:   4 << 20,
	Writes:      200,
	PageRecords: 500,
	PageBytes:   2 << 20,

	NoteTitleChars: 500,
	NoteTextBytes:  1 << 20,
	NoteDataBytes:  4 << 10,
	TaskDataBytes:  16 << 10,
	NoteBlobs:      100,

	BlobBytes:      10 << 20,
	SpaceBlobBytes: 1 << 30,

	SpaceMembers:     50,
	SpaceInvitations: 20,
	InvitationLife:   7 * 24 * time.Hour,

	NoteVersions:  50,
	VersionWindow: 10 * time.Minute,

	AccountKeys: 20,
	KeyPage:     200,
}
