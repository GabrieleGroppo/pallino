# Contributing to Pallino

Thanks for your interest! Pallino is a personal project in beta (`0.x` versions): bug reports, ideas and pull requests
are welcome. Issues and pull requests can be in English or Italian.

## Reporting a bug or suggesting an idea

- First search the [issues](../../issues) to see if it's already there.
- For a bug, give the Pallino version (Profile), your phone and Android version, the steps to reproduce it, what you
  expected and what happened. A screenshot helps a lot.
- Don't paste personal data, private notes, tokens or passwords into issues.
- A vulnerability doesn't go in a public issue: follow [SECURITY.md](SECURITY.md).

## Building

You need JDK 25 and the Android SDK. The `foss` flavor uses no Google services and needs no configuration:

```bash
./gradlew assembleFossDebug
scripts/check.sh   # tests and lint, which must pass before every pull request
```

Everything else (flavors, signing, emulators, CI) is in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) (in Italian).

## A pull request

The project follows **GitFlow**: `main` holds released versions only, and work goes into `dev`.

1. Fork the repository and create a `feature/<what-it-does>` branch from `dev`, in kebab-case
   (e.g. `feature/note-history`).
2. One change per pull request, small when possible. For big changes, open an issue first to discuss it.
3. Follow the architecture described in [docs/MVVM.md](docs/MVVM.md) and in the
   [`architecture`](.claude/skills/architecture/SKILL.md) skill: code organised by layer, then by domain
   (`ui/notes`, `logic/notes`, `data/notes`), with persistence behind repository interfaces.
4. Add or update tests for the logic you change.
5. If users will notice the change, add a line to [CHANGELOG.md](CHANGELOG.md) under `[Unreleased]`, in the right
   section (Added, Changed, Fixed, ...). Tests, docs and refactors get no line.
6. Changes to the database, the `.pallino` and backup formats, the sync protocol or the Add syntax must stay
   compatible with existing data: see the [`semver`](.claude/skills/semver/SKILL.md) skill.
7. Open the pull request against `dev`, and explain what changes and how you tested it (with a screenshot if it
   touches the UI).

## License

By contributing, you agree that your code is distributed under the project's license, the
**GNU AGPL v3.0 or later** ([LICENSE](LICENSE)), with the additional permission in
[LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md). The name "Pallino" and its logo are not covered by the license.
