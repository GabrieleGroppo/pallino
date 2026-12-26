---
name: semver
description: How Pallino numbers its versions with Semantic Versioning (MAJOR.MINOR.PATCH), for the Android app and for Pallino Cloud (the server, with the web app it serves), which each have their own. It covers choosing the next version from the CHANGELOG, what counts as a breaking change for each (the data on the phone and on the server, .pallino files and backups, the API v1, the sync protocol, the Add syntax, the configuration of whoever runs the server), changing a format, the schema or the protocol without breaking anyone (expand, migrate, contract), versionName, versionCode and internal/version with their +build.N, the vX.Y.Z and cloud-vX.Y.Z tags, images, release candidates, and the 0.x beta phase. Use it whenever a release or hotfix is prepared, a version number is chosen, bumped, written or shown, a tag is created, or the user asks which version this is or what the next one is. Also use it when a change touches a database or a migration, a file format, a route or its JSON, the sync protocol or the capabilities, an environment variable or a command, or removes or redefines a feature or syntax, so its compatibility is decided before it merges.
---

# Pallino's versions: SemVer

A version is `MAJOR.MINOR.PATCH`, for example `0.15.0`. A version number is a promise to whoever depends on you, so
the number has to say what an update does to them. Releases and hotfixes are numbered here. How they reach `main`
(`scripts/release.sh`) is in the gitflow skill.

## Two versions in one repository

| Part      | What it is                                                | Tag             | Its changelogs                               | Its promises                               |
|-----------|-----------------------------------------------------------|-----------------|----------------------------------------------|--------------------------------------------|
| `android` | the app, with `core/`                                     | `vX.Y.Z`        | `android/CHANGELOG.md`                       | [references/android.md](references/android.md) |
| `cloud`   | the server, with the web app it serves (`web/`, `core/`)  | `cloud-vX.Y.Z`  | `cloud/CHANGELOG.md`, `web/CHANGELOG.md`     | [references/cloud.md](references/cloud.md)     |

They are never aligned: Pallino 0.33.0 and Pallino Cloud 0.28.0 work together, and so do many other pairs. What tells
them apart is `/v1/capabilities`, not the numbers. Moving one doesn't move the other, and one release can carry both.
The website (`site/`) has no version. **Read the reference of the part you are numbering**: it has the promises, the
examples, what to look at in the diff, and where the number is written.

## Which number goes up

Every feature branch files its changes under `[Unreleased]` in the changelog of the part it touches (see the gitflow
skill), so the sections there decide the number. The highest section wins; for `cloud`, across its two files. When a
number goes up, everything to its right goes back to zero: 2.4.1 → 2.5.0 → 3.0.0.

| CHANGELOG section | Bump  | When                                                                                                         |
|-------------------|-------|--------------------------------------------------------------------------------------------------------------|
| Breaking          | MAJOR | A promise of that part is broken: someone has to act, or something they rely on stops working or changes meaning |
| Added             | MINOR | Something new, and everything that worked keeps working                                                      |
| Changed, Removed  | MINOR | Something works differently but still works                                                                  |
| Fixed             | PATCH | A bug fixed, or the same thing done faster or lighter                                                        |
| Security          | PATCH | A vulnerability closed, in the part or in one of its dependencies                                            |

Tests, docs, refactors and CI get no line and don't raise the number. If a release only has those, it's a PATCH.

Before trusting the sections, check that nothing escaped them, with the commands in the part's reference. A merged
change with no line, or a break filed under Changed, gets fixed in the CHANGELOG on the release branch.

A few cases are easy to get wrong:

- **A database version or migration.** It's MINOR or PATCH, depending on what it comes with. It's never MAJOR on its
  own, because the data is kept. Note it under Changed so the release says it.
- **A fix and a feature in the same release.** That's MINOR.
- **A hotfix.** It's always a PATCH of the released version. The course's diagram labels a hotfix "2.0 → 2.1", but
  in SemVer a fix alone is a PATCH.
- **A change in `core/`.** Both apps are built with it: each part that will show it gets a line, in its own changelog.
- **Renaming or removing something people rely on.** That's Breaking, even when the replacement is better. Prefer to
  deprecate first: in a MINOR the old thing keeps working and says it will go away, and the removal waits for a
  MAJOR. Old files are never deprecated: they stay importable forever.

### While they are in 0.x (the beta)

SemVer says that in major version zero "anything MAY change at any time". So until 1.0.0:

- **Breaking, Added and Changed raise the MINOR.** MAJOR stays 0.
- **Fixed and Security raise the PATCH.**
- **A breaking change in 0.x still goes under Breaking**, so the release says it loudly. The promises about data,
  files and the phones' sync hold in 0.x too: real people use them.
- **1.0.0 is the user's decision**, for when that part is declared stable. Never move to 1.0.0 on your own.

Tell the user each version with the reasoning, in this shape:

```
Next version: Pallino 0.15.0, a MINOR (0.x: new features and one breaking change)
- Breaking: footnotes are no longer drawn
- Added: shared spaces with QR invitations; notes, tasks and pictures sync through Pallino Cloud; note History; …
- Compatibility: database 7 → 15, migrated automatically; backup format unchanged; sync protocol 2, compatible
```

For a MAJOR (in 0.x, a MINOR because of a breaking change), for 1.0.0, or for a borderline case, ask before running
`scripts/release.sh start`.

## Changing a format without breaking anyone: expand, migrate, contract

There are phones on different versions in the same shared space, the web app, the server and its previous version
during a deploy, and files on disk. So a change to something two sides read never happens in one step. Examples are a
field of the sync protocol, a column the queries read, the shape of a JSON response, or a field of the backup.

Renaming in one step breaks whoever still runs the earlier version. Spread it over releases:

1. **Expand (MINOR).** Add the new field or column next to the old one. Write both, and read the new one, falling
   back to the old one. Every version still understands every other, and the previous server still runs on the schema.
2. **Migrate.** Fill in the new field for existing data: in a migration, in the background, or as the app starts.
   Nobody reads the old one any more, but it's still written, so going back one version still works.
3. **Contract (MAJOR, a MINOR in 0.x).** Stop writing the old field, only once no supported phone, client or server
   reads it. Until 1.0.0 the user decides when that is. This is the only breaking step, and it goes under Breaking;
   after it the previous server may not run on the schema.

For the sync protocol, use the server's `/v1/capabilities`. A phone reads them and sends only what the server
understands, and the server keeps accepting what earlier phones send. A new protocol number is announced next to the
old one before the old one is ever refused. `docs/CLOUD-PLAN.md` and `cloud/docs/IMPLEMENTING.md` already work this way,
with each phase compatible with the server of the phase before. One repository doesn't change this: an app update and
a deploy never reach everybody at the same moment.

For files, the import side never contracts. A backup or `.pallino` file from any earlier version is read forever, so
only writing changes.

When a change can't follow these steps, it's Breaking. Say so before writing it: the user may prefer the longer road.

## Tags, dates and candidates

- **The tag.** An annotated tag goes on the merge commit of the release or hotfix into `main`. Once pushed, it's never
  moved or deleted; the GitHub ruleset "Versions stay" enforces it for `v*`. A botched release gets fixed by the next
  version. The server's tags up to `cloud-v0.27.0` come from its earlier repository, where they were `v0.27.0`.
- **The changelog.** Its `[X.Y.Z] - date` section is the version's description, and the GitHub Release shows it.
- **On `dev`** the versions are the last releases' (they come back with the merge of the release). Dev builds of the app
  are told apart by CI's "dev build N" and never get a `v*` tag. Only releases and hotfixes are versions.
- **Release candidates are optional.** Use `X.Y.Z-rc.1`, `-rc.2` … on the release branch only when the user wants to live
  with a candidate for a while (on the phone, say). The last commit before `finish` sets `"X.Y.Z"` again. A candidate
  sorts before its release (`0.15.0-rc.2 < 0.15.0`), which is exactly what it is.
- **Other counters** version a format, not a part: the Room database version, `Backup.VERSION`, the last migration's
  number, the sync protocol and its epochs, the AI-extraction protocol. Never align them with a version. When one of
  them changes, check the promises.
