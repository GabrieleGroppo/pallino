# Working rules

- The rules for writing code, tests and docs are in `docs/IMPLEMENTING.md` ("Regole di lavoro"); which file does
  what is in `docs/architecture.md`.

# Branches and versions

- Pallino Cloud follows GitFlow, not trunk-based development: `main` holds releases only, `dev` integrates, and every
  change goes on `feature/*` from `dev` with its lines in `CHANGELOG.md` under `[Unreleased]`; releases and hotfixes
  go through `scripts/release.sh`. Before starting a change, creating or merging a branch, or preparing a release or
  hotfix, read `.claude/skills/gitflow/SKILL.md`.
- Versions follow Semantic Versioning. Before choosing, bumping or tagging a version, or when a change touches a
  migration, a route or its JSON, the sync protocol or the capabilities, an environment variable or a command, read
  `.claude/skills/semver/SKILL.md`.
