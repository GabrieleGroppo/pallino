---
name: gitflow
description: Pallino's branching model, GitFlow (not trunk-based). It covers which branch a change starts from and goes back into (main, dev, feature/*, release/*, hotfix/*), how branches are named and merged, the CHANGELOG line every feature adds, and how a release or an urgent fix reaches main and the published APK with scripts/release.sh. Use it before starting any change, before creating, switching or merging a branch, before committing or pushing, when handling Dependabot pull requests, and whenever the user talks about a release, a hotfix, "ship", "pubblica", main or dev, even without saying GitFlow. Version numbers are covered by the semver skill.
---

# Pallino's branches: GitFlow

The user chose GitFlow over trunk-based development on purpose. Don't suggest committing straight to `main` or
`dev` to save time. In the course's comparison, GitFlow suits established products whose released version must stay
stable. Pallino is used every day on a phone with real data, and every push to `main` publishes an APK that installs
over the user's app. `main` must hold only what was meant to be released. `dev` is where finished work comes
together and gets tried in the dev channel.

The course's `master`/`develop` are Pallino's `main`/`dev`.

## The branches

| Branch           | Starts from | Merges into                             | Lives          | Holds                                                                                          |
|------------------|-------------|-----------------------------------------|----------------|------------------------------------------------------------------------------------------------|
| `main`           | n/a         | n/a                                     | always         | released versions only: each merge commit is one release, tagged `vX.Y.Z`                      |
| `dev`            | n/a         | n/a                                     | always         | finished work waiting for the next release                                                     |
| `feature/<name>` | `dev`       | `dev`                                   | hours to days  | one change, with its CHANGELOG line                                                            |
| `release/X.Y.Z`  | `dev`       | `main` and `dev`                        | a few days     | the version bump, fixes found while testing the release, docs. No new features                 |
| `hotfix/X.Y.Z`   | `main`      | `main` and `dev` (or the open release)  | hours          | one urgent fix to the released app                                                             |

`scripts/release.sh` drives releases and hotfixes. Run `scripts/release.sh status` to see the last version, what is
waiting on `dev`, and the open branches.

What CI does with them (`.github/workflows/build-apk.yml`, on every branch push; tags don't start it):

- **`main`, `release/*` and `hotfix/*`:** the whole quality gate runs in this order: secret scan (gitleaks), unit
  tests, lint, the signed APK. If one fails, nothing is published, and `release.sh finish` doesn't merge.
- **`dev` and the feature branches:** only the secret scan and the signed APK, as an artifact of the run. Their tests
  and lint are `scripts/check.sh` on the computer, before a feature merges into `dev` (see below).
- **`main`:** it publishes the GitHub Release `vX.Y.Z`, with the APK and that version's CHANGELOG section. It
  refuses a `versionName` that isn't `X.Y.Z`, and a version whose tag is already on another commit (a release
  without a new number). It keeps the last 5 Releases, but every `v*` tag stays.
- **`dev`:** it publishes a prerelease "dev build N".
- **A push that touches only `web/`** builds no APK and publishes none, on `dev` and the feature branches: only the
  secret scan runs. What counts is what changed since the last dev build.
- **Firebase App Distribution, after those:** the same APK goes to testers outside the repo, with the same notes, to
  the group in the repository variable `PALLINO_DISTRIBUTION_GROUP_RELEASE` (main) or `PALLINO_DISTRIBUTION_GROUP_DEV`
  (dev). Without its secrets, or that branch's group, the step is skipped.

Pallino Web (`web/`) has a workflow of its own, `.github/workflows/web.yml`, on the pushes to `dev` and the pull
requests that touch `web/`, `core/` or the Room schema: the core's tests, the web's, two browsers, the sync against a
real server. It ships from `dev`, not from `main`: each of those pushes to `dev` publishes the image
`ghcr.io/<owner>/pallino/web:sha-<commit>`, and the server serves it only when pallino-cloud's `deploy/compose.yaml`
names it. The web has no version, tag or release of its own, and `main` stays the Android releases.

GitHub enforces part of this, and its refusals are on purpose:

- `main` and `dev` reject force pushes and deletion, for the owner too.
- The ruleset "Versions stay" stops any `v*` tag from being moved or deleted.

Don't try to get around them.

## Rules, and why

- **Commit on `main` only through a merge.** `main` changes only by merging a `release/*` or `hotfix/*` branch,
  because every push there is a release to the user's phone.
- **Don't commit directly on `dev` either.** Every change, small ones too, goes on a feature branch. Then
  `git log --first-parent dev` reads as a list of features, and each one can be reverted as a whole.
- **Keep branches short-lived: hours or days, not weeks.** Long-lived branches mean painful merges.
  - Split a big piece of work (a Pallino Cloud phase, say) into pieces that each leave the app working, and merge
    each one.
  - If `dev` has moved a lot, merge `dev` into the feature branch (`Merge dev into feature/<name>: …`). Don't rebase
    a branch that was already pushed.
- **Always merge with `--no-ff`.** Each feature, release and hotfix stays one merge commit, even when a fast-forward
  is possible. That is what makes `git log --first-parent main` the list of releases.
- **Never rewrite `main` or `dev`, and never move or delete a pushed `v*` tag.** No rebase and no force push on them.
  Someone may have installed that version, so a wrong release is fixed by the next version (see the semver skill).
- **Have only one release branch and one hotfix branch open at a time.** `release.sh` refuses a second one.

### Names

- Feature branches: `feature/<what-it-does>`, short kebab-case, for example `feature/note-history` or
  `feature/share-spaces`.
- Release and hotfix branches carry the version they will publish: `release/0.15.0`, `hotfix/0.15.1`.
- Branches made by Claude Code cloud sessions (`ccr-…`) and Dependabot's (`dependabot/…`) are feature branches with a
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

1. **Add its CHANGELOG lines.** Write them in `CHANGELOG.md` under `[Unreleased]`, in the right section (Breaking,
   Added, Changed, Fixed, Security; the file's header and the semver skill say which), on the feature branch. Write
   one line per thing a user would notice, in plain words. Tests, docs, refactors and CI get no line.
   - If the change breaks one of the promises in the semver skill, it goes under **Breaking**, and you tell the user
     before merging.
   - What changes only in Pallino Web goes in `web/CHANGELOG.md` (in Italian), under `[Unreleased]`, and not here: the
     GitHub Release of the Android app shows this file.
   - Without these lines the release wouldn't know the change exists: `release.sh` and the GitHub Release read the
     CHANGELOG.
2. **Run `scripts/check.sh`** (tests and lint, the gate CI applies on `main`, `release/*` and `hotfix/*`), and for a
   change in `web/` or `core/` the web's checks too (AGENTS.md). CI doesn't
   run them on feature branches or `dev`, so this is the only check before the merge.
3. **Do the device check** from AGENTS.md, for a behaviour or UI change.

Then merge it:

```bash
git switch dev
git merge --no-ff feature/<name> -m "Merge feature/<name> into dev: <what it brings>"
git branch -d feature/<name>
```

When several features have edited `[Unreleased]`, the CHANGELOG may conflict. Keep both sides' lines, each in its
section.

Push `dev` only when the user asks, because every push publishes a dev prerelease. When pushing, also delete the
remote copy of the feature branch if there was one (`git push origin --delete feature/<name>`).

### Dependabot pull requests

Every week Dependabot opens pull requests into `dev`: minor and patch updates grouped, major ones alone. Treat each one
as a feature branch:

- **CI must be green.** Read the release notes of anything major.
- **Merge with "Create a merge commit"** (or locally with `--no-ff`).
- **Add a CHANGELOG line only when users notice the update:** a closed vulnerability goes under Security, a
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
   - It sets `versionName` to `X.Y.Z` and `versionCode` to `main`'s + 1, turns `[Unreleased]` into `[X.Y.Z] - date`,
     and commits `Version X.Y.Z`.
3. **Test the release, not dev.**
   1. Run `scripts/check.sh`.
   2. Install this branch's build on the emulator (test-devices skill) and go through the main flows (Add, Notes,
      Tasks, Focus, backup, sync if touched).
   3. Commit fixes on `release/X.Y.Z` itself, each with its line under `[X.Y.Z]`.

   New features found missing wait for the next release on `dev`. This step matters because an Android release
   can't be rolled back (see the hotfix section below).
4. **Finish it:** `scripts/release.sh finish`. This is the quality gate:
   1. It pushes the branch and waits for CI to be green on that exact commit. `main` then gets exactly that tree:
      the script refuses if `main` holds anything the branch lacks.
   2. It merges into `main` with `--no-ff`. The message is `Release X.Y.Z` with the CHANGELOG section as its body.
   3. It tags `vX.Y.Z` (annotated, "Pallino X.Y.Z").
   4. It merges the branch back into `dev` and deletes it.

   If the merge back conflicts (usually the CHANGELOG), resolve it, commit, and delete the branch.
5. **Publish it:** `scripts/release.sh publish`. It pushes `main`, `dev` and the tag in one atomic push, deletes the
   remote release branch, and follows the run on `main` until the GitHub Release exists.

## A hotfix

A hotfix is for a bug in the released app that can't wait for the next release: a crash, data at risk, broken sync.
It starts from `main`, not `dev`, because `dev` holds unreleased features and a hotfix must ship only the fix.

The way out of a bad release is forward, with a new version, not back. On Android a release can't be rolled back on
the phone:

- the package installer refuses a lower `versionCode` unless the app is uninstalled, which deletes its data;
- Room won't open a database written by a newer schema.

So:

1. **Open it:** `scripts/release.sh hotfix`. It creates `hotfix/X.Y.Z` from `main`, where X.Y.Z is the last release
   with PATCH + 1, bumps the version, and adds an empty `[X.Y.Z]` section with `### Fixed`.
2. **Fix it**, with a test that fails without the fix. Describe the fix under `### Fixed` and commit.
3. **Check it:** run `scripts/check.sh` and check the fix on the emulator.
4. **Finish it:** `scripts/release.sh finish`. It works as for a release, but merges back into the open
   `release/*` branch if there is one, else into `dev`.
   - Into a release branch, the version lines and the CHANGELOG conflict. Keep the release's `versionName`, give it
     the hotfix's `versionCode` + 1, and keep both CHANGELOG sections.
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

Before the first `v*` tag exists, the last release is `main` as it is: 0.14-beta, from before this flow.
