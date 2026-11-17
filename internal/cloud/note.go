package cloud

import (
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"strings"
	"time"
	"unicode/utf8"
)

// A note on the server is an envelope the server reads and a content it only keeps.
//
// The envelope: ID, space, project, instants, revisions. The server needs them to order changes, to authorize
// and to keep links whole.
//
// The content: Data, a JSON object with what the note is besides its text (type: note, list, template or
// bookmark; pinned; archived; tags; created_at…). The server checks its size and that it is an object, stores it
// and gives it back; it never looks inside. Its shape is a contract among clients: docs/DATA.md.
//
// The text (title and body, Markdown) is a part of its own, with its own revision and instant: pinning a note of
// 500 KB does not send its text again, and does not conflict with who is writing it elsewhere. Lists and
// bookmarks are notes: their items, link and description are in the body.

// NoteState is a client's copy of a note, sent to synchronize it.
type NoteState struct {
	ID, SpaceID string
	ProjectID   string // empty for none
	// UpdatedAt and BaseRevision are those of the header: space, project and Data.
	UpdatedAt    time.Time
	BaseRevision int64
	Data         []byte
	// Text is nil when the text did not change on this client since it last synchronized it.
	Text *NoteText
}

// NoteText is the text of a note as a client sends it, decided on its own by Decide against the note's
// TextRevision.
type NoteText struct {
	Title, Body  string
	UpdatedAt    time.Time
	BaseRevision int64
	Blobs        []BlobRef
}

// Note is a note as the server holds it.
type Note struct {
	ID, SpaceID string
	ProjectID   string
	UpdatedAt   time.Time
	// Revision is the note's place in the stream: its last change, of header or text.
	Revision int64
	// UpdatedBy is the membership, in the note's space, of who last changed the header; empty when they are no
	// longer a member.
	UpdatedBy string
	Data      []byte
	// TextRevision is the revision of the last change of the text: what a client sends back as its text's base.
	TextRevision int64
	// Text is nil where the contract says the text does not travel (docs/API.md, "Quando viaggia il testo").
	Text *StoredText
}

// StoredText is the text of a note as the server holds it.
type StoredText struct {
	Title, Body string
	UpdatedAt   time.Time
	UpdatedBy   string // membership of who wrote it; empty when they are no longer a member
	Blobs       []BlobRef
}

// Why a text became a version.
const (
	// VersionOverwritten: it was the note's text, and a later write replaced it.
	VersionOverwritten = "overwritten"
	// VersionLost: it never was the note's text. It arrived from a device that had not seen the current one and was
	// older than it, so the current one stayed.
	VersionLost = "lost"
)

// NoteVersion is a text a note had, or was sent, and no longer has. Nothing a member wrote is dropped: the latest
// change wins, and what it replaced or beat stays here to be read and brought back.
type NoteVersion struct {
	ID, NoteID string
	Title      string
	// Body is empty in a list of versions; Bytes is always the size of title and body.
	Body  string
	Bytes int64
	// TextUpdatedAt is when its author wrote it; SavedAt is when the server set it aside.
	TextUpdatedAt time.Time
	SavedAt       time.Time
	Reason        string
	// AuthorID is the membership of who wrote it, empty when they are no longer a member; AuthorName is their name
	// in the space when the version was saved, kept after they leave.
	AuthorID   string
	AuthorName string
}

// NoteFault says what makes a note unusable on its own, as the `reason` of an `invalid` outcome, or "" when it is
// fine. The first that applies, in this order:
//
//	"updated_at"         UpdatedAt is zero
//	"base_revision"      BaseRevision < 0
//	"data"               Data is not one JSON object, or is longer than l.NoteDataBytes
//	"text.updated_at"    Text.UpdatedAt is zero
//	"text.base_revision" Text.BaseRevision < 0
//	"title"              not valid UTF-8, more than l.NoteTitleChars runes, or holds NUL, CR or LF
//	"body"               not valid UTF-8, holds NUL, or title+body are longer than l.NoteTextBytes
//	"blobs"              more than l.NoteBlobs, a File that ValidBlobFile refuses, one twice, or negative W, H, Bytes
//
// IDs are not checked here: an ID that is not a UUID fails the whole request (httpapi/sync.go). An empty title or
// body is fine.
func NoteFault(n NoteState, l Limits) string {
	switch {
	case n.UpdatedAt.IsZero():
		return "updated_at"
	case n.BaseRevision < 0:
		return "base_revision"
	case !jsonObject(n.Data, l.NoteDataBytes):
		return "data"
	case n.Text == nil:
		return ""
	case n.Text.UpdatedAt.IsZero():
		return "text.updated_at"
	case n.Text.BaseRevision < 0:
		return "text.base_revision"
	case !utf8.ValidString(n.Text.Title) || utf8.RuneCountInString(n.Text.Title) > l.NoteTitleChars || strings.ContainsAny(n.Text.Title, "\x00\r\n"):
		return "title"
	case !utf8.ValidString(n.Text.Body) || strings.ContainsRune(n.Text.Body, 0) || int64(len(n.Text.Title)+len(n.Text.Body)) > l.NoteTextBytes:
		return "body"
	case !validBlobs(n.Text.Blobs, l.NoteBlobs):
		return "blobs"
	}
	return ""
}

// jsonObject reports whether data is one JSON object of at most limit bytes.
func jsonObject(data []byte, limit int) bool {
	trimmed := bytes.TrimSpace(data)
	return len(data) <= limit && len(trimmed) > 0 && trimmed[0] == '{' && json.Valid(data)
}

func validBlobs(refs []BlobRef, limit int) bool {
	if len(refs) > limit {
		return false
	}
	seen := map[string]bool{}
	for _, b := range refs {
		hash, ok := ValidBlobFile(b.File)
		if !ok || seen[hash] || b.W < 0 || b.H < 0 || b.Bytes < 0 {
			return false
		}
		seen[hash] = true
	}
	return true
}

// TextHash is the SHA-256 of a text: of the title, one 0x00 byte, and the body, as UTF-8. The server compares
// hashes to tell a repeated send from a change, and to keep one text from becoming two versions. It never travels.
func TextHash(title, body string) [32]byte {
	return sha256.Sum256([]byte(title + "\x00" + body))
}
