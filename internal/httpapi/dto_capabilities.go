package httpapi

// The contract of GET /v1/capabilities (docs/API.md, "Capacità"). A client reads a missing `sync` as protocol 1,
// a server from before protocol 2: spaces and projects only.

// capabilitiesDTO says what this server can do, for a client to ask only for that.
type capabilitiesDTO struct {
	PushProjectID string `json:"push_project_id"`
	// PasswordReset is true when the server can send the link of who forgot their password (SMTP_HOST). An earlier
	// server has no such field, and no such route.
	PasswordReset bool                 `json:"password_reset"`
	Sync          syncCapabilitiesDTO  `json:"sync"`
	Agent         agentCapabilitiesDTO `json:"agent"`
}

// agentCapabilitiesDTO: API keys and what they may be granted (docs/API.md, "Chiavi API"). A server without it has
// no keys.
type agentCapabilitiesDTO struct {
	// Keys is how many keys one account may have; Page how many records one listing of a key returns at most.
	Keys int `json:"keys"`
	Page int `json:"page"`
	// Actions are, for each kind, the actions a grant may list, in the order a client shows them.
	Actions map[string][]string `json:"actions"`
}

// syncCapabilitiesDTO: the protocol of POST /v1/sync and what is around it. Sharing and versions are true; blobs
// is true when the server has a place for images (BLOB_DIR).
type syncCapabilitiesDTO struct {
	// Protocol is 2: the ordered round, with until and page.
	Protocol int `json:"protocol"`
	// Kinds are the kinds of content accepted in POST /v1/sync: "project", "note", "task".
	Kinds    []string `json:"kinds"`
	Sharing  bool     `json:"sharing"`
	Versions bool     `json:"versions"`
	Blobs    bool     `json:"blobs"`
	// ProjectIcons is true: a project's icon travels with it (migration 016). An earlier server refuses `icon`.
	ProjectIcons bool `json:"project_icons"`
	// SpaceLooks is true: a member's own icon and colour for a space travel with it (migration 017). An earlier
	// server refuses `look`.
	SpaceLooks bool      `json:"space_looks"`
	Limits     limitsDTO `json:"limits"`
}

// limitsDTO is cloud.Limits as it travels. Sizes are bytes, lengths are Unicode code points.
type limitsDTO struct {
	BodyBytes        int64 `json:"body_bytes"`
	Writes           int   `json:"writes"`
	PageRecords      int   `json:"page_records"`
	PageBytes        int64 `json:"page_bytes"`
	NoteTitleChars   int   `json:"note_title_chars"`
	NoteTextBytes    int64 `json:"note_text_bytes"`
	NoteDataBytes    int   `json:"note_data_bytes"`
	TaskDataBytes    int   `json:"task_data_bytes"`
	NoteBlobs        int   `json:"note_blobs"`
	BlobBytes        int64 `json:"blob_bytes"`
	SpaceBlobBytes   int64 `json:"space_blob_bytes"`
	SpaceMembers     int   `json:"space_members"`
	SpaceInvitations int   `json:"space_invitations"`
	NoteVersions     int   `json:"note_versions"`
}
