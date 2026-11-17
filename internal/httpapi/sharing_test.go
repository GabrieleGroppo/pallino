package httpapi_test

import (
	"bufio"
	"context"
	"crypto/sha256"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/auth"
	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
)

// Phase 2: sharing. Invitations, members, roles, spaces that go away for one account, and content seen by
// everyone in a space. With projects alone it is already provable from two accounts.
//
// "The owner" made the space; "a member" joined it by invitation; "an outsider" is an account that is not in it.
// f.shared("owner", "member") gives a space with both in it.

// ---- invitations

// An invitation is made by the owner, previewed and accepted by another account, once.
//
// The owner creates an invitation for its space.
//   - 201 with id, link and expires_at 7 days from now (within a minute). The link is
//     "https://pallino.test/invite#" followed by 43 base64url characters.
//   - The owner's list shows it "pending", accepted_by and accepted_at null. Nothing in the list holds the secret.
//   - Another account previews the secret: the space's id, name and palette, the owner's username and name in
//     the space, members = 1, expires_at, server = "https://pallino.test".
//   - It accepts with name "Anna": 200 with the space, role "member", its own membership_id, owner = the owner's
//     username, members = the owner first and then Anna.
//   - The list now shows it "accepted", with that account's username and the time.
//   - A third account previewing or accepting the same secret gets 410 gone.
func TestInvitationIsMadePreviewedAndAcceptedOnce(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	_, anna := f.account("anna")
	_, third := f.account("third")
	space := f.space(owner.AccessToken, "Casa")
	created := parse[invitationCreatedJSON](t, f.call("POST", "/v1/spaces/"+space.ID+"/invitations", nil, owner.AccessToken, 201))
	if d := time.Until(created.ExpiresAt) - 7*24*time.Hour; d > time.Minute || d < -time.Minute {
		t.Fatalf("expires_at %v is not 7 days from now", created.ExpiresAt)
	}
	prefix := publicURL + "/invite#"
	secret := strings.TrimPrefix(created.Link, prefix)
	if decoded, err := base64.RawURLEncoding.Strict().DecodeString(secret); !strings.HasPrefix(created.Link, prefix) || len(secret) != 43 || err != nil || len(decoded) != 32 {
		t.Fatalf("link %q is not %s followed by 43 base64url characters", created.Link, prefix)
	}
	raw := f.call("GET", "/v1/spaces/"+space.ID+"/invitations", nil, owner.AccessToken, 200)
	if strings.Contains(string(raw), secret) {
		t.Fatal("the list holds the secret")
	}
	list := parse[[]invitationJSON](t, raw)
	if len(list) != 1 || list[0].ID != created.ID || list[0].Status != "pending" || list[0].AcceptedBy != nil || list[0].AcceptedAt != nil {
		t.Fatalf("bad pending invitation: %+v", list)
	}
	preview := parse[previewJSON](t, f.call("POST", "/v1/invitations/preview", map[string]string{"token": secret}, anna.AccessToken, 200))
	if preview.SpaceID != space.ID || preview.SpaceName != "Casa" || preview.Palette != space.Palette || preview.Owner.Username != "owner" ||
		preview.Owner.Name != "owner" || preview.Members != 1 || !preview.ExpiresAt.Equal(created.ExpiresAt) || preview.Server != publicURL {
		t.Fatalf("bad preview: %+v", preview)
	}
	joined := f.join(anna.AccessToken, secret, "Anna")
	if joined.ID != space.ID || joined.Role != "member" || joined.MembershipID == "" || joined.MembershipID == space.MembershipID || joined.Owner != "owner" ||
		len(joined.Members) != 2 || joined.Members[0].ID != space.MembershipID || joined.Members[0].Role != "owner" ||
		joined.Members[1].ID != joined.MembershipID || joined.Members[1].Name != "Anna" || joined.Members[1].Role != "member" {
		t.Fatalf("bad space joined: %+v", joined)
	}
	list = parse[[]invitationJSON](t, f.call("GET", "/v1/spaces/"+space.ID+"/invitations", nil, owner.AccessToken, 200))
	if len(list) != 1 || list[0].Status != "accepted" || list[0].AcceptedBy == nil || *list[0].AcceptedBy != "anna" || list[0].AcceptedAt == nil || time.Since(*list[0].AcceptedAt) > time.Minute {
		t.Fatalf("bad accepted invitation: %+v", list)
	}
	for _, path := range []string{"/v1/invitations/preview", "/v1/invitations/accept"} {
		if code := f.refused("POST", path, map[string]string{"token": secret}, third.AccessToken, 410); code != "gone" {
			t.Fatalf("%s of a used invitation: %s", path, code)
		}
	}
}

// The server keeps the digest of a secret, never the secret.
//
// After creating an invitation, no column of space_invitations holds the secret's text or its 32 decoded bytes;
// the digest column is the SHA-256 that auth.TokenHash gives for the secret.
func TestInvitationSecretIsNotStored(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	space := f.space(owner.AccessToken, "Casa")
	secret := f.invite(owner.AccessToken, space.ID)
	decoded, _ := base64.RawURLEncoding.DecodeString(secret)
	var row, digest string
	if err := f.store.DB.QueryRow(`SELECT row_to_json(i)::text,encode(digest,'hex') FROM space_invitations i`).Scan(&row, &digest); err != nil {
		t.Fatal(err)
	}
	if strings.Contains(row, secret) || strings.Contains(strings.ToLower(row), hex.EncodeToString(decoded)) || strings.Contains(row, base64.StdEncoding.EncodeToString(decoded)) {
		t.Fatalf("the secret is in the row: %s", row)
	}
	sum := sha256.Sum256([]byte(secret))
	if digest != hex.EncodeToString(auth.TokenHash(secret)) || digest != hex.EncodeToString(sum[:]) {
		t.Fatalf("digest %s is not the SHA-256 of the secret", digest)
	}
}

// Who can't do what with invitations.
//
//   - Creating, listing or revoking for a space one is not in: 404 not_found, as for a space that does not exist.
//   - The same three by a member who is not the owner: 403 forbidden.
//   - Preview and accept without a token: 401. With a token that is not 43 base64url characters: 400 invalid_input.
//   - A secret nobody issued: 404 not_found.
//   - An invitation whose expires_at is in the past (set in the database): 410 gone, and "expired" in the list.
//   - A revoked one: revoke answers 204; then preview and accept are 410, the list says "revoked", and revoking it
//     again, or revoking one that was accepted, is 404.
//   - Accepting an invitation to a space one is already in, the owner included: 409 already_member, and the
//     invitation is still "pending".
//   - Accepting with a name of 101 characters or with a line break: 400 invalid_input. With no name, or an empty
//     one, the name in the space is the account's username.
func TestInvitationRefusals(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	_, outsider := f.account("outsider")
	invitations := "/v1/spaces/" + space + "/invitations"
	pending := parse[invitationCreatedJSON](t, f.call("POST", invitations, nil, owner, 201))
	for _, c := range []struct {
		token, space string
		status       int
	}{{outsider.AccessToken, space, 404}, {owner, newUUID(), 404}, {member, space, 403}} {
		base := "/v1/spaces/" + c.space + "/invitations"
		f.call("POST", base, nil, c.token, c.status)
		f.call("GET", base, nil, c.token, c.status)
		f.call("DELETE", base+"/"+pending.ID, nil, c.token, c.status)
	}
	for _, path := range []string{"/v1/invitations/preview", "/v1/invitations/accept"} {
		f.call("POST", path, map[string]string{"token": f.invite(owner, space)}, "", 401)
		for _, bad := range []string{"short", strings.Repeat("a", 44), strings.Repeat("a", 42) + "+", ""} {
			f.call("POST", path, map[string]string{"token": bad}, outsider.AccessToken, 400)
		}
		nobody, _ := auth.NewToken()
		f.call("POST", path, map[string]string{"token": nobody}, outsider.AccessToken, 404)
	}
	status := func(id string) string {
		for _, i := range parse[[]invitationJSON](t, f.call("GET", invitations, nil, owner, 200)) {
			if i.ID == id {
				return i.Status
			}
		}
		t.Fatalf("invitation %s not listed", id)
		return ""
	}
	// Expired.
	expired := parse[invitationCreatedJSON](t, f.call("POST", invitations, nil, owner, 201))
	if _, err := f.store.DB.Exec(`UPDATE space_invitations SET expires_at=now()-interval '1 minute' WHERE id=$1`, expired.ID); err != nil {
		t.Fatal(err)
	}
	for _, path := range []string{"/v1/invitations/preview", "/v1/invitations/accept"} {
		f.call("POST", path, map[string]string{"token": strings.TrimPrefix(expired.Link, publicURL+"/invite#")}, outsider.AccessToken, 410)
	}
	if got := status(expired.ID); got != "expired" {
		t.Fatalf("an expired invitation reads %q", got)
	}
	// Revoked.
	revoked := parse[invitationCreatedJSON](t, f.call("POST", invitations, nil, owner, 201))
	f.call("DELETE", invitations+"/"+revoked.ID, nil, owner, 204)
	for _, path := range []string{"/v1/invitations/preview", "/v1/invitations/accept"} {
		f.call("POST", path, map[string]string{"token": strings.TrimPrefix(revoked.Link, publicURL+"/invite#")}, outsider.AccessToken, 410)
	}
	if got := status(revoked.ID); got != "revoked" {
		t.Fatalf("a revoked invitation reads %q", got)
	}
	f.call("DELETE", invitations+"/"+revoked.ID, nil, owner, 404)
	_, joiner := f.account("joiner")
	used := parse[invitationCreatedJSON](t, f.call("POST", invitations, nil, owner, 201))
	f.join(joiner.AccessToken, strings.TrimPrefix(used.Link, publicURL+"/invite#"), "")
	f.call("DELETE", invitations+"/"+used.ID, nil, owner, 404)
	f.call("DELETE", invitations+"/"+newUUID(), nil, owner, 404)
	// Already in the space.
	again := parse[invitationCreatedJSON](t, f.call("POST", invitations, nil, owner, 201))
	for _, token := range []string{member, owner} {
		if code := f.refused("POST", "/v1/invitations/accept", map[string]string{"token": strings.TrimPrefix(again.Link, publicURL+"/invite#")}, token, 409); code != "already_member" {
			t.Fatalf("accepting a space one is in: %s", code)
		}
	}
	if got := status(again.ID); got != "pending" {
		t.Fatalf("a refused acceptance used the invitation up: %q", got)
	}
	// Names.
	secret := strings.TrimPrefix(again.Link, publicURL+"/invite#")
	for _, name := range []string{strings.Repeat("n", 101), "two\nlines", "   "} {
		f.call("POST", "/v1/invitations/accept", map[string]string{"token": secret, "name": name}, outsider.AccessToken, 400)
	}
	_, quiet := f.account("quiet")
	f.join(outsider.AccessToken, secret, "")
	f.call("POST", "/v1/invitations/accept", map[string]string{"token": f.invite(owner, space)}, quiet.AccessToken, 200)
	names := map[string]string{}
	for _, m := range parse[[]memberJSON](t, f.call("GET", "/v1/spaces/"+space+"/members", nil, owner, 200)) {
		names[m.Username] = m.Name
	}
	if names["outsider"] != "outsider" || names["quiet"] != "quiet" {
		t.Fatalf("a member with no name is not called by its username: %v", names)
	}
}

// The limits of sharing.
//
//   - With Limits.SpaceInvitations = 2: the third pending invitation is 409 space_full. Revoking one, or one being
//     accepted or expiring, makes room.
//   - With Limits.SpaceMembers = 2 (the owner and one member): a second account accepting is 409 space_full and
//     its invitation stays "pending"; after the member leaves, it can accept.
func TestSharingLimits(t *testing.T) {
	t.Run("invitations", func(t *testing.T) {
		f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.SpaceInvitations = 2 })
		_, owner := f.account("owner")
		space := f.space(owner.AccessToken, "Casa")
		path := "/v1/spaces/" + space.ID + "/invitations"
		first := parse[invitationCreatedJSON](t, f.call("POST", path, nil, owner.AccessToken, 201))
		second := parse[invitationCreatedJSON](t, f.call("POST", path, nil, owner.AccessToken, 201))
		full := func() {
			t.Helper()
			if code := f.refused("POST", path, nil, owner.AccessToken, 409); code != "space_full" {
				t.Fatalf("a third pending invitation: %s", code)
			}
		}
		full()
		f.call("DELETE", path+"/"+first.ID, nil, owner.AccessToken, 204)
		third := parse[invitationCreatedJSON](t, f.call("POST", path, nil, owner.AccessToken, 201))
		full()
		_, guest := f.account("guest")
		f.join(guest.AccessToken, strings.TrimPrefix(second.Link, publicURL+"/invite#"), "")
		parse[invitationCreatedJSON](t, f.call("POST", path, nil, owner.AccessToken, 201))
		full()
		if _, err := f.store.DB.Exec(`UPDATE space_invitations SET expires_at=now()-interval '1 minute' WHERE id=$1`, third.ID); err != nil {
			t.Fatal(err)
		}
		f.call("POST", path, nil, owner.AccessToken, 201)
		full()
	})
	t.Run("members", func(t *testing.T) {
		f := newFixtureWith(t, func(o *httpapi.Options) { o.Limits.SpaceMembers = 2 })
		space, tokens := f.shared("owner", "member")
		_, second := f.account("second")
		secret := f.invite(tokens[0], space)
		if code := f.refused("POST", "/v1/invitations/accept", map[string]string{"token": secret}, second.AccessToken, 409); code != "space_full" {
			t.Fatalf("a third member: %s", code)
		}
		if list := parse[[]invitationJSON](t, f.call("GET", "/v1/spaces/"+space+"/invitations", nil, tokens[0], 200)); list[0].Status != "pending" {
			t.Fatalf("a refused acceptance used the invitation: %+v", list[0])
		}
		f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(tokens[1], space), nil, tokens[1], 204)
		f.join(second.AccessToken, secret, "")
	})
}

// ---- members

// The members of a space, for who is in it.
//
// A space with the owner and two members who joined one after the other.
//   - GET members by any of the three: the owner first, then the members by joining time; each with id (its
//     membership), user_id, username, name, role, joined_at.
//   - By an outsider, and for a space that does not exist: 404.
func TestMembersAreListedForMembers(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "first", "second")
	_, outsider := f.account("outsider")
	for _, token := range tokens {
		list := parse[[]memberJSON](t, f.call("GET", "/v1/spaces/"+space+"/members", nil, token, 200))
		if len(list) != 3 {
			t.Fatalf("%d members, want 3: %+v", len(list), list)
		}
		for i, want := range []struct{ username, role, token string }{{"owner", "owner", tokens[0]}, {"first", "member", tokens[1]}, {"second", "member", tokens[2]}} {
			m := list[i]
			if m.Username != want.username || m.Role != want.role || m.Name != want.username || m.ID != f.membershipOf(want.token, space) || !isUUID(m.UserID) || m.JoinedAt.IsZero() {
				t.Fatalf("member %d: %+v, want %+v", i, m, want)
			}
			if i > 0 && m.JoinedAt.Before(list[i-1].JoinedAt) {
				t.Fatalf("members not by joining time: %+v", list)
			}
		}
	}
	f.call("GET", "/v1/spaces/"+space+"/members", nil, outsider.AccessToken, 404)
	f.call("GET", "/v1/spaces/"+newUUID()+"/members", nil, tokens[0], 404)
}

// A member's name in the space.
//
//   - A member renames itself: 204, and every member's snapshot shows the new name; every member's head moved.
//   - The owner renames a member: 204.
//   - A member renames another member, or the owner: 403.
//   - An empty name, 101 characters, a line break: 400. A membership of another space, or an unknown one: 404.
//   - The same name again: 204 and nobody's head moves.
func TestMemberName(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member", "other")
	owner, member, other := tokens[0], tokens[1], tokens[2]
	path := func(token string) string { return "/v1/spaces/" + space + "/members/" + f.membershipOf(token, space) }
	heads := func() []int64 {
		var h []int64
		for _, token := range tokens {
			h = append(h, f.round(token, roundWire{}).Revision)
		}
		return h
	}
	before := heads()
	f.call("PATCH", path(member), map[string]string{"name": " Anna "}, member, 204)
	after := heads()
	for i, token := range tokens {
		if after[i] <= before[i] {
			t.Fatalf("head %d did not move: %d then %d", i, before[i], after[i])
		}
		snapshot := f.round(token, roundWire{}).Spaces.Spaces
		if len(snapshot) != 1 || len(snapshot[0].Members) != 3 || snapshot[0].Members[1].Name != "Anna" {
			t.Fatalf("snapshot of %d does not show the new name: %+v", i, snapshot)
		}
	}
	f.call("PATCH", path(member), map[string]string{"name": "Anna B."}, owner, 204)
	f.call("PATCH", path(other), map[string]string{"name": "Not mine"}, member, 403)
	f.call("PATCH", path(owner), map[string]string{"name": "Not mine"}, member, 403)
	for _, bad := range []string{"", "   ", strings.Repeat("n", 101), "two\nlines"} {
		f.call("PATCH", path(member), map[string]string{"name": bad}, member, 400)
	}
	elsewhere := f.space(owner, "Elsewhere")
	f.call("PATCH", "/v1/spaces/"+space+"/members/"+elsewhere.MembershipID, map[string]string{"name": "X"}, owner, 404)
	f.call("PATCH", "/v1/spaces/"+space+"/members/"+newUUID(), map[string]string{"name": "X"}, owner, 404)
	before = heads()
	f.call("PATCH", path(member), map[string]string{"name": "Anna B."}, member, 204)
	if after = heads(); after[0] != before[0] || after[1] != before[1] || after[2] != before[2] {
		t.Fatalf("the same name again moved heads: %v then %v", before, after)
	}
}

// A member leaves: the space is gone for it, and only for it.
//
// A shared space with a project the member created. The member deletes its own membership: 204.
//   - The member's next round: the space is not in spaces.spaces and is in spaces.deleted with reason "left".
//     GET of the space is 404 for it. A project it sends into the space gets "invalid_space".
//   - The owner's next round: the space is there, its members are the owner alone, the project the member created
//     is still there, and the owner's head moved.
//   - The member's stream of events (GET /v1/events) gets a `changed` for it, though it is no longer in the space.
func TestMemberLeaves(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	theirs := projectWire{ID: newUUID(), Space: space, Name: "Written by the member", At: past(time.Minute)}
	f.round(member, roundWire{Projects: []projectWire{theirs}})
	ownerHead := f.round(owner, roundWire{}).Revision
	events := f.listen(f.server, member)
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(member, space), nil, member, 204)
	events.next(t)
	f.goneFor(member, space, "left")
	mine := f.round(owner, roundWire{})
	if mine.Revision <= ownerHead || len(mine.Spaces.Spaces) != 1 || len(mine.Spaces.Spaces[0].Members) != 1 || mine.Spaces.Spaces[0].Members[0].Role != "owner" {
		t.Fatalf("the owner's snapshot after the member left: head %d (was %d), %+v", mine.Revision, ownerHead, mine.Spaces)
	}
	if got := f.pull(owner, 0).Projects; len(got) != 1 || got[0].ID != theirs.ID {
		t.Fatalf("what the member wrote did not stay: %+v", got)
	}
}

// The owner removes a member: the same, with another reason.
//
// The owner deletes the member's membership: 204. The member's snapshot has the space in `deleted` with reason
// "removed"; everything else is as when a member leaves.
func TestOwnerRemovesAMember(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	events := f.listen(f.server, member)
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(member, space), nil, owner, 204)
	events.next(t)
	f.goneFor(member, space, "removed")
	if mine := f.round(owner, roundWire{}).Spaces.Spaces; len(mine) != 1 || len(mine[0].Members) != 1 {
		t.Fatalf("the owner's snapshot after removing the member: %+v", mine)
	}
}

// The owner stays, and members don't remove one another.
//
//   - The owner deleting its own membership: 403 forbidden. The space and its members are as before.
//   - A member deleting the owner's membership, or another member's: 403.
//   - A membership of another space, an unknown one, an outsider asking: 404.
func TestOwnerStaysAndMembersDontRemoveOthers(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "first", "second")
	owner, first, second := tokens[0], tokens[1], tokens[2]
	_, outsider := f.account("outsider")
	path := func(token string) string { return "/v1/spaces/" + space + "/members/" + f.membershipOf(token, space) }
	ownerPath := path(owner)
	f.call("DELETE", ownerPath, nil, owner, 403)
	f.call("DELETE", ownerPath, nil, first, 403)
	f.call("DELETE", path(second), nil, first, 403)
	elsewhere := f.space(owner, "Elsewhere")
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+elsewhere.MembershipID, nil, owner, 404)
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+newUUID(), nil, owner, 404)
	f.call("DELETE", path(second), nil, outsider.AccessToken, 404)
	if list := parse[[]memberJSON](t, f.call("GET", "/v1/spaces/"+space+"/members", nil, owner, 200)); len(list) != 3 {
		t.Fatalf("a refused removal changed the members: %+v", list)
	}
	f.call("GET", "/v1/spaces/"+space, nil, owner, 200)
}

// Who comes back receives the space again, whole.
//
// A member pulls the shared space (3 projects), leaves, and its cursor is at its head. It accepts a new
// invitation.
//   - Its snapshot has the space again, with a NEW membership_id, and no longer has it in `deleted`.
//   - Its round from its cursor delivers the 3 projects again, though none of them changed.
func TestRejoiningBringsTheSpaceBack(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	var three []projectWire
	for _, name := range []string{"One", "Two", "Three"} {
		three = append(three, projectWire{ID: newUUID(), Space: space, Name: name, At: past(time.Minute)})
	}
	f.round(owner, roundWire{Projects: three})
	before := f.membershipOf(member, space)
	if got := f.pull(member, 0).Projects; len(got) != 3 {
		t.Fatalf("the member pulled %d projects", len(got))
	}
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+before, nil, member, 204)
	cursor := f.pull(member, 0).Next
	back := f.join(member, f.invite(owner, space), "")
	if back.MembershipID == "" || back.MembershipID == before {
		t.Fatalf("who comes back has the membership of before: %s", back.MembershipID)
	}
	round := f.pull(member, cursor)
	if len(round.Spaces.Spaces) != 1 || round.Spaces.Spaces[0].ID != space || round.Spaces.Spaces[0].MembershipID != back.MembershipID || len(round.Spaces.Deleted) != 0 {
		t.Fatalf("the snapshot after coming back: %+v", round.Spaces)
	}
	if len(round.Projects) != 3 {
		t.Fatalf("the round from the cursor of before brought %d projects, want 3", len(round.Projects))
	}
}

// ---- roles

// A member changes the content of a space, not the space.
//
//   - PATCH and DELETE of the space by a member: 403. Name, palette, prompt and version are unchanged.
//   - The member sends the space in `spaces` of POST /v1/sync with another name and a later time: 200, the answer's
//     snapshot has the server's name, the ID is NOT in `rejected` (that would tell the device to give its copy a
//     new ID), and the owner's head does not move.
//   - The member sends it in `deleted_spaces`: the space is still in the snapshot and not in `rejected`.
//   - The same two through POST /v1/spaces/sync behave the same.
//   - The owner doing each of these changes the space, for the member too.
func TestMemberCannotChangeOrDeleteTheSpace(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	current := func() spaceJSON { return parse[spaceJSON](t, f.call("GET", "/v1/spaces/"+space, nil, owner, 200)) }
	was := current()
	f.call("PATCH", "/v1/spaces/"+space, map[string]any{"name": "Mine", "palette": 3, "prompt": "", "version": was.Version}, member, 403)
	f.call("DELETE", "/v1/spaces/"+space, nil, member, 403)
	if now := current(); now.Name != was.Name || now.Palette != was.Palette || now.Prompt != was.Prompt || now.Version != was.Version {
		t.Fatalf("a member changed the space: %+v", now)
	}
	ownerHead := f.round(owner, roundWire{}).Revision
	copyOf := func(name string) syncSpaceJSON {
		return syncSpaceJSON{ID: space, Name: name, Palette: 3, Prompt: "", UpdatedAt: time.Now().UTC()}
	}
	check := func(spaces []spaceJSON, rejected []string, how string) {
		t.Helper()
		if len(rejected) != 0 {
			t.Fatalf("%s: the space is rejected: %v", how, rejected)
		}
		if len(spaces) != 1 || spaces[0].Name != was.Name {
			t.Fatalf("%s: the snapshot is not the server's: %+v", how, spaces)
		}
	}
	plain := func(list []sharedSpaceJSON) []spaceJSON {
		var out []spaceJSON
		for _, s := range list {
			out = append(out, s.spaceJSON)
		}
		return out
	}
	r := f.round(member, roundWire{Spaces: []syncSpaceJSON{copyOf("Mine")}})
	check(plain(r.Spaces.Spaces), r.Spaces.Rejected, "sync of a change")
	r = f.round(member, roundWire{DeletedSpaces: []tombstoneJSON{{ID: space, DeletedAt: time.Now().UTC()}}})
	check(plain(r.Spaces.Spaces), r.Spaces.Rejected, "sync of a deletion")
	s := f.sync(member, syncBody{Spaces: []syncSpaceJSON{copyOf("Mine")}})
	check(s.Spaces, s.Rejected, "spaces.sync of a change")
	s = f.sync(member, syncBody{Deleted: []tombstoneJSON{{ID: space, DeletedAt: time.Now().UTC()}}})
	check(s.Spaces, s.Rejected, "spaces.sync of a deletion")
	if head := f.round(owner, roundWire{}).Revision; head != ownerHead {
		t.Fatalf("what a member sent about the space moved the owner's head: %d then %d", ownerHead, head)
	}
	seen := func(name string) {
		t.Helper()
		if got := parse[spaceJSON](t, f.call("GET", "/v1/spaces/"+space, nil, member, 200)); got.Name != name {
			t.Fatalf("the member sees %q, want %q", got.Name, name)
		}
	}
	f.call("PATCH", "/v1/spaces/"+space, map[string]any{"name": "By PATCH", "palette": 3, "prompt": "", "version": was.Version}, owner, 200)
	seen("By PATCH")
	f.round(owner, roundWire{Spaces: []syncSpaceJSON{copyOf("By sync")}})
	seen("By sync")
	f.sync(owner, syncBody{Spaces: []syncSpaceJSON{copyOf("By spaces.sync")}})
	seen("By spaces.sync")
	f.sync(owner, syncBody{Deleted: []tombstoneJSON{{ID: space, DeletedAt: time.Now().UTC()}}})
	f.call("GET", "/v1/spaces/"+space, nil, member, 404)
}

// The owner deletes a shared space: it is gone for everyone, with what was in it.
//
// A shared space with two projects. The owner deletes it (DELETE, and in another run through deleted_spaces).
//   - Every member's snapshot has it in `deleted` with reason "deleted" and the same deleted_at; none has it in
//     `spaces`.
//   - A member's round from its cursor has the two projects in `deleted`, kind "project", space_id the space.
//   - A project a member then sends into the space gets "invalid_space".
//   - Its pending invitations are gone: previewing one is 404.
func TestOwnerDeletesASharedSpace(t *testing.T) {
	for _, how := range []string{"DELETE", "deleted_spaces"} {
		t.Run(how, func(t *testing.T) {
			f := newFixture(t)
			space, tokens := f.shared("owner", "first", "second")
			owner := tokens[0]
			created := f.round(owner, roundWire{Projects: []projectWire{
				{ID: newUUID(), Space: space, Name: "One", At: past(time.Minute)}, {ID: newUUID(), Space: space, Name: "Two", At: past(time.Minute)},
			}})
			cursors := map[string]int64{}
			for _, token := range tokens {
				cursors[token] = f.pull(token, 0).Next
			}
			_ = created
			pending := f.invite(owner, space)
			if how == "DELETE" {
				f.call("DELETE", "/v1/spaces/"+space, nil, owner, 204)
			} else {
				f.round(owner, roundWire{Since: cursors[owner], DeletedSpaces: []tombstoneJSON{{ID: space, DeletedAt: time.Now().UTC()}}})
			}
			var at time.Time
			for i, token := range tokens {
				r := f.pull(token, cursors[token])
				if len(r.Spaces.Spaces) != 0 || len(r.Spaces.Deleted) != 1 || r.Spaces.Deleted[0].ID != space || r.Spaces.Deleted[0].Reason != "deleted" {
					t.Fatalf("snapshot of account %d: %+v", i, r.Spaces)
				}
				if i > 0 && !r.Spaces.Deleted[0].DeletedAt.Equal(at) {
					t.Fatalf("deleted_at %v for account %d, %v for the owner", r.Spaces.Deleted[0].DeletedAt, i, at)
				}
				at = r.Spaces.Deleted[0].DeletedAt
				if len(r.Deleted) != 2 {
					t.Fatalf("account %d received %d deletions of the content, want 2: %+v", i, len(r.Deleted), r.Deleted)
				}
				for _, d := range r.Deleted {
					if d.Kind != "project" || d.Space != space {
						t.Fatalf("a deletion of the content: %+v", d)
					}
				}
			}
			late := f.round(tokens[1], roundWire{Projects: []projectWire{{ID: newUUID(), Space: space, Name: "Late", At: past(time.Minute)}}})
			if late.Outcomes[0].Code != "invalid_space" || late.Outcomes[0].Project != nil {
				t.Fatalf("a project into the deleted space: %+v", late.Outcomes[0])
			}
			_, outsider := f.account("outsider")
			f.call("POST", "/v1/invitations/preview", map[string]string{"token": pending}, outsider.AccessToken, 404)
		})
	}
}

// Deleting an account ends the spaces it owns and takes it out of the others, and tells who remains.
//
//   - The owner of a shared space deletes its account: for every member it is as if the owner had deleted the
//     space (reason "deleted", the content's deletions, a `changed` event).
//   - A member deletes its account: the owner's snapshot no longer lists it, the owner's head moved, and the
//     projects that member created are still in the space.
//   - TestDeleteAccount still holds: no table keeps a row of the deleted account. Its list of tables gains
//     space_invitations (and, with their phases, notes, note_versions, tasks, blobs).
func TestDeletingAnAccountTellsTheOthers(t *testing.T) {
	t.Run("owner", func(t *testing.T) {
		f := newFixture(t)
		space, tokens := f.shared("owner", "member")
		f.round(tokens[0], roundWire{Projects: []projectWire{{ID: newUUID(), Space: space, Name: "Plan", At: past(time.Minute)}}})
		cursor := f.pull(tokens[1], 0).Next
		events := f.listen(f.server, tokens[1])
		f.call("POST", "/v1/users/me/delete", map[string]string{"password": testPassword}, tokens[0], 204)
		events.next(t)
		r := f.pull(tokens[1], cursor)
		if len(r.Spaces.Spaces) != 0 || len(r.Spaces.Deleted) != 1 || r.Spaces.Deleted[0].Reason != "deleted" || len(r.Deleted) != 1 || r.Deleted[0].Space != space {
			t.Fatalf("the member after the owner's account went: %+v %+v", r.Spaces, r.Deleted)
		}
	})
	t.Run("member", func(t *testing.T) {
		f := newFixture(t)
		space, tokens := f.shared("owner", "member")
		theirs := projectWire{ID: newUUID(), Space: space, Name: "By the member", At: past(time.Minute)}
		f.round(tokens[1], roundWire{Projects: []projectWire{theirs}})
		head := f.round(tokens[0], roundWire{}).Revision
		f.call("POST", "/v1/users/me/delete", map[string]string{"password": testPassword}, tokens[1], 204)
		r := f.pull(tokens[0], 0)
		if r.Revision <= head || len(r.Spaces.Spaces) != 1 || len(r.Spaces.Spaces[0].Members) != 1 {
			t.Fatalf("the owner after the member's account went: head %d (was %d), %+v", r.Revision, head, r.Spaces)
		}
		if len(r.Projects) != 1 || r.Projects[0].ID != theirs.ID {
			t.Fatalf("what the member wrote did not stay: %+v", r.Projects)
		}
	})
}

// ---- content seen by everyone in the space

// Whoever enters a space receives all of it, and nobody else receives it again.
//
// The owner has a space with 3 projects, written before the member's account made any change. The member has a
// space of its own with projects, and its cursor at its head, which is HIGHER than the revisions of the owner's
// 3 projects. The member joins.
//   - The member's round from its cursor delivers the 3 projects, with their revisions unchanged.
//   - The owner's round from its cursor delivers none of them.
//   - The member's round from its new cursor delivers nothing.
func TestJoiningBringsTheWholeSpace(t *testing.T) {
	f := newFixture(t)
	_, owner := f.account("owner")
	_, member := f.account("member")
	space := f.space(owner.AccessToken, "Shared")
	var three []projectWire
	for _, name := range []string{"One", "Two", "Three"} {
		three = append(three, projectWire{ID: newUUID(), Space: space.ID, Name: name, At: past(time.Minute)})
	}
	written := f.round(owner.AccessToken, roundWire{Projects: three})
	revisions := map[string]int64{}
	for _, o := range written.Outcomes {
		revisions[o.Project.ID] = o.Project.Revision
	}
	ownerCursor := written.Next
	mine := f.space(member.AccessToken, "Mine")
	f.round(member.AccessToken, roundWire{Projects: []projectWire{{ID: newUUID(), Space: mine.ID, Name: "Own", At: past(time.Minute)}}})
	cursor := f.pull(member.AccessToken, 0).Next
	for _, rev := range revisions {
		if cursor <= rev {
			t.Fatalf("the member's cursor %d is not past the owner's projects %v", cursor, revisions)
		}
	}
	f.join(member.AccessToken, f.invite(owner.AccessToken, space.ID), "")
	got := f.pull(member.AccessToken, cursor)
	if len(got.Projects) != 3 {
		t.Fatalf("who entered received %d projects, want 3", len(got.Projects))
	}
	for _, p := range got.Projects {
		if revisions[p.ID] != p.Revision {
			t.Fatalf("project %s came with revision %d, it has %d", p.ID, p.Revision, revisions[p.ID])
		}
	}
	if again := f.pull(owner.AccessToken, ownerCursor).Projects; len(again) != 0 {
		t.Fatalf("the owner received its projects again: %+v", again)
	}
	if again := f.pull(member.AccessToken, got.Next).Projects; len(again) != 0 {
		t.Fatalf("the member received them twice: %+v", again)
	}
}

// What one member writes, every member receives; an outsider receives nothing and can do nothing.
//
// A shared space and an outsider.
//   - The member creates a project: "settled". The owner's round delivers it, and the owner's head moved.
//   - The owner renames it from the revision it received: the member's round delivers the new name.
//   - The outsider's round delivers nothing, and its head never moved.
//   - The outsider sends a project into the space: "invalid_space", with no record.
//   - The outsider sends a project with the ID of the members' project into a space of its own: "foreign_id", with
//     no record, and the members' project is untouched.
func TestMembersSeeEachOthersProjects(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	_, outsider := f.account("outsider")
	theirs := f.space(outsider.AccessToken, "Theirs")
	ownerCursor, memberCursor := f.pull(owner, 0).Next, f.pull(member, 0).Next
	outsiderHead := f.round(outsider.AccessToken, roundWire{}).Revision
	p := projectWire{ID: newUUID(), Space: space, Name: "Together", At: past(time.Hour)}
	created := f.round(member, roundWire{Since: memberCursor, Projects: []projectWire{p}})
	if created.Outcomes[0].Code != "settled" || created.Outcomes[0].Project == nil {
		t.Fatalf("the member's project: %+v", created.Outcomes[0])
	}
	seen := f.pull(owner, ownerCursor)
	if len(seen.Projects) != 1 || seen.Projects[0].ID != p.ID || seen.Revision <= ownerCursor {
		t.Fatalf("the owner's round after the member wrote: %+v", seen)
	}
	renamed := seen.Projects[0]
	renamed.Name, renamed.Base, renamed.At, renamed.Revision = "Renamed", seen.Projects[0].Revision, past(time.Minute), 0
	f.round(owner, roundWire{Since: seen.Next, Projects: []projectWire{renamed}})
	if got := f.pull(member, created.Next).Projects; len(got) != 1 || got[0].Name != "Renamed" {
		t.Fatalf("the member's round after the owner renamed: %+v", got)
	}
	if r := f.pull(outsider.AccessToken, 0); len(r.Projects) != 0 || r.Revision != outsiderHead {
		t.Fatalf("the outsider received something: %+v", r)
	}
	into := f.round(outsider.AccessToken, roundWire{Projects: []projectWire{{ID: newUUID(), Space: space, Name: "Intruder", At: past(time.Minute)}}})
	if o := into.Outcomes[0]; o.Code != "invalid_space" || o.Project != nil || o.Deleted != nil {
		t.Fatalf("the outsider wrote into the space: %+v", o)
	}
	steal := f.round(outsider.AccessToken, roundWire{Projects: []projectWire{{ID: p.ID, Space: theirs.ID, Name: "Stolen", At: time.Now().UTC()}}})
	if o := steal.Outcomes[0]; o.Code != "foreign_id" || o.Project != nil || o.Deleted != nil {
		t.Fatalf("the outsider took the members' project ID: %+v", o)
	}
	if got := f.pull(owner, 0).Projects; len(got) != 1 || got[0].Name != "Renamed" || got[0].Space != space {
		t.Fatalf("the members' project changed: %+v", got)
	}
}

// Two members creating a project by the same name end with one.
//
// The owner creates "Trip"; the member, who has not pulled it, creates "trip" with another ID.
//   - The member's outcome is "joined" and carries the owner's project. Sending it again gives the same.
//   - Both rounds show one project.
func TestSameNameProjectsOfTwoMembersJoin(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	trip := projectWire{ID: newUUID(), Space: space, Name: "Trip", At: past(time.Minute)}
	f.round(tokens[0], roundWire{Projects: []projectWire{trip}})
	twin := projectWire{ID: newUUID(), Space: space, Name: "trip", At: past(time.Minute)}
	for range 2 {
		r := f.round(tokens[1], roundWire{Projects: []projectWire{twin}})
		if o := r.Outcomes[0]; o.Code != "joined" || o.Project == nil || o.Project.ID != trip.ID {
			t.Fatalf("the member's twin: %+v", o)
		}
	}
	for _, token := range tokens {
		if got := f.pull(token, 0).Projects; len(got) != 1 || got[0].ID != trip.ID {
			t.Fatalf("one project expected: %+v", got)
		}
	}
}

// The snapshot says who owns each space and who is in it.
//
// A shared space where the member renamed itself "Anna".
//   - In both accounts' snapshot (POST /v1/sync, and GET /v1/spaces) the space has owner = the owner's username
//     and members = [{owner's membership, its name, "owner"}, {member's membership, "Anna", "member"}].
//   - role and membership_id are the caller's own: they differ between the two accounts.
//   - A space nobody else is in has one member: its owner.
func TestSnapshotNamesOwnerAndMembers(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	ownerM, memberM := f.membershipOf(tokens[0], space), f.membershipOf(tokens[1], space)
	f.call("PATCH", "/v1/spaces/"+space+"/members/"+memberM, map[string]string{"name": "Anna"}, tokens[1], 204)
	private := f.space(tokens[0], "Private")
	check := func(s sharedSpaceJSON, token string) {
		t.Helper()
		if s.Owner != "owner" || len(s.Members) != 2 ||
			s.Members[0].ID != ownerM || s.Members[0].Name != "owner" || s.Members[0].Role != "owner" ||
			s.Members[1].ID != memberM || s.Members[1].Name != "Anna" || s.Members[1].Role != "member" {
			t.Fatalf("bad owner and members: %+v", s)
		}
		if s.MembershipID != f.membershipOf(token, space) {
			t.Fatalf("membership_id %s is not the caller's", s.MembershipID)
		}
	}
	roles := map[string]bool{}
	for _, token := range tokens {
		var found int
		for _, s := range f.round(token, roundWire{}).Spaces.Spaces {
			if s.ID == space {
				check(s, token)
				roles[s.Role] = true
				found++
			}
			if s.ID == private.ID && (len(s.Members) != 1 || s.Members[0].Role != "owner" || s.Owner != "owner") {
				t.Fatalf("a space of one: %+v", s)
			}
		}
		for _, s := range parse[[]sharedSpaceJSON](t, f.call("GET", "/v1/spaces", nil, token, 200)) {
			if s.ID == space {
				check(s, token)
				found++
			}
		}
		if found != 2 {
			t.Fatalf("the shared space is not in both lists")
		}
	}
	if !roles["owner"] || !roles["member"] {
		t.Fatalf("the two accounts read the same role: %v", roles)
	}
}

// The stream of events reaches every member, and nobody else.
//
// The owner, a member and an outsider each hold GET /v1/events open, and each has read its first event.
//   - The owner creates a project in the shared space: the owner and the member each receive `changed` with their
//     own new head; the outsider receives nothing but heartbeats.
//   - The member accepting the invitation, renaming itself, leaving: each reaches the owner.
//   - With two instances of the server on one database, a write on one reaches the member's stream on the other.
func TestEventsReachEveryMember(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member")
	owner, member := tokens[0], tokens[1]
	_, outsider := f.account("outsider")
	toOwner, toMember, toOutsider := f.listen(f.server, owner), f.listen(f.server, member), f.listen(f.server, outsider.AccessToken)
	f.round(owner, roundWire{Projects: []projectWire{{ID: newUUID(), Space: space, Name: "Plan", At: past(time.Minute)}}})
	if got, head := toOwner.next(t), f.round(owner, roundWire{}).Revision; got != head {
		t.Fatalf("the owner was told %d, its head is %d", got, head)
	}
	if got, head := toMember.next(t), f.round(member, roundWire{}).Revision; got != head {
		t.Fatalf("the member was told %d, its head is %d", got, head)
	}
	toOutsider.quiet(t, 2*time.Second)
	_, late := f.account("late")
	joined := f.join(late.AccessToken, f.invite(owner, space), "")
	toOwner.next(t)
	f.call("PATCH", "/v1/spaces/"+space+"/members/"+joined.MembershipID, map[string]string{"name": "Late"}, late.AccessToken, 204)
	toOwner.next(t)
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+joined.MembershipID, nil, late.AccessToken, 204)
	toOwner.next(t)
	toOutsider.quiet(t, time.Second)
	// A second instance of the server, on the same database, hears of a write made on the first.
	other, err := postgres.Open(context.Background(), testDSN(t, f.store))
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { other.DB.Close() })
	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan struct{})
	ready := other.Changes()
	go func() {
		defer close(done)
		other.Listen(ctx, testDSN(t, f.store), slog.New(slog.NewTextHandler(io.Discard, nil)))
	}()
	t.Cleanup(func() { cancel(); <-done })
	select {
	case <-ready:
	case <-time.After(10 * time.Second):
		t.Fatal("listener not ready")
	}
	second := httptest.NewServer(httpapi.New(other, slog.New(slog.NewTextHandler(io.Discard, nil))))
	t.Cleanup(second.Close)
	remote := f.listen(second, member)
	f.round(owner, roundWire{Projects: []projectWire{{ID: newUUID(), Space: space, Name: "Remote", At: past(time.Minute)}}})
	if got, head := remote.next(t), f.round(member, roundWire{}).Revision; got != head {
		t.Fatalf("the member on the other instance was told %d, its head is %d", got, head)
	}
}

// The same space through the routes that predate sharing.
//
//   - GET /v1/spaces and POST /v1/spaces/sync list, for a member, the shared space with role "member".
//   - A space ID of a space the caller is not in is still `rejected` in both syncs: nothing about it is revealed.
//   - A space tombstone with reason "left" or "removed" is not sent back by a device as a deletion; if it is, it
//     is ignored like any deletion by a non-owner.
func TestSpaceRoutesKnowSharedSpaces(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "member", "removed")
	owner, member, removed := tokens[0], tokens[1], tokens[2]
	_, outsider := f.account("outsider")
	listed := func(list []spaceJSON) bool {
		for _, s := range list {
			if s.ID == space && s.Role == "member" {
				return true
			}
		}
		return false
	}
	if !listed(parse[[]spaceJSON](t, f.call("GET", "/v1/spaces", nil, member, 200))) || !listed(f.sync(member, syncBody{}).Spaces) {
		t.Fatal("the shared space is not listed for the member")
	}
	theirCopy := []syncSpaceJSON{{ID: space, Name: "Mine", Palette: 1, UpdatedAt: time.Now().UTC()}}
	if r := f.sync(outsider.AccessToken, syncBody{Spaces: theirCopy}); len(r.Rejected) != 1 || r.Rejected[0] != space {
		t.Fatalf("spaces.sync of a space the caller is not in: %+v", r)
	}
	if r := f.round(outsider.AccessToken, roundWire{Spaces: theirCopy}); len(r.Spaces.Rejected) != 1 || r.Spaces.Rejected[0] != space {
		t.Fatalf("sync of a space the caller is not in: %+v", r.Spaces)
	}
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(member, space), nil, member, 204)
	f.call("DELETE", "/v1/spaces/"+space+"/members/"+f.membershipOf(removed, space), nil, owner, 204)
	for _, token := range []string{member, removed} {
		gone := []tombstoneJSON{{ID: space, DeletedAt: time.Now().UTC()}}
		if r := f.sync(token, syncBody{Deleted: gone}); len(r.Rejected) != 0 {
			t.Fatalf("a deletion of a space one is out of is rejected: %+v", r)
		}
		if r := f.round(token, roundWire{DeletedSpaces: gone}); len(r.Spaces.Rejected) != 0 {
			t.Fatalf("a deletion of a space one is out of is rejected: %+v", r.Spaces)
		}
	}
	if got := parse[[]memberJSON](t, f.call("GET", "/v1/spaces/"+space+"/members", nil, owner, 200)); len(got) != 1 {
		t.Fatalf("the space changed: %+v", got)
	}
}

// refused makes a request that has to answer status and returns the error's code.
func (f *fixture) refused(method, path string, body any, token string, status int) string {
	f.t.Helper()
	return parse[map[string]map[string]string](f.t, f.call(method, path, body, token, status))["error"]["code"]
}

// goneFor checks what an account that left a space, or was removed from it, sees of it.
func (f *fixture) goneFor(token, space, reason string) {
	f.t.Helper()
	r := f.round(token, roundWire{})
	if len(r.Spaces.Spaces) != 0 || len(r.Spaces.Deleted) != 1 || r.Spaces.Deleted[0].ID != space || r.Spaces.Deleted[0].Reason != reason {
		f.t.Fatalf("the snapshot of who is out: %+v, want the space gone with %q", r.Spaces, reason)
	}
	f.call("GET", "/v1/spaces/"+space, nil, token, 404)
	sent := f.round(token, roundWire{Projects: []projectWire{{ID: newUUID(), Space: space, Name: "After", At: past(time.Minute)}}})
	if o := sent.Outcomes[0]; o.Code != "invalid_space" || o.Project != nil {
		f.t.Fatalf("a project into a space one is out of: %+v", o)
	}
}

// eventStream is an open GET /v1/events: the revisions of its `changed` events, heartbeats left out.
type eventStream struct{ events chan int64 }

// listen opens a stream on a server and reads its first event.
func (f *fixture) listen(server *httptest.Server, token string) *eventStream {
	f.t.Helper()
	ctx, cancel := context.WithCancel(context.Background())
	req, _ := http.NewRequestWithContext(ctx, "GET", server.URL+"/v1/events", nil)
	req.Header.Set("Authorization", "Bearer "+token)
	res, err := server.Client().Do(req)
	if err != nil {
		cancel()
		f.t.Fatal(err)
	}
	f.t.Cleanup(cancel)
	if res.StatusCode != 200 {
		f.t.Fatalf("events: %d", res.StatusCode)
	}
	s := &eventStream{make(chan int64, 16)}
	go func() {
		defer res.Body.Close()
		defer close(s.events)
		lines := bufio.NewScanner(res.Body)
		for lines.Scan() {
			if data, ok := strings.CutPrefix(lines.Text(), "data: "); ok {
				var e struct{ Revision int64 }
				if json.Unmarshal([]byte(data), &e) == nil {
					s.events <- e.Revision
				}
			}
		}
	}()
	s.next(f.t)
	return s
}

// next waits for the next event and returns its revision.
func (s *eventStream) next(t *testing.T) int64 {
	t.Helper()
	select {
	case r, ok := <-s.events:
		if !ok {
			t.Fatal("the stream ended")
		}
		return r
	case <-time.After(10 * time.Second):
		t.Fatal("no event")
	}
	return 0
}

// quiet checks that no event comes for a while.
func (s *eventStream) quiet(t *testing.T, d time.Duration) {
	t.Helper()
	select {
	case r := <-s.events:
		t.Fatalf("an event that was not for this account: %d", r)
	case <-time.After(d):
	}
}
