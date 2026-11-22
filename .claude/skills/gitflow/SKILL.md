---
name: gitflow
description: Pallino Cloud's branching model, GitFlow (not trunk-based). It covers which branch a change starts from and goes back into (main, dev, feature/*, release/*, hotfix/*), how branches are named and merged, the CHANGELOG line every feature adds, and how a release or an urgent fix reaches main, its image and its GitHub Release with scripts/release.sh. Use it before starting any change, before creating, switching or merging a branch, before committing or pushing, when handling Dependabot pull requests, and whenever the user talks about a release, a hotfix, a deploy, "ship", "pubblica", main or dev, even without saying GitFlow. Version numbers are covered by the semver skill.
---

# Pallino Cloud's branches: GitFlow

The user chose GitFlow over trunk-based development on purpose, for the app and for this server alike. Don't suggest
committing straight to `main` or `dev` to save time. In the course's comparison, GitFlow suits established products
whose released version must stay stable. The server keeps real accounts, notes and tasks, and phones on more than one
app version sync with it. `main` must hold only what was meant to be released: every push there publishes a version.
`dev` is where finished work comes together, and the dev server on Render runs it.

The course's `master`/`develop` are Pallino Cloud's `main`/`dev`.

## The branches

| Branch           | Starts from | Merges into                             | Lives          | Holds                                                                                          |
|------------------|-------------|-----------------------------------------|----------------|------------------------------------------------------------------------------------------------|
| `main`           | n/a         | n/a                                     | always         | released versions only: each merge commit is one release, tagged `vX.Y.Z`                      |
| `dev`            | n/a         | n/a                                     | always         | finished work waiting for the next release                                                     |
| `feature/<name>` | `dev`       | `dev`                                   | hours to days  | one change, with its CHANGELOG line                                                            |
| `release/X.Y.Z`  | `dev`       | `main` and `dev`                        | a few days     | the version bump, fixes found while testing the release, docs. No new features                 |
| `hotfix/X.Y.Z`   | `main`      | `main` and `dev` (or the open release)  | hours          | one urgent fix to the released server                                                          |

`scripts/release.sh` drives releases and hotfixes. Run `scripts/release.sh status` to see the last version, what is
waiting on `dev`, and the open branches.

What CI does with them (`.github/workflows/ci.yml`, on every branch push; tags don't start it):

- **Every branch:** the quality gate runs in this order: secret scan (gitleaks), formatting, modules, `go vet`,
  lint (staticcheck), the tests with the race detector on a real PostgreSQL, the build, then the whole Compose stack
  started and asked `/health/ready`, and the host's (`deploy/compose.yaml`) on the same build. The version check
  also wants `deploy/compose.yaml` to name the image of `internal/version`'s number. If one fails, nothing is
  published.
- **`main`:** it publishes the version: the image `ghcr.io/<owner>/pallino-cloud:X.Y.Z` (and `:latest`) and the
  GitHub Release `vX.Y.Z` with that version's CHANGELOG section. It refuses a version in `internal/version` that
  isn't `X.Y.Z`, and a version whose tag is already on another commit (a release without a new number). Tags,
  Releases and images all stay. The host deploys that image on its own (below).
- **`dev`:** CI publishes nothing. The dev server (`pallino-cloud.onrender.com`) is built from `dev` by Render,
  outside this pipeline.

GitHub enforces part of this, and its refusals are on purpose:

- `main` and `dev` reject force pushes and deletion, for the owner too.
- The ruleset "Versions stay" stops any `v*` tag from being moved or deleted.

Don't try to get around them.

## Rules, and why

- **Commit on `main` only through a merge.** `main` changes only by merging a `release/*` or `hotfix/*` branch,
  because every push there is a release.
- **Don't commit directly on `dev` either.** Every change, small ones too, goes on a feature branch. Then
  `git log --first-parent dev` reads as a list of features, and each one can be reverted as a whole.
- **Keep branches short-lived: hours or days, not weeks.** Long-lived branches mean painful merges.
  - Split a big piece of work (a phase of `docs/IMPLEMENTING.md`, say) into pieces that each leave the server
    working and compatible with the app, and merge each one.
  - If `dev` has moved a lot, merge `dev` into the feature branch (`Merge dev into feature/<name>: …`). Don't rebase
    a branch that was already pushed.
- **Always merge with `--no-ff`.** Each feature, release and hotfix stays one merge commit, even when a fast-forward
  is possible. That is what makes `git log --first-parent main` the list of releases.
- **Never rewrite `main` or `dev`, and never move or delete a pushed `v*` tag.** No rebase and no force push on them.
  Someone may run that version, so a wrong release is fixed by the next version (see the semver skill).
- **Have only one release branch and one hotfix branch open at a time.** `release.sh` refuses a second one.
- **A server change the app needs goes first.** When the app and the server change together (a sync field, a
  route), the server's feature reaches `dev`, and a release when the app's release depends on it, before the app
  relies on it. The app reads `/v1/capabilities` and keeps working with a server that lacks the feature.

### Names

- Feature branches: `feature/<what-it-does>`, short kebab-case, for example `feature/note-versions` or
  `feature/share-spaces`.
- Release and hotfix branches carry the version they will publish: `release/0.1.0`, `hotfix/0.1.1`.
- Branches made by Claude Code cloud sessions (`ccr-…`) and Dependabot's (`dependabot/…`) are feature branches with a
  generated name. They come from `dev` and go back into `dev`.

Merge messages follow the project's style, a sentence saying what the merge brings:

```
Merge feature/note-versions into dev: a note's earlier texts are kept, and one can be put back
```

## A change: the feature branch

Before the first edit of a new change, check where you are. If you're on `dev` or `main`, branch off:

```bash
git status --short --branch
git switch dev                       # skip if the work in progress is already on dev: switch -c carries it along
git switch -c feature/<name>
```

If the user works with the remote, update `dev` from it first (`git fetch origin && git merge --ff-only origin/dev`).
If you're already on a feature or `ccr-…` branch for this change, stay on it.

Commit only when the user asks.

### Finishing a feature

A feature goes into `dev` when the user says it's done or asks to merge or ship it. Before merging:

1. **Add its CHANGELOG lines.** Write them in `CHANGELOG.md` under `[Unreleased]`, in the right section (Breaking,
   Added, Changed, Fixed, Security; the file's header and the semver skill say which), on the feature branch. Write
   one line per thing a client or whoever runs the server would notice, in plain words. Tests, docs, refactors and
   CI get no line.
   - If the change breaks one of the promises in the semver skill, it goes under **Breaking**, and you tell the user
     before merging.
   - Without these lines the release wouldn't know the change exists: `release.sh` and the GitHub Release read the
     CHANGELOG.
2. **Run the checks CI runs** (`docs/TESTS.md`): `gofmt -l cmd internal migrations`, `go vet ./...`, staticcheck,
   and `go test -race -count=1 ./...` with `TEST_DATABASE_URL` set: without it the tests of `internal/httpapi` are
   skipped, which doesn't count as passing.
3. **Update the docs the change touches**: `docs/API.md` for a route, `docs/architecture.md` for a file,
   `docs/TESTS.md` for a test.

Then merge it:

```bash
git switch dev
git merge --no-ff feature/<name> -m "Merge feature/<name> into dev: <what it brings>"
git branch -d feature/<name>
```

When several features have edited `[Unreleased]`, the CHANGELOG may conflict. Keep both sides' lines, each in its
section.

Push `dev` only when the user asks, because the dev server is rebuilt from it and the phones syncing with it get the
change at once. When pushing, also delete the remote copy of the feature branch if there was one
(`git push origin --delete feature/<name>`).

### Dependabot pull requests

Every week Dependabot opens pull requests into `dev`, for Go modules, GitHub Actions and the Dockerfile's base
image: minor and patch updates grouped, major ones alone. Go itself is moved by hand, in `go.mod`, the Dockerfile and
CI's `go-version` together. Treat each pull request as a feature branch:

- **CI must be green.** Read the release notes of anything major.
- **Merge with "Create a merge commit"** (or locally with `--no-ff`).
- **Add a CHANGELOG line only when someone notices the update:** a closed vulnerability goes under Security, a
  behaviour change under Changed. Routine bumps get no line.

## A release

A release starts when the user wants what's on `dev` published ("facciamo la release", "pubblica", "ship it", "manda
su main"). A merge into `main` is always a release, so it needs the user's go-ahead. Each step that pushes needs it
too.

1. **Pick the version.** Follow the semver skill: the CHANGELOG's `[Unreleased]` sections decide it. Tell the user
   the version and why. Ask before a MAJOR version (or 1.0.0).
2. **Open the branch:** `scripts/release.sh start X.Y.Z`
   - It checks that `[Unreleased]` isn't empty and that X.Y.Z is above the last release.
   - It creates `release/X.Y.Z` from `dev`.
   - It sets `Number` in `internal/version/version.go` to `X.Y.Z`, turns `[Unreleased]` into `[X.Y.Z] - date`, and
     commits `Version X.Y.Z`.
3. **Test the release, not dev.**
   1. Run the checks above, with `TEST_DATABASE_URL`.
   2. Start the stack with `docker compose up --build -d --wait` on a copy of real data if a migration is in the
      release, and go through the main flows (the Bruno collection, a phone or the emulator syncing with it).
   3. Commit fixes on `release/X.Y.Z` itself, each with its line under `[X.Y.Z]`.

   New features found missing wait for the next release on `dev`.
4. **Finish it:** `scripts/release.sh finish`. This is the quality gate:
   1. It pushes the branch and waits for CI to be green on that exact commit. `main` then gets exactly that tree:
      the script refuses if `main` holds anything the branch lacks.
   2. It merges into `main` with `--no-ff`. The message is `Release X.Y.Z` with the CHANGELOG section as its body.
   3. It tags `vX.Y.Z` (annotated, "Pallino Cloud X.Y.Z").
   4. It merges the branch back into `dev` and deletes it.

   If the merge back conflicts (usually the CHANGELOG), resolve it, commit, and delete the branch.
5. **Publish it:** `scripts/release.sh publish`. It pushes `main`, `dev` and the tag in one atomic push, deletes the
   remote release branch, and follows the run on `main` until the image and the GitHub Release exist.

The host that runs the releases deploys the image on its own: doco-cd looks at `main` every two minutes and starts
`deploy/compose.yaml`, `migrate` first, then the new API (`docs/DEPLOY.md`). Until CI has published the image, the
deploy fails and doco-cd tries again, with the previous version still running. So publishing a release also deploys
it: the go-ahead for `publish` is the go-ahead for the deploy.

## A hotfix

A hotfix is for a bug in the released server that can't wait for the next release: a crash, data at risk, broken
sync, a vulnerability. It starts from `main`, not `dev`, because `dev` holds unreleased features and a hotfix must
ship only the fix.

The way out of a bad release is forward, with a new version. Going back to the previous image is possible only while
the schema is one it can still run on: migrations have no way down, so after a release whose migration contracts the
schema (see the semver skill) the previous version may not start. So:

1. **Open it:** `scripts/release.sh hotfix`. It creates `hotfix/X.Y.Z` from `main`, where X.Y.Z is the last release
   with PATCH + 1, sets the version, and adds an empty `[X.Y.Z]` section with `### Fixed`.
2. **Fix it**, with a test that fails without the fix. Describe the fix under `### Fixed` and commit.
3. **Check it:** run the checks above and try the fix on the Compose stack.
4. **Finish it:** `scripts/release.sh finish`. It works as for a release, but merges back into the open
   `release/*` branch if there is one, else into `dev`.
   - Into a release branch, the version lines and the CHANGELOG conflict. Keep the release's `Number` and its image
     in `deploy/compose.yaml`, and keep both CHANGELOG sections.
5. **Publish it:** `scripts/release.sh publish`, with the user's go-ahead.

## Where things stand

```bash
scripts/release.sh status                               # last version, what waits on dev, open branches
git log --first-parent --oneline main                   # releases, one per line
git branch --no-merged dev                              # work not in dev yet
scripts/dora.py                                         # how releases are going, from the v* tags
```

If a branch is more than about a week old and not merged, tell the user. It's on its way to a painful merge.

`scripts/dora.py` gives the four DORA metrics from the course:

- deployment frequency;
- lead time from commit to release;
- change failure rate (hotfixes / releases);
- time to restore.

Use them when the user asks how releases are going, or before suggesting a change to the process. Releases that come
rarely or carry many commits mean batches are getting big.

Before the first `v*` tag exists, nothing is released: `main` is the repository's first commit, and everything on
`dev` is `[Unreleased]`.
