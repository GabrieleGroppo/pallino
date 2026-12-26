package httpapi

import (
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/cloud"
)

// DTOs of the versions of a note's text. The note itself travels in POST /v1/sync: noteDTO is in dto_sync.go.

// noteVersionDTO is a text a note had, or was sent, and no longer has. body is absent in a list.
type noteVersionDTO struct {
	ID    string  `json:"id"`
	Title string  `json:"title"`
	Body  *string `json:"body,omitempty"`
	Bytes int64   `json:"bytes"`
	// text_updated_at is when its author wrote it, saved_at when the server set it aside.
	TextUpdatedAt time.Time `json:"text_updated_at"`
	SavedAt       time.Time `json:"saved_at"`
	// reason is "overwritten" or "lost".
	Reason string           `json:"reason"`
	Author versionAuthorDTO `json:"author"`
}

// versionAuthorDTO is who wrote a version. member_id is null when they are no longer in the space; name is the
// one they had there when the version was saved, and is empty only when the author is unknown.
type versionAuthorDTO struct {
	MemberID *string `json:"member_id"`
	Name     string  `json:"name"`
}

func versionFrom(v cloud.NoteVersion, withBody bool) noteVersionDTO {
	out := noteVersionDTO{ID: v.ID, Title: v.Title, Bytes: v.Bytes, TextUpdatedAt: v.TextUpdatedAt.UTC(), SavedAt: v.SavedAt.UTC(),
		Reason: v.Reason, Author: versionAuthorDTO{MemberID: linkFrom(v.AuthorID), Name: v.AuthorName}}
	if withBody {
		body := v.Body
		out.Body = &body
	}
	return out
}

// restoredNoteDTO answers a restore.
type restoredNoteDTO struct {
	Note noteDTO `json:"note"`
}
