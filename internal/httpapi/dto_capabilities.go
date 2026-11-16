package httpapi

// The contract of GET /v1/capabilities once phase 1 is done (docs/API.md, "Capacità"). Today the route answers
// only push_project_id (capabilities.go); a client reads a missing `sync` as protocol 1: spaces and projects.

// capabilitiesDTO says what this server can do, for a client to ask only for that.
type capabilitiesDTO struct {
	PushProjectID string              `json:"push_project_id"`
	Sync          syncCapabilitiesDTO `json:"sync"`
}

// syncCapabilitiesDTO: the protocol of POST /v1/sync and what is around it. Each phase turns on what it brings:
// kinds gains "note" in phase 3 and "task" in phase 4, sharing is true from phase 2, versions from phase 3, blobs
// from phase 5 when BLOB_DIR is set.
type syncCapabilitiesDTO struct {
	// Protocol is 2: the ordered round, with until and page.
	Protocol int `json:"protocol"`
	// Kinds are the kinds of content accepted in POST /v1/sync: "project", "note", "task".
	Kinds    []string  `json:"kinds"`
	Sharing  bool      `json:"sharing"`
	Versions bool      `json:"versions"`
	Blobs    bool      `json:"blobs"`
	Limits   limitsDTO `json:"limits"`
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
