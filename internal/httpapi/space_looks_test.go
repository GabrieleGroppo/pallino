package httpapi_test

import (
	"context"
	"io"
	"io/fs"
	"log/slog"
	"net/http/httptest"
	"testing"
	"time"

	"github.com/GabrieleGroppo/pallino-cloud/internal/httpapi"
	"github.com/GabrieleGroppo/pallino-cloud/internal/postgres"
	"github.com/GabrieleGroppo/pallino-cloud/migrations"
)

// The icon and colour each member gives a space for themselves (migration 017). f.space makes a space with palette 1.

// aLook is a look chosen now.
func aLook(palette int) *lookJSON { return &lookJSON{palette, time.Now().UTC()} }

// choose sends a member's copy of a space with a look, as a client of today does: the rest of the copy is what the
// server last said, with its own time.
func (f *fixture) choose(token string, s spaceJSON, look *lookJSON) spaceJSON {
	f.t.Helper()
	sent := syncSpaceJSON{s.ID, s.Name, s.Palette, s.Prompt, s.UpdatedAt, look}
	return f.only(f.round(token, roundWire{Spaces: []syncSpaceJSON{sent}}))
}

// only is the one space of an answer.
func (f *fixture) only(a answerWire) spaceJSON {
	f.t.Helper()
	if len(a.Spaces.Spaces) != 1 || len(a.Spaces.Rejected) != 0 {
		f.t.Fatalf("want one space and none rejected: %+v", a.Spaces)
	}
	return a.Spaces.Spaces[0].spaceJSON
}

// seen is the one space of an account, as its next round has it.
func (f *fixture) seen(token string) spaceJSON {
	f.t.Helper()
	return f.only(f.round(token, roundWire{}))
}

// head is the last revision that concerns the account.
func (f *fixture) head(token string) int64 {
	f.t.Helper()
	return f.round(token, roundWire{}).Revision
}

// wantLook checks the palette an account sees and the look behind it: chosen is nil for the space's own palette.
func wantLook(t *testing.T, who string, s spaceJSON, palette int, chosen *lookJSON) {
	t.Helper()
	switch {
	case s.Palette != palette, (s.Look == nil) != (chosen == nil):
	case chosen != nil && (s.Look.Palette != palette || !s.Look.UpdatedAt.Equal(chosen.UpdatedAt.Truncate(time.Microsecond))):
	default:
		return
	}
	t.Fatalf("%s sees palette %d and look %+v, want %d and %+v", who, s.Palette, s.Look, palette, chosen)
}

// A member's look is theirs alone.
//
// Anna and Bruno are in a space of the owner's, with palette 1: both see 1 and look null, as the owner does.
//   - Anna chooses 5 in POST /v1/sync: her answer has palette 5 and the look; so do GET /v1/spaces and
//     GET /v1/spaces/{space}, and POST /v1/spaces/sync.
//   - The owner and Bruno still see 1 and look null; the space's version and updated_at did not move.
//   - Bruno chooses 0 in POST /v1/spaces/sync: 0 is a choice like the others, and Anna's stays.
//   - An invitation still shows the space's own palette.
func TestMemberLookIsTheirsAlone(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna", "bruno")
	owner, anna, bruno := tokens[0], tokens[1], tokens[2]
	was := f.seen(owner)
	for who, token := range map[string]string{"owner": owner, "anna": anna, "bruno": bruno} {
		wantLook(t, who, f.seen(token), 1, nil)
	}

	look := aLook(5)
	wantLook(t, "anna, in the answer", f.choose(anna, f.seen(anna), look), 5, look)
	wantLook(t, "anna, in her list", parse[[]spaceJSON](t, f.call("GET", "/v1/spaces", nil, anna, 200))[0], 5, look)
	wantLook(t, "anna, in the space", parse[spaceJSON](t, f.call("GET", "/v1/spaces/"+space, nil, anna, 200)), 5, look)
	wantLook(t, "anna, in spaces/sync", f.sync(anna, syncBody{}).Spaces[0], 5, look)
	wantLook(t, "bruno", f.seen(bruno), 1, nil)
	now := f.seen(owner)
	wantLook(t, "owner", now, 1, nil)
	if now.Version != was.Version || !now.UpdatedAt.Equal(was.UpdatedAt) {
		t.Fatalf("a member's look changed the space: %+v, was %+v", now, was)
	}

	his := aLook(0)
	r := f.sync(bruno, syncBody{Spaces: []syncSpaceJSON{{space, was.Name, 1, was.Prompt, was.UpdatedAt, his}}})
	wantLook(t, "bruno, in spaces/sync", r.Spaces[0], 0, his)
	wantLook(t, "anna, after bruno", f.seen(anna), 5, look)
	wantLook(t, "owner, after bruno", f.seen(owner), 1, nil)

	_, guest := f.account("guest")
	secret := f.invite(owner, space)
	if p := parse[previewJSON](t, f.call("POST", "/v1/invitations/preview", map[string]string{"token": secret}, guest.AccessToken, 200)); p.Palette != 1 {
		t.Fatalf("the invitation shows palette %d, want the space's 1", p.Palette)
	}
}

// Clients from before looks send their whole copy of a space at every round. It never becomes a choice, and they see
// the choice made elsewhere as the palette of the space.
//
//   - Bruno, who never chose, sends the space with another palette, name and time, and no look: he still sees the
//     owner's palette and look null, and no head moves.
//   - Anna chose 5 on a new client. Her old one receives palette 5, and sends it back, or another, with a later
//     time: her look and her head stay as they are. So with look null, that says nothing either.
func TestOldClientNeitherMakesNorLosesALook(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna", "bruno")
	anna, bruno := tokens[1], tokens[2]
	copyWith := func(palette int) roundWire {
		return roundWire{Spaces: []syncSpaceJSON{{ID: space, Name: "Mine", Palette: palette, Prompt: "mine", UpdatedAt: time.Now().UTC()}}}
	}
	before := f.head(bruno)
	r := f.round(bruno, copyWith(3))
	wantLook(t, "bruno", f.only(r), 1, nil)
	if r.Revision != before {
		t.Fatalf("an ignored copy moved the head from %d to %d", before, r.Revision)
	}

	look := aLook(5)
	chosen := f.choose(anna, f.seen(anna), look)
	before = f.head(anna)
	for _, palette := range []int{chosen.Palette, 3} {
		r = f.round(anna, copyWith(palette))
		got := f.only(r)
		wantLook(t, "anna's old client", got, 5, look)
		if r.Revision != before || got.Name != chosen.Name || got.Prompt != chosen.Prompt {
			t.Fatalf("the old client's copy changed something: %+v at %d, was %+v at %d", got, r.Revision, chosen, before)
		}
	}
	now := time.Now().UTC().Format(time.RFC3339Nano)
	f.callRaw("POST", "/v1/sync", `{"spaces":[{"id":"`+space+`","name":"Shared","palette":3,"prompt":"","updated_at":"`+now+`","look":null}]}`, anna, 200)
	wantLook(t, "anna, after look null", f.seen(anna), 5, look)
}

// The latest look wins, by when it was chosen.
//
//   - An older one, or one of the same instant, loses; a later one wins, whatever the time of the space's copy it
//     comes with.
//   - One from a clock that runs ahead counts as now: its time in the answer is not past the server's, and the next
//     choice made with a right clock still wins.
//   - The same palette chosen again only moves the time: the head stays.
func TestLatestLookWins(t *testing.T) {
	f := newFixture(t)
	_, tokens := f.shared("owner", "anna")
	anna := tokens[1]
	first := &lookJSON{5, past(time.Minute)}
	s := f.choose(anna, f.seen(anna), first)
	wantLook(t, "anna", s, 5, first)
	wantLook(t, "anna, after an older one", f.choose(anna, s, &lookJSON{2, first.UpdatedAt.Add(-time.Second)}), 5, first)
	wantLook(t, "anna, after one of the same instant", f.choose(anna, s, &lookJSON{2, first.UpdatedAt}), 5, first)
	stale := s
	stale.UpdatedAt = s.UpdatedAt.Add(-time.Hour)
	later := &lookJSON{6, first.UpdatedAt.Add(time.Second)}
	wantLook(t, "anna, after a later one", f.choose(anna, stale, later), 6, later)

	before := f.head(anna)
	again := &lookJSON{6, later.UpdatedAt.Add(time.Second)}
	wantLook(t, "anna, after the same palette", f.choose(anna, s, again), 6, again)
	if now := f.head(anna); now != before {
		t.Fatalf("the same palette moved the head from %d to %d", before, now)
	}

	ahead := f.choose(anna, s, &lookJSON{7, time.Now().Add(24 * time.Hour).UTC()})
	if ahead.Palette != 7 || ahead.Look == nil || ahead.Look.UpdatedAt.After(time.Now()) || !ahead.Look.UpdatedAt.After(again.UpdatedAt) {
		t.Fatalf("a look from tomorrow: %+v %+v", ahead, ahead.Look)
	}
	right := aLook(4)
	wantLook(t, "anna, after a clock ahead", f.choose(anna, s, right), 4, right)
}

// The owner's choice is the space's palette, not a look.
//
//   - A look the owner sends, in either sync or with a space the server never saw, is ignored: palette and look null
//     stay, and no head moves.
//   - The owner recolours the space, by PATCH or in a round: Bruno, who never chose, sees the new palette; Anna, who
//     did, keeps hers. The owner sees its own.
func TestOwnersPaletteAndTheLooks(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna", "bruno")
	owner, anna, bruno := tokens[0], tokens[1], tokens[2]
	s := f.seen(owner)
	before := f.head(owner)
	wantLook(t, "owner", f.choose(owner, s, aLook(6)), 1, nil)
	wantLook(t, "owner, in spaces/sync", f.sync(owner, syncBody{Spaces: []syncSpaceJSON{{s.ID, s.Name, s.Palette, s.Prompt, s.UpdatedAt, aLook(6)}}}).Spaces[0], 1, nil)
	if now := f.head(owner); now != before {
		t.Fatalf("the owner's look moved the head from %d to %d", before, now)
	}
	_, alone := f.account("alone")
	made := f.round(alone.AccessToken, roundWire{Spaces: []syncSpaceJSON{{newUUID(), "New", 2, "", past(time.Minute), aLook(6)}}})
	wantLook(t, "who made the space", f.only(made), 2, nil)

	look := aLook(5)
	f.choose(anna, f.seen(anna), look)
	f.call("PATCH", "/v1/spaces/"+space, map[string]any{"name": s.Name, "palette": 3, "version": s.Version}, owner, 200)
	for _, palette := range []int{3, 4} {
		if palette == 4 {
			f.round(owner, roundWire{Spaces: []syncSpaceJSON{{ID: space, Name: s.Name, Palette: 4, UpdatedAt: time.Now().UTC()}}})
		}
		wantLook(t, "owner, recoloured", f.seen(owner), palette, nil)
		wantLook(t, "bruno, recoloured", f.seen(bruno), palette, nil)
		wantLook(t, "anna, recoloured", f.seen(anna), 5, look)
	}
}

// A look wakes the devices of who chose it, and nobody else's.
//
// The owner, Anna and Bruno hold GET /v1/events open.
//   - Anna chooses: her stream has her new head; the heads of the others do not move and their streams are quiet.
//   - The same look again wakes nobody, not even her.
func TestLookWakesOnlyItsAccount(t *testing.T) {
	f := newFixture(t)
	_, tokens := f.shared("owner", "anna", "bruno")
	owner, anna, bruno := tokens[0], tokens[1], tokens[2]
	heads := map[string]int64{owner: f.head(owner), anna: f.head(anna), bruno: f.head(bruno)}
	toOwner, toAnna, toBruno := f.listen(f.server, owner), f.listen(f.server, anna), f.listen(f.server, bruno)
	s, look := f.seen(anna), aLook(5)
	f.choose(anna, s, look)
	if got, head := toAnna.next(t), f.head(anna); got != head || head <= heads[anna] {
		t.Fatalf("anna was told %d, her head is %d and was %d", got, head, heads[anna])
	}
	f.choose(anna, s, look)
	toOwner.quiet(t, time.Second)
	toBruno.quiet(t, 10*time.Millisecond)
	toAnna.quiet(t, 10*time.Millisecond)
	if f.head(owner) != heads[owner] || f.head(bruno) != heads[bruno] {
		t.Fatalf("a look moved another member's head: owner %d, bruno %d, were %d and %d", f.head(owner), f.head(bruno), heads[owner], heads[bruno])
	}
}

// A look goes with the membership.
//
// Anna leaves and Bruno is removed, both with a look; both join again: they see the space's palette and look null,
// and can choose anew, even with a time before the look that is gone.
func TestLookGoesWithTheMembership(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna", "bruno")
	owner := tokens[0]
	for i, token := range tokens[1:] {
		mine := f.choose(token, f.seen(token), aLook(5))
		by := []string{token, owner}[i]
		f.call("DELETE", "/v1/spaces/"+space+"/members/"+mine.MembershipID, nil, by, 204)
		wantLook(t, "who joins again", f.join(token, f.invite(owner, space), "").spaceJSON, 1, nil)
		s := f.seen(token)
		wantLook(t, "who joined again", s, 1, nil)
		earlier := &lookJSON{2, past(time.Hour)}
		wantLook(t, "who chooses again", f.choose(token, s, earlier), 2, earlier)
	}
}

// A look that can't be one refuses the whole request, as the space's other fields do, whoever sends it.
//
//   - Palette 8 or -1, no palette (it is not 0), no time, a field that is not there: 400, in both syncs.
//   - Nothing of the request is written.
func TestLookValidation(t *testing.T) {
	f := newFixture(t)
	space, tokens := f.shared("owner", "anna")
	owner, anna := tokens[0], tokens[1]
	now := time.Now().UTC().Format(time.RFC3339Nano)
	for _, look := range []string{
		`{"palette":8,"updated_at":"` + now + `"}`, `{"palette":-1,"updated_at":"` + now + `"}`, `{"updated_at":"` + now + `"}`,
		`{"palette":3}`, `{"palette":3,"updated_at":"` + now + `","icon":"sun"}`, `{}`, `3`,
	} {
		for _, token := range []string{owner, anna} {
			body := `{"spaces":[{"id":"` + space + `","name":"Never","palette":3,"prompt":"","updated_at":"` + now + `","look":` + look + `}]}`
			f.callRaw("POST", "/v1/sync", body, token, 400)
			f.callRaw("POST", "/v1/spaces/sync", body, token, 400)
		}
	}
	for who, token := range map[string]string{"owner": owner, "anna": anna} {
		s := f.seen(token)
		wantLook(t, who, s, 1, nil)
		if s.Name != "Shared" {
			t.Fatalf("a refused request wrote the name %q", s.Name)
		}
	}
}

// Migration 017 keeps every space and member, with no look, and a build that needs it refuses a database without it.
//
// A database at 016 with an owner, a member and their space, palette 2.
//   - Store.Ready fails before 017 and passes after it; applying the migrations twice is the same as once.
//   - Both see palette 2 and look null; the member can then choose, and the owner still sees 2.
//   - What the server before this one writes still fits: a membership without the new columns.
//   - The database refuses half a look, and a palette there isn't.
func TestMigrationToSpaceLooksKeepsMembers(t *testing.T) {
	store := unmigratedStore(t)
	ctx := context.Background()
	names, err := fs.Glob(migrations.Files, "*.sql")
	if err != nil {
		t.Fatal(err)
	}
	var before []string
	for _, name := range names {
		if name < "017" {
			before = append(before, name)
		}
	}
	applyMigrations(t, store, before...)
	account := func(name string) (id string) {
		t.Helper()
		if err := store.DB.QueryRow(`INSERT INTO users(email,first_name,last_name,password_hash,username,revision) VALUES($1||'@example.com','A','B','x',$1,1) RETURNING id::text`, name).Scan(&id); err != nil {
			t.Fatal(err)
		}
		return id
	}
	exec := func(sql string, args ...any) error {
		_, err := store.DB.Exec(sql, args...)
		return err
	}
	const join = `INSERT INTO space_memberships(space_id,user_id,name,role,revision) VALUES($1,$2,'x',$3,1)`
	owner, member, late := account("owner"), account("member"), account("late")
	var space string
	if err = store.DB.QueryRow(`INSERT INTO spaces(owner_id,name,palette) VALUES($1,'Casa',2) RETURNING id::text`, owner).Scan(&space); err != nil {
		t.Fatal(err)
	}
	for _, err := range []error{exec(join, space, owner, "owner"), exec(join, space, member, "member"), exec(`UPDATE sync_counter SET revision=1`)} {
		if err != nil {
			t.Fatal(err)
		}
	}
	if store.Ready(ctx) == nil {
		t.Fatal("Ready passed on a database without migration 017")
	}
	for range 2 {
		if err = postgres.Migrate(ctx, store.DB); err != nil {
			t.Fatal(err)
		}
	}
	if err = store.Ready(ctx); err != nil {
		t.Fatalf("Ready after 017: %v", err)
	}
	if err = exec(join, space, late, "member"); err != nil {
		t.Fatalf("a membership as the server before writes it: %v", err)
	}
	for _, set := range []string{`look_palette=3`, `look_updated_at=now()`, `look_palette=8,look_updated_at=now()`} {
		if exec(`UPDATE space_memberships SET `+set+` WHERE user_id=$1`, late) == nil {
			t.Fatalf("the database took %s", set)
		}
	}

	server := documented(t, httptest.NewServer(httpapi.New(store, slog.New(slog.NewTextHandler(io.Discard, nil)))))
	t.Cleanup(server.Close)
	f := &fixture{t, store, server}
	session := func(user string) string {
		t.Helper()
		tokens, err := store.IssueSession(ctx, user, "x")
		if err != nil {
			t.Fatal(err)
		}
		return tokens.AccessToken
	}
	his, theirs := session(owner), session(member)
	wantLook(t, "the owner after 017", f.seen(his), 2, nil)
	s := f.seen(theirs)
	wantLook(t, "the member after 017", s, 2, nil)
	look := aLook(5)
	wantLook(t, "the member's first look", f.choose(theirs, s, look), 5, look)
	wantLook(t, "the owner after it", f.seen(his), 2, nil)
}
