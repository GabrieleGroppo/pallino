# Working preferences

- For changes to app behaviour or UI, also test the relevant flow on an Android emulator whenever
  one is available. Read `.claude/skills/test-devices/SKILL.md` for the project's device workflow.
  Use only one emulator per change: the user's preferred Pixel 10 (AVD `Pixel_10`). Do not repeat routine checks on
  other emulators or on the Pixel 7; use the phone only when the user requests installation or diagnosis.
  If the preferred emulator is unavailable, verify the actual AVD name/profile and report the mismatch.
  Install the current build, exercise the changed flow,
  and inspect screenshots and crashes. Automated unit/Compose tests supplement this device check.
  Report which device/build was tested and any test data left behind; if device testing is blocked,
  explain what prevented it rather than claiming it passed.

# One repository, two apps

- `app/` is Pallino for Android, `web/` is Pallino Web (Svelte), `core/` is the Kotlin both are built with: the web
  gets it compiled to JavaScript (`npm run core`, run by itself by the other commands). Pallino Cloud, the server, has
  its own repository. A rule both apps need goes in `core/`, once, with its cases in `core/contracts`.
- A change in `core/` is checked on both sides before it merges: `scripts/check.sh` and, in `web/`, `npm run check`,
  `npm test`, `npm run build` and `npm run check:size`. A new Room schema is copied in `web/schema/room` too.

# Branches and versions

- Pallino follows GitFlow, not trunk-based development: `main` holds releases only, `dev` integrates, and every change
  goes on `feature/*` from `dev` with its lines in `CHANGELOG.md` under `[Unreleased]`; releases and hotfixes go
  through `scripts/release.sh`. Before starting a change, creating or merging a branch, or preparing a release or
  hotfix, read `.claude/skills/gitflow/SKILL.md`.
- Versions follow Semantic Versioning. Before choosing, bumping or tagging a version, or when a change touches the
  database, a file format, the sync protocol or the Add syntax, read `.claude/skills/semver/SKILL.md`.

# Architecture and data compatibility

- The next Room release may intentionally break compatibility with the legacy SQLite database: no in-place
  migration. It uses a new database file and imports the legacy `pallino.db` once, from a copy, verifying the
  transfer; the legacy file is kept until the user confirms. Never use a destructive fallback or delete user
  data without a verified recoverable copy. Existing `.pallino` files and older backups must remain importable.
  See `docs/MVVM.md` for the importer and the distinction between note files and complete data transfer.
- Keep persistence behind domain-specific repository interfaces. ViewModels and application logic use
  plain application models, observable flows and main-safe operations; Room entities, DAOs and remote
  API types stay inside data implementations. Adding cloud data sources must preserve existing feature
  contracts wherever their behavior is unchanged.
- Organize migrated code by layer, then domain (for example `ui/notes`, `logic/notes`, `data/notes`).
- Before creating or changing Kotlin classes, interfaces, models, ViewModels, repositories, use cases,
  Room entities/DAOs or import/export formats, read `.claude/skills/architecture/SKILL.md` and the
  reference it points to.
