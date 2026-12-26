# The app's version

## What Pallino promises

SemVer asks a project to declare what it promises. A library promises its functions. The app's promises are these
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

## Examples

| Section  | Examples                                                                                                                                                |
|----------|---------------------------------------------------------------------------------------------------------------------------------------------------------|
| Breaking | a new signing key; a sync protocol earlier phones can't speak; `&` no longer meaning project; footnotes no longer drawn; older files no longer imported |
| Added    | shared spaces; note History; a new Add token; an optional backup field older files don't need                                                           |
| Changed  | the same space on every tab; a menu that groups three buttons                                                                                           |
| Fixed    | a crash; a date parsed wrong; a long note that opens at once                                                                                            |
| Security | an updated library with a CVE                                                                                                                           |

## What to look at

```bash
last=$(git describe --tags --abbrev=0 --match 'v*' main)
git log --first-parent --format='%h %s' "$last"..dev -- android core                              # every merge into dev
git diff --stat "$last"..dev -- android/app/schemas                                               # database versions touched
git diff "$last"..dev -- android/app/build.gradle.kts | grep -E '^[+-].*(applicationId|signing)'  # identity changed?
```

The diff of the code also matters:

- `Backup.VERSION` and the importers in `data/` (promise 2);
- the sync protocol and the requests in the cloud data sources (promise 3);
- Add's parser in `core/` and removed screens or settings (promise 4).

## Where it lives

- **`versionName` in `android/app/build.gradle.kts`.** It's exactly `"X.Y.Z"`, or `"X.Y.Z-rc.N"` while a release candidate
  is handed around. `scripts/release.sh` sets it, and CI appends the build number as SemVer build metadata:
  `0.15.0+build.130`. That's what Profile and the information sheet show.
- **`versionCode`, there too.** It's `main`'s + 1 at every release and hotfix of the app, never at other commits, and is
  never reused or lowered, because Android only installs an update over a lower `versionCode`.
- **The GitHub Release `vX.Y.Z`** has the APK, and is the repository's "latest" one.
- **Other docs.** `docs/FEATURES.md`'s information-sheet example shows the format of the installed version. Historical
  mentions stay as they are, such as which version the screenshots were taken with, or BETA.md's status line.

Versions before this rule were called `0.14-beta`, which isn't SemVer: it has no PATCH, and `-beta` would make every
version a pre-release of itself. The leading 0 is what says "beta", so from `0.15.0` on `versionName` has no `-beta`.
