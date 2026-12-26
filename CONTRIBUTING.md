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

Each folder builds by itself, so you only need the tools of the one you change:

| Folder | What it is | You need | Before a pull request |
|---|---|---|---|
| `android/` | the Android app | JDK 25, Android SDK | `scripts/check.sh` |
| `core/` | the Kotlin rules both apps share | JDK 25, Node.js 22 | the checks of `android/` and of `web/` |
| `web/` | Pallino Web | Node.js 22, JDK 25 | in `web/`: `npm run check`, `npm test`, `npm run build`, `npm run check:size` |
| `cloud/` | the server | Go 1.27, Docker | in `cloud/`: `gofmt -l .`, `go vet ./...`, `go test -race ./...` on a PostgreSQL ([TESTS.md](cloud/docs/TESTS.md)) |
| `site/` | [pallino.me](https://pallino.me) | a browser | the same change in English and Italian |

The app's `foss` flavor uses no Google services and needs no configuration: `./gradlew assembleFossDebug`. Everything
else (flavors, signing, emulators, CI) is in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) (in Italian).

## A pull request

The project follows **GitFlow**: `main` holds released versions only, and work goes into `dev`.

1. Fork the repository and create a `feature/<what-it-does>` branch from `dev`, in kebab-case
   (e.g. `feature/note-history`).
2. One change per pull request, small when possible. For big changes, open an issue first to discuss it.
3. In the app, follow the architecture described in [docs/MVVM.md](docs/MVVM.md) and in the
   [`architecture`](.claude/skills/architecture/SKILL.md) skill: code organised by layer, then by domain
   (`ui/notes`, `logic/notes`, `data/notes`), with persistence behind repository interfaces. In the server, the rules are
   in [cloud/docs/IMPLEMENTING.md](cloud/docs/IMPLEMENTING.md).
4. Add or update tests for the logic you change.
5. If users will notice the change, add a line under `[Unreleased]`, in the right section (Added, Changed, Fixed, ...), to the
   changelog of the part you changed: [android](android/CHANGELOG.md), [cloud](cloud/CHANGELOG.md) or [web](web/CHANGELOG.md). Tests, docs and refactors get no line.
6. Changes to a database, the `.pallino` and backup formats, the API, the sync protocol or the Add syntax must stay
   compatible with existing data: see the [`semver`](.claude/skills/semver/SKILL.md) skill.
7. Open the pull request against `dev`, and explain what changes and how you tested it (with a screenshot if it
   touches the UI).

## License

By contributing, you agree that your code is distributed under the project's license, the
**GNU AGPL v3.0 or later** ([LICENSE](LICENSE)), with the additional permission in
[LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md). The name "Pallino" and its logo are not covered by the license.
