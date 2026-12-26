<div align="center">

<img src="docs/pallino-icon/svg/icon-rounded.svg" width="112" height="112" alt="The Pallino app icon">

# Pallino

**Tasks and notes for busy lives. Offline first, on Android and on the web.**<br>
Designed and built by [**Gabriele Groppo**](https://github.com/GabrieleGroppo): the apps, the server, the site and what runs them.

[![App](https://img.shields.io/github/v/release/GabrieleGroppo/pallino?filter=v*&label=app&color=CBAE8B)](https://github.com/GabrieleGroppo/pallino/releases/latest)
[![Cloud](https://img.shields.io/github/v/tag/GabrieleGroppo/pallino?filter=cloud-v*&label=cloud&color=CBAE8B)](cloud/CHANGELOG.md)
[![CI](https://github.com/GabrieleGroppo/pallino/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/GabrieleGroppo/pallino/actions/workflows/ci.yml)
[![License: AGPL v3](https://img.shields.io/badge/license-AGPL--3.0--or--later-3B2F25)](LICENSE)

![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Svelte](https://img.shields.io/badge/Svelte%205-PWA-FF3E00?logo=svelte&logoColor=white)
![Go](https://img.shields.io/badge/Go-net%2Fhttp-00ADD8?logo=go&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Neon-4169E1?logo=postgresql&logoColor=white)
![Cloudflare](https://img.shields.io/badge/Cloudflare-DNS%20%26%20HTTPS-F38020?logo=cloudflare&logoColor=white)

[**Open the web app**](https://cloud.pallino.me) · [**Download the APK**](https://github.com/GabrieleGroppo/pallino/releases/latest) · [Website](https://pallino.me) · [User docs](https://pallino.me/docs)

</div>

![Pallino on the web: the tasks of every space by day, and one open beside them](site/assets/screenshots/web-tasks.webp)

<p align="center">
  <img src="docs/preview/1_tasks.png" width="19%" alt="Tasks from every space, by day">
  <img src="docs/preview/2_new_task.png" width="19%" alt="The sheet to write a task: its words become a day, a priority and a duration">
  <img src="docs/preview/3_rambler.png" width="19%" alt="Four tasks said in one go, as cards to check before adding them">
  <img src="docs/preview/4_timeline.png" width="19%" alt="The week, and the day's tasks at their hours">
  <img src="docs/preview/5_notes.png" width="19%" alt="Notes with their checklists, each in its project">
  <br><sub>On Android: tasks, writing one with the +, saying them to Rambler, Timeline, notes</sub>
</p>

## Why

You study, you work, you volunteer, you have a home to run. Pallino keeps each part of life in its own **space**, with
its colour, projects, notes and people, and brings them together when you decide what to do next. I built it for my own
days: university, personal life and the Rotaract club I'm part of, where tasks are shared with other members.

- **One line, plain words.** `Study graphs tomorrow at 18:00 !! #exams ~1h` becomes a task with day, time, priority,
  project and duration, in English or Italian.
- **Or just talk.** On Android, *Rambler* listens to all you have to do and makes a card of each task, to check before
  you add them. "Friday, no, Monday" is Monday.
- **Notes in Markdown**, drawn as you write, with checklists, images, linked tasks and their history.
- **Shared spaces**: invite people with a link or a QR code, and give them tasks.
- **Yours.** It works without an account and without a network, exports to plain files, and the server is here to
  self-host.
- **Open to your tools**: API keys limited space by space, and an MCP server for AI assistants.

## How it is built

```mermaid
flowchart LR
  core["<b>core/</b><br/>Kotlin Multiplatform<br/>the rules both apps share"]
  android["<b>android/</b><br/>Kotlin · Compose · Room"]
  web["<b>web/</b><br/>Svelte 5 PWA<br/>SQLite WASM in a worker"]
  cf{{"Cloudflare<br/>DNS · HTTPS"}}
  subgraph host["Docker host, deployed by doco-cd"]
    api["<b>cloud/</b><br/>Go: API, sync, MCP<br/>and the web app"]
  end
  neon[("Neon<br/>PostgreSQL")]
  resend["Resend<br/>email"]
  core -. JVM .-> android
  core -. JavaScript .-> web
  android <--> cf
  web <--> cf
  cf <--> api
  api --> neon
  api --> resend
```

| Part | Stack | Worth a look |
|---|---|---|
| [`android/`](docs/MVVM.md) | Kotlin, Jetpack Compose, Room, WorkManager, coroutines | Everything lives on the phone and syncs when it can; reminders with the app closed; AI only with your own key; a `foss` flavor without Google services |
| [`web/`](web/README.md) | Svelte 5, SvelteKit, TypeScript, CodeMirror 6, SQLite WASM on OPFS | A real database in the browser, installable and offline, with a budget for the first load that CI enforces |
| [`core/`](core/README.md) | Kotlin Multiplatform (JVM and JavaScript) | The natural-language parser, recurrences and reminders, written once and tested by both apps on the same cases |
| [`cloud/`](cloud/README.md) | Go, `net/http`, explicit SQL with `pgx`, PostgreSQL | Two direct dependencies and no framework; incremental sync where the last change wins and the text that loses stays as a version; live updates over SSE |
| [`site/`](site/README.md) | HTML, CSS, JavaScript | No build, no trackers, two languages |

## Where it runs

| What | Where |
|---|---|
| [cloud.pallino.me](https://cloud.pallino.me): the API and the web app, from one origin | A Docker server behind **Cloudflare**, which carries DNS and HTTPS |
| Database | PostgreSQL on **[Neon](https://neon.tech)**: pooled connections for the API, a direct one for migrations and `LISTEN/NOTIFY` |
| Email, to reset a password | **[Resend](https://resend.com)**, over plain SMTP, so any other provider works |
| Images | GitHub Container Registry: server and web app of a release, built from the same commit |
| [pallino.me](https://pallino.me) | GitHub Pages, behind Cloudflare |

**A release deploys itself.** GitHub Actions tests only the parts that changed, on a real PostgreSQL and in two browsers,
then starts the production stack and publishes the images it tried. On the server,
[doco-cd](https://github.com/kimdre/doco-cd) watches `main`, runs the migrations and starts the new API once they succeed.
The deploy needs no way into the machine, and GitHub holds none of its secrets. The work follows GitFlow and SemVer: the
app comes out as `vX.Y.Z`, the server with the web app as `cloud-vX.Y.Z`.

## Try it

**On Android** (8.0 or later), install the APK of the
[latest release](https://github.com/GabrieleGroppo/pallino/releases/latest): a short tour shows the way around, and each version
installs over the previous one and keeps your data. **On the web**, open [cloud.pallino.me](https://cloud.pallino.me). To
see it full, import the demo, [`pallino-demo.json`](android/demo/pallino-demo.json).

**From source**, each folder builds by itself:

```bash
./gradlew assembleFossRelease                                        # the app: JDK 25 and the Android SDK
(cd web && npm install && npm run dev)                               # the web app: Node.js 22 and JDK 25
(cd cloud && cp .env.example .env && docker compose up --build -d)   # the server, with a PostgreSQL of its own
```

To host it yourself, start from [cloud/README.md](cloud/README.md) and [DEPLOY.md](cloud/docs/DEPLOY.md).

## Documentation

The [user docs](https://pallino.me/docs) are in English and Italian, the project's in Italian.

- **Using it**: [every feature, screen by screen](docs/FEATURES.md) · [what you can write in notes](docs/MARKDOWN.md)
- **Building it**: [repository, branches, releases and CI](docs/DEVELOPMENT.md) · [Android architecture](docs/MVVM.md) ·
  [server architecture](cloud/docs/architecture.md) · [web](web/docs/WEB.md)
- **Talking to it**: [API](cloud/docs/API.md) · [sync](docs/SYNC.md)
- **What changed**: [app](android/CHANGELOG.md) · [server](cloud/CHANGELOG.md) · [web](web/CHANGELOG.md)
- **What's next**: [app](docs/BACKLOG.md) · [server](cloud/docs/BACKLOG.md)

Bug reports, ideas and pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md), and
[SECURITY.md](SECURITY.md) to report a vulnerability.

## Author and license

**Gabriele Groppo** · [GitHub](https://github.com/GabrieleGroppo) · [pallino.me](https://pallino.me)

Pallino is in beta (`0.x`) and is free software under the **GNU AGPL v3.0 or later** ([LICENSE](LICENSE)). An
[additional permission](LICENSE-EXCEPTION.md) covers the Google libraries of the `play` flavor; the `foss` one has none.
The name "Pallino" and its logo are not covered by the license: a modified version needs its own. Bundled libraries,
fonts and palettes keep their own compatible licenses.
