# Pallino Cloud's version

One number for the server (`cloud/`) and the web app it serves (`web/`): they come out together, built from the same
commit, tried together by CI, and the host runs that pair. A release with changes in only one of the two is normal.

## What Pallino Cloud promises

These four, and only breaking one of them is a breaking change. Paths are inside `cloud/`.

1. **The data it keeps.** An update keeps every account, session, space, project, note, version, task and picture.
   The schema only moves forward, with new numbered files in `migrations/` that `migrate` applies before the new API
   starts. A migration already applied is never edited (its checksum stops `migrate`), and no migration throws data
   away that a client may still need. The web app's own database in the browser is kept too.
2. **The API v1.** Every route in `docs/API.md` keeps its method, path, fields, status codes and error codes. A
   client written against an earlier version keeps working: it may ignore new fields, and it never has to send new
   ones.
3. **Sync with the phones on earlier versions.** A phone on any app version the server supports keeps syncing with
   it, alone and in shared spaces. `/v1/capabilities` is how the two sides agree: `sync.protocol`, `kinds`,
   `sharing`, `versions`, `blobs` and the `limits`. What earlier phones send is still accepted.
4. **Whoever runs it.** An update needs no change to the deploy: the environment variables (`DATABASE_URL`,
   `DIRECT_DATABASE_URL`, `HTTP_ADDR`, `REGISTRATION_MODE`, `PUBLIC_URL`, `BLOB_DIR`, `FCM_CREDENTIALS_FILE`, `SMTP_*`, `MAIL_FROM`), the
   commands (`api`, `migrate`, `migrate rotate-epochs`, `create-user`), the names of the images, and the services and
   volumes of the Compose files (`compose.yaml`, and `deploy/compose.yaml` with `/etc/pallino/pallino.env` on the
   host) keep their meaning, and nothing new is required.

Going back to an earlier version is not a promise, but it usually works: see "expand, migrate, contract".

## Examples

| Section  | Examples                                                                                                                                        |
|----------|-------------------------------------------------------------------------------------------------------------------------------------------------|
| Breaking | a route or a field removed or renamed; a new required field; a sync protocol earlier phones can't speak; a lower limit; a new required variable |
| Added    | a new route; a new optional field; a new `kind` announced in capabilities; a new optional variable; something new in the web app                |
| Changed  | a higher limit; a migration that reshapes tables and keeps the data; a longer session                                                           |
| Fixed    | a 500 on a valid request; a sync that missed a change; a query made faster                                                                      |
| Security | a check of who may read a space; an updated library with a CVE                                                                                  |

- **A new response field** is Added: clients ignore what they don't know. A new required request field is Breaking,
  because earlier phones don't send it.
- **A limit.** Raising one is Changed. Lowering one is Breaking: an earlier phone may already send that much.
- **A migration that reshapes tables** gets a line under Changed, so whoever runs the server knows `migrate` has work
  to do.

## What to look at

```bash
last=$(git describe --tags --abbrev=0 --match 'cloud-v*' main)
git log --first-parent --format='%h %s' "$last"..dev -- cloud web core    # every merge into dev
git diff --stat "$last"..dev -- cloud/migrations                          # the schema touched
git diff "$last"..dev -- cloud/internal/config cloud/internal/httpapi/capabilities.go 'cloud/internal/httpapi/dto_*.go'  # config, capabilities, JSON
```

The diff of the code also matters:

- the migrations and the queries in `internal/postgres` (promise 1);
- the routes and their DTOs in `internal/httpapi`, and `docs/API.md` (promise 2);
- `internal/httpapi/capabilities.go`, the limits in `internal/cloud` and the sync round (promise 3);
- `internal/config`, `cmd/`, the Dockerfiles, `compose.yaml` and `deploy/` (promise 4).

## Where it lives

- **`Number` in `cloud/internal/version/version.go`.** It's exactly `"X.Y.Z"`, or `"X.Y.Z-rc.N"` while a release
  candidate runs somewhere. `scripts/release.sh` sets it, and CI writes its build number into `Build` at build time, as
  SemVer build metadata: `0.1.0+build.42`. `/health/live` and the "API listening" log line show it.
- **`x-image` and `x-web-image` in `cloud/deploy/compose.yaml`.** The images the host runs, both of `Number`:
  `scripts/release.sh` writes all three, and CI refuses a branch where they differ. A release candidate set by hand goes
  in all of them.
- **The images.** `ghcr.io/<owner>/pallino/cloud:X.Y.Z` and `ghcr.io/<owner>/pallino/web:X.Y.Z`, published by CI with the
  Release; `:latest` is the newest release. A version's images are never pushed again once its Release exists. Up to
  0.27.0 the server's were `ghcr.io/<owner>/pallino-cloud:X.Y.Z` and the web's were named by their commit.
- **The GitHub Release `cloud-vX.Y.Z`** has that version's section of both changelogs. It's never the "latest" one:
  that is the app's, where people find the APK.
