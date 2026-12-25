---
name: semver
description: How Pallino Cloud numbers its versions with Semantic Versioning (MAJOR.MINOR.PATCH). It covers choosing the next version from the CHANGELOG, what counts as a breaking change for this server (the data it keeps, the API v1, the sync protocol and the phones on earlier app versions, the configuration and commands of whoever runs it), changing the schema, the API or the protocol without breaking anyone (expand, migrate, contract), the version in internal/version with its +build.N, vX.Y.Z tags and images, release candidates, and the 0.x phase. Use it whenever a release or hotfix is prepared, a version number is chosen, bumped, written or shown, a tag is created, or the user asks which version this is or what the next one is. Also use it when a change touches a migration, a route or its JSON, the sync protocol or the capabilities, an environment variable or a command, so its compatibility is decided before it merges.
---

# Pallino Cloud's versions: SemVer

A version is `MAJOR.MINOR.PATCH`, for example `0.1.0`. A version number is a promise to whoever depends on you, so
the number has to say what an update does to them. Releases and hotfixes are numbered here. How they reach `main`
(`scripts/release.sh`) is in the gitflow skill.

The server and the app have versions of their own, and they are never aligned: Pallino 0.15.0 and Pallino Cloud
0.1.0 can work together. What tells them apart is `/v1/capabilities`, not the numbers.

## What Pallino Cloud promises

SemVer asks a project to declare what it promises. A library promises its functions. Pallino Cloud's promises are
these four, and only breaking one of them is a breaking change:

1. **The data it keeps.** An update keeps every account, session, space, project, note, version, task and picture.
   The schema only moves forward, with new numbered files in `migrations/` that `migrate` applies before the new API
   starts. A migration already applied is never edited (its checksum stops `migrate`), and no migration throws data
   away that a client may still need.
2. **The API v1.** Every route in `docs/API.md` keeps its method, path, fields, status codes and error codes. A
   client written against an earlier version keeps working: it may ignore new fields, and it never has to send new
   ones.
3. **Sync with the phones on earlier versions.** A phone on any app version the server supports keeps syncing with
   it, alone and in shared spaces. `/v1/capabilities` is how the two sides agree: `sync.protocol`, `kinds`,
   `sharing`, `versions`, `blobs` and the `limits`. What earlier phones send is still accepted.
4. **Whoever runs it.** An update needs no change to the deploy: the environment variables (`DATABASE_URL`,
   `DIRECT_DATABASE_URL`, `HTTP_ADDR`, `REGISTRATION_MODE`, `PUBLIC_URL`, `BLOB_DIR`, `FCM_CREDENTIALS_FILE`, `SMTP_*`, `MAIL_FROM`), the
   commands (`api`, `migrate`, `migrate rotate-epochs`, `create-user`) and the services and volumes of the Compose
   files (`compose.yaml`, and `deploy/compose.yaml` with `/etc/pallino/pallino.env` on the host) keep their
   meaning, and nothing new is required.

Going back to an earlier version is not a promise, but it usually works: see "expand, migrate, contract" below.

## Which number goes up

Every feature branch files its changes in `CHANGELOG.md` under `[Unreleased]` (see the gitflow skill), so the
sections there decide the number. The highest section wins. When a number goes up, everything to its right goes back
to zero: 2.4.1 → 2.5.0 → 3.0.0.

| CHANGELOG section | Bump  | When                                                                                                                       | Pallino Cloud examples                                                                                                                 |
|-------------------|-------|----------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| Breaking          | MAJOR | A promise is broken: a client or a phone stops working, data is lost, or whoever runs it has to change the deploy           | a route or a field removed or renamed; a new required field; a sync protocol earlier phones can't speak; a lower limit; a new required variable |
| Added             | MINOR | Something new, and everything that worked keeps working                                                                    | a new route; a new optional field; a new `kind` announced in capabilities; a new optional variable                                    |
| Changed           | MINOR | Something works differently but still works                                                                                | a higher limit; a migration that reshapes tables and keeps the data; a longer session                                                  |
| Fixed             | PATCH | A bug fixed, or the same thing done faster or lighter                                                                      | a 500 on a valid request; a sync that missed a change; a query made faster                                                             |
| Security          | PATCH | A vulnerability closed, in the server or in a dependency                                                                   | a check of who may read a space; an updated library with a CVE                                                                        |

Tests, docs, refactors and CI get no line and don't raise the number. If a release only has those, it's a PATCH.

Before trusting the sections, check that nothing escaped them:

```bash
last=$(git describe --tags --abbrev=0 --match 'v*' main 2>/dev/null || echo main)  # before the first tag: main
git log --first-parent --format='%h %s' "$last"..dev                                # every merge into dev
git diff --stat "$last"..dev -- migrations                                           # the schema touched
git diff "$last"..dev -- internal/config internal/httpapi/capabilities.go internal/httpapi/dto_*.go  # config, capabilities, JSON
```

The diff of the code also matters:

- the migrations and the queries in `internal/postgres` (promise 1);
- the routes and their DTOs in `internal/httpapi`, and `docs/API.md` (promise 2);
- `internal/httpapi/capabilities.go`, the limits in `internal/cloud` and the sync round (promise 3);
- `internal/config`, `cmd/`, the Dockerfile, `compose.yaml` and `deploy/` (promise 4).

A merged change with no line, or a break filed under Changed, gets fixed in the CHANGELOG on the release branch.

A few cases are easy to get wrong:

- **A migration.** It's MINOR or PATCH, depending on what it comes with. It's never MAJOR on its own, because the
  data is kept (promise 1). Note it under Changed when it reshapes tables, so whoever runs the server knows `migrate`
  has work to do.
- **A new response field.** That's Added: clients ignore what they don't know. A new required request field is
  Breaking, because earlier phones don't send it.
- **A limit.** Raising one is Changed. Lowering one is Breaking: an earlier phone may already send that much.
- **A fix and a feature in the same release.** That's MINOR.
- **A hotfix.** It's always a PATCH of the released version.
- **Renaming or removing something clients rely on.** That's Breaking, even when the replacement is better. Prefer to
  deprecate first: in a MINOR the old thing keeps working next to the new one, and the removal waits for a MAJOR.

### While Pallino Cloud is in 0.x

SemVer says that in major version zero "anything MAY change at any time". So until 1.0.0:

- **Breaking, Added and Changed raise the MINOR.** MAJOR stays 0.
- **Fixed and Security raise the PATCH.**
- **A breaking change in 0.x still goes under Breaking**, so the release says it loudly. The promises about data and
  the phones' sync hold in 0.x too: real phones sync with this server.
- **The first release is 0.1.0.**
- **1.0.0 is the user's decision**, for when the server is declared stable (the backlog's "before the public
  deploy" points done, say). Never move to 1.0.0 on your own.

Tell the user the version with the reasoning, in this shape:

```
Next version: 0.2.0, a MINOR (0.x: new features)
- Added: …; Changed: …
- Compatibility: migrations 014–015, data kept; sync protocol 2, unchanged; no new variables
```

For a MAJOR (in 0.x, a MINOR because of a breaking change), for 1.0.0, or for a borderline case, ask before running
`scripts/release.sh start`.

## Changing a format without breaking anyone: expand, migrate, contract

The server has phones on different app versions, the web client, its own previous version during a deploy, and data
written by every earlier version. So a change to something both sides read never happens in one step. Examples are a
field of the sync protocol, a column the queries read, or the shape of a JSON response.

Renaming in one step breaks whoever still runs the earlier version. Spread it over releases:

1. **Expand (MINOR).** Add the new column or field next to the old one. Write both, and read the new one, falling
   back to the old one. Every client still understands the server, and the previous server still runs on the new
   schema, so going back one version still works.
2. **Migrate.** Fill in the new column for existing rows, in a migration or in the background. Nobody reads the old
   one any more, but it's still written.
3. **Contract (MAJOR, a MINOR in 0.x).** Stop writing the old field and drop it, only once no supported phone or
   client reads it and no deploy needs to go back. Until 1.0.0 the user decides when that is. This is the only
   breaking step, and it goes under Breaking; after it the previous version may not run on the schema.

For the sync protocol, use `/v1/capabilities`. A phone reads them and sends only what the server understands, and
the server keeps accepting what earlier phones send. A new protocol number is announced next to the old one before
the old one is ever refused. `docs/IMPLEMENTING.md` already works this way, with each phase compatible with the
server of the phase before.

## Where the version lives

- **`Number` in `internal/version/version.go`.** It's exactly `"X.Y.Z"`, or `"X.Y.Z-rc.N"` while a release candidate
  runs somewhere. `scripts/release.sh` sets it, and CI writes its run number into `Build` at build time, as SemVer
  build metadata: `0.1.0+build.42`. `/health/live` and the "API listening" log line show it.
- **The tag.** An annotated tag `vX.Y.Z` goes on the merge commit of the release or hotfix into `main`. Once pushed,
  it's never moved or deleted, and the GitHub ruleset "Versions stay" enforces this. A botched release gets fixed by
  the next version.
- **The image.** `ghcr.io/<owner>/pallino-cloud:X.Y.Z`, published by CI with the Release; `:latest` is the newest
  release. A version's image is never pushed again once its Release exists.
- **`x-image` in `deploy/compose.yaml`.** The image the host runs, the one of `Number`: `scripts/release.sh` writes
  both, and CI refuses a branch where they differ. A release candidate set by hand goes in both.
- **`CHANGELOG.md`.** Its `[X.Y.Z] - date` section is the version's description, and the GitHub Release `vX.Y.Z`
  shows it.

On `dev`, `Number` is the last release's (it comes back with the merge of the release), and `0.0.0` before the first.
The dev server says that number too: only releases and hotfixes are versions, and they're told apart by their tag.

Release candidates are optional. Use `X.Y.Z-rc.1`, `-rc.2` … on the release branch only when the user wants a
candidate to run for a while (on the dev server, say). The last commit before `finish` sets `"X.Y.Z"` again. A
candidate sorts before its release (`0.1.0-rc.2 < 0.1.0`), which is exactly what it is.

Pallino Cloud has other version counters: the number of the last migration, the sync protocol in capabilities, and
the sync epochs. They version a format, not the server. Never align them with the server's version. When one of them
changes, check the four promises above.
