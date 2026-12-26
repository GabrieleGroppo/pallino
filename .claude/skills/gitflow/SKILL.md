---
name: gitflow
description: Pallino's branching model, GitFlow (not trunk-based). It covers which branch a change starts from and goes back into (main, dev, feature/*, release/*, hotfix/*), how branches are named and merged, the CHANGELOG line every feature adds and in which file, the checks each part of the repository needs, what CI runs, and how a release or an urgent fix of the app or of Pallino Cloud reaches main, the published APK, the images and the host with scripts/release.sh. Use it before starting any change, before creating, switching or merging a branch, before committing or pushing, when handling Dependabot pull requests, and whenever the user talks about a release, a hotfix, a deploy, "ship", "pubblica", main or dev, even without saying GitFlow. Version numbers are covered by the semver skill.
---

# Pallino's branches: GitFlow

The user chose GitFlow over trunk-based development on purpose. Don't suggest committing straight to `main` or
`dev` to save time. In the course's comparison, GitFlow suits established products whose released version must stay
stable. Pallino is used every day on a phone with real data, and its server keeps real accounts: a push to `main`
publishes an APK that installs over the user's app, and images the host deploys by itself. `main` must hold only what
was meant to be released. `dev` is where finished work comes together and gets tried in the dev channel.

The course's `master`/`develop` are Pallino's `main`/`dev`.

## One repository, three parts and a site

| Folder               | What it is                                      | Comes out as                                              | Changelog              |
|----------------------|-------------------------------------------------|-----------------------------------------------------------|------------------------|
| `android/`, `core/`  | the Android app                                 | `vX.Y.Z`: the APK                                         | `android/CHANGELOG.md` |
| `cloud/`             | Pallino Cloud, the server                       | `cloud-vX.Y.Z`: its image and the web's, then the deploy  | `cloud/CHANGELOG.md`   |
| `web/`, `core/`      | Pallino Web, which the server serves            | with the server, under its version                        | `web/CHANGELOG.md`     |
| `site/`              | pallino.me                                      | GitHub Pages, from `main`; no version                     | none                   |

One set of branches holds them all, so a change that touches two parts is one feature branch. A release can carry one
version or both.

## The branches

| Branch           | Starts from | Merges into                             | Lives          | Holds                                                                                          |
|------------------|-------------|-----------------------------------------|----------------|------------------------------------------------------------------------------------------------|
| `main`           | n/a         | n/a                                     | always         | released versions only: each merge commit is one release, with its tags                        |
| `dev`            | n/a         | n/a                                     | always         | finished work waiting for the next release                                                     |
| `feature/<name>` | `dev`       | `dev`                                   | hours to days  | one change, with its CHANGELOG line                                                            |
| `release/…`      | `dev`       | `main` and `dev`                        | a few days     | the version bumps, fixes found while testing the release, docs. No new features                |
| `hotfix/…`       | `main`      | `main` and `dev` (or the open release)  | hours          | one urgent fix to the released app or server                                                   |

`scripts/release.sh` drives releases and hotfixes. Run `scripts/release.sh status` to see the last versions, what is
waiting on `dev`, and the open branches.

## What CI does with them

`.github/workflows/ci.yml` runs on every branch push (tags don't start it): a secret scan (gitleaks), then only the
parts that changed, each in a workflow of its own (`android.yml`, `web.yml`, `cloud.yml`, `site.yml`). A push that changes
only docs or skills stops at the scan. `scripts/changed.sh` decides, and `scripts/changed.sh <commit>` says it here:

- **On `dev` and the feature branches** it compares with the last commit of the branch whose CI was green, so nothing a
  failed or replaced run left behind is missed; a new branch is compared with where it left `dev`.
- **On `main`, `release/*` and `hotfix/*`** each part is compared with its own last version. One that comes out again
  is checked in full; one that is as it was released is left alone.
- **`core/`, the Gradle files and `ci.yml`** belong to both apps. The server and the web are always tried together when
  one of them changed. Run the workflow by hand (`workflow_dispatch`) to check everything.

What each part does there:

- **Android.** The signed APK, as an artifact of the run. Unit tests and lint run only on `main`, `release/*` and
  `hotfix/*`: elsewhere they are `scripts/check.sh` on the computer, before a feature merges into `dev` (see below). `dev`
  publishes a prerelease "dev build N". `main` publishes the GitHub Release `vX.Y.Z` with the APK and that version's
  CHANGELOG section, and keeps the app's last 5 (every `v*` tag stays). Then the same APK goes to Firebase App
  Distribution, to the group in `PALLINO_DISTRIBUTION_GROUP_RELEASE` (main) or `PALLINO_DISTRIBUTION_GROUP_DEV` (dev);
  without its secrets, or that branch's group, the step is skipped.
- **Web.** The core's tests, the web's, two browsers, the sync with this commit's server, and the image.
- **Cloud.** Formatting, modules, `go vet`, staticcheck, the tests with the race detector on a real PostgreSQL, then the
  Compose stack started and asked `/health/ready`, and the host's (`cloud/deploy/compose.yaml`) on the same build.
- **A new version of the server, on `main`.** The host's stack once more, on the two images that were tested; then the
  images `ghcr.io/<owner>/pallino/cloud:X.Y.Z` and `…/web:X.Y.Z`, and the GitHub Release `cloud-vX.Y.Z`. All stay.

If one of these fails nothing is published, and `release.sh finish` doesn't merge.

GitHub enforces part of this, and its refusals are on purpose:

- `main` and `dev` reject force pushes and deletion, for the owner too.
- The ruleset "Versions stay" stops any `v*` tag from being moved or deleted. The same holds for `cloud-v*`, by rule.

Don't try to get around them.

## Rules, and why

- **Commit on `main` only through a merge.** `main` changes only by merging a `release/*` or `hotfix/*` branch,
  because every push there is a release to the user's phone or server.
- **Don't commit directly on `dev` either.** Every change, small ones too, goes on a feature branch. Then
  `git log --first-parent dev` reads as a list of features, and each one can be reverted as a whole.
- **Keep branches short-lived: hours or days, not weeks.** Long-lived branches mean painful merges.
  - Split a big piece of work (a Pallino Cloud phase, say) into pieces that each leave the app and the server working,
    and compatible with each other's earlier versions, and merge each one.
  - If `dev` has moved a lot, merge `dev` into the feature branch (`Merge dev into feature/<name>: …`). Don't rebase
    a branch that was already pushed.
- **Always merge with `--no-ff`.** Each feature, release and hotfix stays one merge commit, even when a fast-forward
  is possible. That is what makes `git log --first-parent main` the list of releases.
- **Never rewrite `main` or `dev`, and never move or delete a pushed `v*` or `cloud-v*` tag.** No rebase and no force push on them.
  Someone may have installed or run that version, so a wrong release is fixed by the next version (see the semver skill).
- **Have only one release branch and one hotfix branch open at a time.** `release.sh` refuses a second one.
- **A server change the app needs goes out first, or with it.** The app reads `/v1/capabilities` and keeps working with
  a server that lacks the feature: being in the same commit doesn't put a deploy and an update on the same second.

### Names

- Feature branches: `feature/<what-it-does>`, short kebab-case, for example `feature/note-history` or
  `feature/share-spaces`.
- Release and hotfix branches carry the versions they will publish: `release/android-0.33.0-cloud-0.28.0`,
  `release/cloud-0.29.0`, `hotfix/android-0.33.1`.
- Branches made by Claude Code cloud sessions (`ccr-…`, `claude/…`) and Dependabot's (`dependabot/…`) are feature branches with a
  generated name. They come from `dev` and go back into `dev`.

Merge messages follow the project's style, a sentence saying what the merge brings:

```
Merge feature/note-history into dev: a note's earlier texts are in its History, and one can be put back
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

Committing works as AGENTS.md says: the user's Git identity, and only when the user asks.

### Finishing a feature

A feature goes into `dev` when the user says it's done or asks to merge or ship it. Before merging:

1. **Add its CHANGELOG lines**, under `[Unreleased]`, in the right section (Breaking, Added, Changed, Fixed, Security;
   each file's header and the semver skill say which), on the feature branch. Write one line per thing a user, a client
   or whoever runs the server would notice, in plain words. Tests, docs, refactors and CI get no line.
   - Each part has its file (the table above): what shows in both apps gets a line in both. `web/CHANGELOG.md` is in
     Italian. The website gets none.
   - If the change breaks one of the promises in the semver skill, it goes under **Breaking**, and you tell the user
     before merging.
   - Without these lines the release wouldn't know the change exists: `release.sh` and the GitHub Release read them.
2. **Run the checks of what it touches.** For the app they are the only ones before the merge: CI doesn't run its tests
   and lint on feature branches or `dev`.
   - `android/`: `scripts/check.sh` (tests and lint).
   - `web/`: there, `npm run check`, `npm test`, `npm run build`, `npm run check:size`, and `npm run test:e2e` for the UI.
   - `core/`: both of the above.
   - `cloud/`: there, `gofmt -l cmd internal migrations`, `go vet ./...`, staticcheck, and `go test -race -count=1 ./...` with
     `TEST_DATABASE_URL` set (`cloud/docs/TESTS.md`): without it the tests of `internal/httpapi` are skipped, which
     doesn't count as passing.
3. **Do the device check** from AGENTS.md, for a change to the app's behaviour or UI.
4. **Update the docs it touches**: `docs/` for the app; for the server `cloud/docs/API.md` for a route,
   `cloud/docs/architecture.md` for a file, `cloud/docs/TESTS.md` for a test.

Then merge it:

```bash
git switch dev
git merge --no-ff feature/<name> -m "Merge feature/<name> into dev: <what it brings>"
git branch -d feature/<name>
```

When several features have edited `[Unreleased]`, a CHANGELOG may conflict. Keep both sides' lines, each in its
section.

Push `dev` only when the user asks, because a push that changes the app publishes a dev prerelease. When pushing, also delete the
remote copy of the feature branch if there was one (`git push origin --delete feature/<name>`).

### Dependabot pull requests

Every week Dependabot opens pull requests into `dev`, for Gradle, GitHub Actions, the server's Go modules and its
Dockerfile: minor and patch updates grouped, major ones alone. Go itself is moved by hand, in `cloud/go.mod`,
`cloud/Dockerfile` and the `go-version` of `cloud.yml` and `web.yml` together. Treat each pull request as a feature branch:

- **CI must be green.** Read the release notes of anything major.
- **Merge with "Create a merge commit"** (or locally with `--no-ff`).
- **Add a CHANGELOG line only when users notice the update:** a closed vulnerability goes under Security, a
  behaviour change under Changed. Routine bumps get no line.

## A release

A release starts when the user wants what's on `dev` published ("facciamo la release", "pubblica", "ship it", "manda
su main"). A merge into `main` is always a release, so it needs the user's go-ahead. Each step that pushes needs it
too.

1. **Pick the versions.** Follow the semver skill: the `[Unreleased]` sections decide them. A part with nothing there
   doesn't come out; every part with something does, because `main` gets the whole of `dev`. Tell the user each version
   and why. Ask before a MAJOR version (or 1.0.0).
2. **Open the branch:** `scripts/release.sh start android X.Y.Z cloud X.Y.Z` (or only one of the two)
   - It checks that each version is above that part's last one and has lines waiting, and that no part with lines is
     left out.
   - It creates `release/android-X.Y.Z-cloud-X.Y.Z` from `dev`.
   - For the app it sets `versionName`, and `versionCode` to `main`'s + 1. For the server it sets `Number` in
     `cloud/internal/version/version.go` and both images in `cloud/deploy/compose.yaml`.
   - It turns `[Unreleased]` into `[X.Y.Z] - date` in the changelogs that have lines, and commits `Version …`.
3. **Test the release, not dev.**
   1. Run the checks above for the parts that come out.
   2. The app: install this branch's build on the emulator (test-devices skill) and go through the main flows (Add,
      Notes, Tasks, Focus, backup, sync if touched).
   3. The server: start its stack with `docker compose up --build -d --wait` in `cloud/`, on a copy of real data if a
      migration is in the release, and go through the main flows (the Bruno collection, a phone syncing with it).
   4. Commit fixes on the release branch itself, each with its line under its version.

   New features found missing wait for the next release on `dev`. This step matters because an Android release
   can't be rolled back (see the hotfix section below).
4. **Finish it:** `scripts/release.sh finish`. This is the quality gate:
   1. It pushes the branch and waits for CI to be green on that exact commit. `main` then gets exactly that tree:
      the script refuses if `main` holds anything the branch lacks.
   2. It merges into `main` with `--no-ff`. The message is `Release android X.Y.Z, cloud X.Y.Z` with the CHANGELOG
      sections as its body.
   3. It tags `vX.Y.Z` (annotated, "Pallino X.Y.Z") and `cloud-vX.Y.Z` ("Pallino Cloud X.Y.Z").
   4. It merges the branch back into `dev` and deletes it.

   If the merge back conflicts (usually a CHANGELOG), resolve it, commit, and delete the branch.
5. **Publish it:** `scripts/release.sh publish`. It pushes `main`, `dev` and the tags in one atomic push, deletes the
   remote release branch, and follows the run on `main` until the GitHub Releases exist.

The host that runs the server deploys a new version of it on its own: doco-cd looks at `main` every two minutes and
starts `cloud/deploy/compose.yaml`, `migrate` first, then the new API (`cloud/docs/DEPLOY.md`). Until CI has published the
images, the deploy fails and doco-cd tries again, with the previous version still running. So the go-ahead for
`publish` is the go-ahead for the deploy. A release of the app alone doesn't touch the host's containers.

## A hotfix

A hotfix is for a bug in the released app or server that can't wait for the next release: a crash, data at risk, broken
sync, a vulnerability.
It starts from `main`, not `dev`, because `dev` holds unreleased features and a hotfix must ship only the fix.

The way out of a bad release is forward, with a new version, not back. On Android a release can't be rolled back on
the phone:

- the package installer refuses a lower `versionCode` unless the app is uninstalled, which deletes its data;
- Room won't open a database written by a newer schema.

On the server, going back to the previous images is possible only while the schema is one they can still run on:
migrations have no way down, so after one that contracts the schema (see the semver skill) the previous version may
not start.

So:

1. **Open it:** `scripts/release.sh hotfix android` (or `cloud`, for the server and the web). It creates
   `hotfix/android-X.Y.Z` from `main`, where X.Y.Z is that part's last release with PATCH + 1, bumps the version, and
   adds an empty `[X.Y.Z]` section with `### Fixed` to its changelog. A fix of the web goes there too, in
   `cloud/CHANGELOG.md`.
2. **Fix it**, with a test that fails without the fix. Describe the fix under `### Fixed` and commit.
3. **Check it:** run that part's checks, and try the fix on the emulator or on the Compose stack.
4. **Finish it:** `scripts/release.sh finish`. It works as for a release, but merges back into the open
   `release/*` branch if there is one, else into `dev`.
   - Into a release branch, the version lines and the CHANGELOG conflict. Keep the release's version, and both
     CHANGELOG sections. For the app, give it the hotfix's `versionCode` + 1; for the server, the release's number goes
     in `version.go` and in both images of `cloud/deploy/compose.yaml`.
5. **Publish it:** `scripts/release.sh publish`, with the user's go-ahead.

## Where things stand

```bash
scripts/release.sh status                               # last versions, what waits on dev, open branches
git log --first-parent --oneline main                   # releases, one per line
git branch --no-merged dev                              # work not in dev yet
scripts/dora.py [android|cloud]                         # how a part's releases are going, from its tags
```

If a branch is more than about a week old and not merged, tell the user. It's on its way to a painful merge.

`scripts/dora.py` gives the four DORA metrics from the course:

- deployment frequency;
- lead time from commit to release;
- change failure rate (hotfixes / releases);
- time to restore.

Use them when the user asks how releases are going, or before suggesting a change to the process. Releases that come
rarely or carry many commits mean batches are getting big.

Until 26 December 2026 the server, the web app and the site had repositories of their own (`pallino-cloud`,
`pallino-web`, `openburst/pallino-website`). They came in with their history, under the same hashes: `git log -- cloud`
stops at the import, and the commits from before are the second parent of that merge.
