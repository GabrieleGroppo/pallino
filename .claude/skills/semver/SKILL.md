---
name: semver
description: How Pallino numbers its versions with Semantic Versioning (MAJOR.MINOR.PATCH). It covers choosing the next version from the CHANGELOG, what counts as a breaking change for this app (data on the phone, .pallino files and backups, the Pallino Cloud sync protocol, the Add syntax), changing a format or the sync protocol without breaking anyone (expand, migrate, contract), versionName with its +build.N, versionCode, vX.Y.Z tags, release candidates, and the 0.x beta phase. Use it whenever a release or hotfix is prepared, a version number is chosen, bumped, written or shown, a tag is created, or the user asks which version this is or what the next one is. Also use it when a change touches the database, a file format, the sync protocol, or removes or redefines a feature or syntax, so its compatibility is decided before it merges.
---

# Pallino's versions: SemVer

A version is `MAJOR.MINOR.PATCH`, for example `0.15.0`. A version number is a promise to whoever depends on you, so
the number has to say what an update does to them. Releases and hotfixes are numbered here. How they reach `main`
(`scripts/release.sh`) is in the gitflow skill.

## What Pallino promises

SemVer asks a project to declare what it promises. A library promises its functions. Pallino's promises are these
four, and only breaking one of them is a breaking change:

1. **The data on the phone.** An update installs over the previous one and keeps everything. Database changes are
   migrated or imported automatically. The signing key and the `applicationId` stay the same.
2. **Files.** Every `.pallino` note, backup `.json` and Markdown/zip export written by an earlier version can still be
   imported. AGENTS.md requires this.
3. **Pallino Cloud.** A phone on this version keeps syncing with the server, and with phones in a shared space that
   run an earlier version. The server's `capabilities` (see `docs/CLOUD-PLAN.md`) are how the two sides agree.
4. **The user's habits.** Features stay, and what one writes in Add (`&project`, `#tag`, `!`, `@name`, `at place`,
   `;` reminders, dates) keeps its meaning.

Going back to an older version is not a promise. Android refuses to install a lower `versionCode` over a higher one,
and Room won't open a newer database.

## Which number goes up

Every feature branch files its changes in `CHANGELOG.md` under `[Unreleased]` (see the gitflow skill), so the
sections there decide the number. The highest section wins. When a number goes up, everything to its right goes back
to zero: 2.4.1 → 2.5.0 → 3.0.0.

| CHANGELOG section | Bump  | When                                                                                                                                         | Pallino examples                                                                                                                                                                     |
|-------------------|-------|----------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Breaking          | MAJOR | A promise is broken: the user has to act, older files no longer import, earlier phones can't sync, or a feature or syntax is removed or changes meaning | a new signing key; a sync protocol earlier phones can't speak; `&` no longer meaning project; footnotes no longer drawn                                                              |
| Added             | MINOR | Something new, and everything that worked keeps working                                                                                      | shared spaces; note History; a new Add token; an optional backup field older files don't need                                                                                        |
| Changed           | MINOR | Something works differently but still works                                                                                                  | the same space on every tab; a menu that groups three buttons                                                                                                                        |
| Fixed             | PATCH | A bug fixed, or the same thing done faster or lighter                                                                                        | a crash; a date parsed wrong; a long note that opens at once                                                                                                                         |
| Security          | PATCH | A vulnerability closed, in the app or in a dependency                                                                                        | an updated library with a CVE                                                                                                                                                        |

Tests, docs, refactors and CI get no line and don't raise the number. If a release only has those, it's a PATCH.

Before trusting the sections, check that nothing escaped them:

```bash
last=$(git describe --tags --abbrev=0 --match 'v*' main 2>/dev/null || echo main)  # before the first tag: main
git log --first-parent --format='%h %s' "$last"..dev                                # every merge into dev
git diff --stat "$last"..dev -- app/schemas                                          # database versions touched
git diff "$last"..dev -- app/build.gradle.kts | grep -E '^[+-].*(applicationId|signing)'  # identity changed?
```

The diff of the code also matters:

- `Backup.VERSION` and the importers in `data/` (promise 2);
- the sync protocol and the requests in the cloud data sources (promise 3);
- Add's parser and removed screens or settings (promise 4).

A merged change with no line, or a break filed under Changed, gets fixed in the CHANGELOG on the release branch.

A few cases are easy to get wrong:

- **A database version or migration.** It's MINOR or PATCH, depending on what it comes with. It's never MAJOR on its
  own, because the data is kept (promise 1). Note it under Changed so the release says it.
- **A fix and a feature in the same release.** That's MINOR.
- **A hotfix.** It's always a PATCH of the released version. The course's diagram labels a hotfix "2.0 → 2.1", but
  in SemVer a fix alone is a PATCH.
- **Renaming or removing something users rely on.** That's Breaking, even when the replacement is better. Prefer to
  deprecate first: in a MINOR the old thing keeps working and says it will go away, and the removal waits for a
  MAJOR. Old files are never deprecated: they stay importable forever.

### While Pallino is in 0.x (the beta)

SemVer says that in major version zero "anything MAY change at any time". So until 1.0.0:

- **Breaking, Added and Changed raise the MINOR.** MAJOR stays 0.
- **Fixed and Security raise the PATCH.**
- **A breaking change in 0.x still goes under Breaking**, so the release says it loudly. The promises about data and
  files hold in 0.x too.
- **1.0.0 is the user's decision**, for when Pallino is declared stable (end of the beta, a public release). Never
  move to 1.0.0 on your own.

The leading 0 is what says "beta". Versions before this rule were called `0.14-beta`, which isn't SemVer: it has no
PATCH, and `-beta` would make every version a pre-release of itself. From `0.15.0` on, `versionName` has no `-beta`.

Tell the user the version with the reasoning, in this shape:

```
Next version: 0.15.0, a MINOR (0.x: new features and one breaking change)
- Breaking: footnotes are no longer drawn
- Added: shared spaces with QR invitations; notes, tasks and pictures sync through Pallino Cloud; note History; …
- Compatibility: database 7 → 15, migrated automatically; backup format unchanged; sync protocol 2, compatible
```

For a MAJOR (in 0.x, a MINOR because of a breaking change), for 1.0.0, or for a borderline case, ask before running
`scripts/release.sh start`.

## Changing a format without breaking anyone: expand, migrate, contract

Pallino has phones on different versions in the same shared space, the server, and files on disk. So a change to
something both sides read never happens in one step. Examples are a field of the sync protocol, a column the server
keeps, or a field of the backup.

Renaming in one step breaks whoever still runs the earlier version. Spread it over releases:

1. **Expand (MINOR).** Add the new field next to the old one. Write both, and read the new one, falling back to the
   old one. Every version still understands every other.
2. **Migrate.** Fill in the new field for existing data, on the server or as the app starts. Nobody reads the old one
   any more, but it's still written, so going back one version still works.
3. **Contract (MAJOR, a MINOR in 0.x).** Stop writing the old field, only once no supported phone or server reads it.
   Until 1.0.0 the user decides when that is. This is the only breaking step, and it goes under Breaking.

For the sync protocol, use the server's `capabilities`. A phone reads them and sends only what the server
understands, and a server keeps accepting what earlier phones send. `docs/CLOUD-PLAN.md` already works this way,
with each phase compatible with the server of the phase before.

For files, the import side never contracts. A backup or `.pallino` file from any earlier version is read forever, so
only writing changes.

When a change can't follow these steps, it's Breaking. Say so before writing it: the user may prefer the longer road.

## Where the version lives

- **`versionName` in `app/build.gradle.kts`.** It's exactly `"X.Y.Z"`, or `"X.Y.Z-rc.N"` while a release candidate
  is handed around. `scripts/release.sh` sets it, and CI appends the build number as SemVer build metadata:
  `0.15.0+build.130`. That's what Profile and the information sheet show.
- **`versionCode` in `app/build.gradle.kts`.** It's `main`'s + 1 at every release and hotfix, never at other commits,
  and is never reused or lowered, because Android only installs an update over a lower `versionCode`.
- **The tag.** An annotated tag `vX.Y.Z` goes on the merge commit of the release or hotfix into `main`. Once pushed,
  it's never moved or deleted, and the GitHub ruleset "Versions stay" enforces this. A botched release gets fixed by
  the next version.
- **`CHANGELOG.md`.** Its `[X.Y.Z] - date` section is the version's description, and the GitHub Release `vX.Y.Z`
  shows it.
- **Other docs.** `docs/FEATURES.md`'s information-sheet example shows the format of the installed version. Historical mentions
  stay as they are, such as which version the screenshots were taken with, or BETA.md's status line.

On `dev`, `versionName` is the last release's (it comes back with the merge of the release). Dev builds are told
apart by CI's "dev build N" and never get a `v*` tag. Only releases and hotfixes are versions.

Release candidates are optional. Use `X.Y.Z-rc.1`, `-rc.2` … on the release branch only when the user wants to live
with a candidate for a while (on the phone, say). The last commit before `finish` sets `"X.Y.Z"` again. A candidate
sorts before its release (`0.15.0-rc.2 < 0.15.0`), which is exactly what it is.

Pallino has other version counters: the Room database version, `Backup.VERSION`, the sync protocol, and the
AI-extraction protocol. They version a format, not the app. Never align them with the app's version. When one of
them changes, check the four promises above.
