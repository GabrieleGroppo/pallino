package httpapi_test

import "testing"

// Phase 1: the protocol. One revision counter for the server, the ordered round with `until` and `page`, `kind`
// in deletions, capabilities and limits. Spaces and projects only: no new kind of content yet.
//
// Each test below is a description to write the body from: what is there, what is done, what must be true.
// "A and B" are devices or accounts; "since" is the cursor a device sends; "head" is the `revision` of an answer.

// One counter orders every write of the server; an account's head is the last revision that concerns it.
//
// Two accounts that share nothing. A creates a project, then B creates one, then A creates another.
//   - Each project's revision is greater than the one written before it, whoever wrote it.
//   - A's head is the revision of A's last project; B's head is the revision of B's project: a write of B does
//     not move A's head, and A's round from its cursor delivers nothing of B.
func TestRevisionsAreOneCounterForTheServer(t *testing.T) { phase(t, 1) }

// A round is paged by `page`, and the cursor moves only when the round is over.
//
// Server with Limits.PageRecords = 2. One account with 5 projects, pulling from since 0.
//   - The first answer has 2 projects, more = true, a non-empty page, next_since = 0 and until = head.
//   - Sending each page back (same since) delivers the rest: 2, then 1. The last has more = false, page = "",
//     next_since = until.
//   - Each of the 5 projects arrived exactly once, in order of revision.
//   - A round from the new cursor delivers nothing, with more = false and next_since = until = head.
func TestRoundPagesWithUntilAndPage(t *testing.T) { phase(t, 1) }

// Nothing changed during a round is skipped: it is delivered in the round or in the next one.
//
// PageRecords = 2, 5 projects, device A pulls from 0 and stops after the first page. Device B then renames the
// first project (already delivered to A) and creates a sixth.
//   - A's remaining pages keep the `until` of its first page, and end with next_since = that until.
//   - A's next round, from that cursor, delivers the renamed project and the sixth (each may also have arrived in
//     the first round: a device applies what it receives idempotently, by revision).
//   - Keeping, for each ID, the highest revision received over the two rounds, A holds the 6 projects as the
//     server has them.
func TestRoundSkipsNothingChangedMeanwhile(t *testing.T) { phase(t, 1) }

// Writes travel with any page, and their outcomes do not depend on the page.
//
// PageRecords = 2, 5 projects. The request that asks for the second page also carries a new project.
//   - Its answer has the outcome of that project ("settled", with its record) and the second page of the round.
//   - `until` is still that of the first page: the new project's revision is past it, and the next round brings it.
func TestRoundTakesWritesOnAnyPage(t *testing.T) { phase(t, 1) }

// A page the server did not issue is an error of protocol.
//
//   - page = "nonsense", a valid base64url of something else, a page naming an unknown stage, a page longer than
//     512 characters: 400 invalid_input, and nothing in the same request is written.
//   - a negative since: 400 invalid_input.
func TestRoundRefusesAPageItDidNotIssue(t *testing.T) { phase(t, 1) }

// A deletion names its kind, and the answer says where the record was.
//
// One account, a space, two projects.
//   - Deleting the first with {"kind":"project", …} and the second with no kind both answer "settled" with
//     `deleted`: a missing kind is "project".
//   - In the answer's `deleted`, and in the outcomes, each has kind "project" and the space_id of the space.
//   - {"kind":"folder", …}: 400 invalid_input for the whole request.
//   - The same ID under two kinds in one request is fine (IDs are unique per kind); the same kind and ID twice is
//     400 invalid_input.
func TestDeletionsCarryTheirKind(t *testing.T) { phase(t, 1) }

// A device with no cursor is sent no deletions: it has nothing to delete.
//
// One account creates and deletes a project.
//   - A round from since 0 has an empty `deleted`.
//   - A round from any cursor before the deletion has it.
func TestFirstRoundSendsNoDeletions(t *testing.T) { phase(t, 1) }

// The server says what it can do, and its limits.
//
// GET /v1/capabilities, without a token.
//   - sync.protocol is 2; sync.kinds holds "project" (and, as their phases land, "note" and "task");
//   - sync.sharing, sync.versions and sync.blobs are booleans, true from phases 2, 3 and 5 (blobs only when the
//     server has a place for images);
//   - sync.limits has every field of limitsDTO, equal to cloud.DefaultLimits; with other Options.Limits, those.
//   - push_project_id is still there.
func TestCapabilitiesAnnounceSyncAndLimits(t *testing.T) { phase(t, 1) }

// The limits of one request.
//
//   - A body of 3 MiB of valid JSON is accepted (the limit was 1 MiB); one past Limits.BodyBytes is 413
//     body_too_large.
//   - Limits.Writes + 1 records and deletions in one request, counted together across kinds: 400 invalid_input,
//     and nothing is written. Exactly Limits.Writes is fine.
//   - POST /v1/sync has a deadline of 60 seconds, not the 10 of the other routes: with a store that takes 12
//     seconds (a transaction holding the shared lock from the test), the request still answers 200.
func TestRoundLimits(t *testing.T) { phase(t, 1) }

// Migration 009 keeps what devices already have.
//
// A database at 008 with two accounts, each with a space, projects, a project tombstone and a cursor at its
// head; one account's head is higher than the other's. Then every migration is applied.
//   - A round of each account from its old cursor, with its old epoch, answers 200 with nothing to deliver: no
//     reset, no project delivered twice.
//   - The next write of the account with the LOWER head takes a revision higher than the other account's head.
//   - Each account's project tombstone from before is still delivered to a device of that account whose cursor is
//     before it, and to nobody else.
//   - Sending again a project that was deleted before the migration, with an older time, still loses to its
//     tombstone.
func TestMigrationToSharedRevisionsKeepsCursors(t *testing.T) { phase(t, 1) }

// The tests of today that the new protocol changes are listed in docs/TESTS.md, "Test esistenti che cambiano":
// TestContentPaginationAndAcknowledgementOutsidePage reads next_since page by page and has to follow `page`.
