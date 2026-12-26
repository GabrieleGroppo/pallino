<div align="center">

<img src="docs/pallino-icon/svg/icon-rounded.svg" width="128" height="128" alt="The Pallino app icon">

# Pallino

**Tasks and notes for busy lives. Offline first, on Android.**<br>
Made for students and workers who juggle many things at once: classes, a job, a club, a family.

[![Release](https://img.shields.io/github/v/release/GabrieleGroppo/pallino?label=release&color=CBAE8B)](https://github.com/GabrieleGroppo/pallino/releases/latest)
[![Build](https://github.com/GabrieleGroppo/pallino/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/GabrieleGroppo/pallino/actions/workflows/build-apk.yml)
[![License: AGPL v3](https://img.shields.io/badge/license-AGPL--3.0--or--later-3B2F25)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#install-on-android)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](docs/MVVM.md)
[![Website](https://img.shields.io/badge/web-pallino.me-CBAE8B)](https://pallino.me)

[**Website**](https://pallino.me) · [**Docs**](https://pallino.me/docs) · [**Download the APK**](https://github.com/GabrieleGroppo/pallino/releases/latest) · [Full guide](docs/FEATURES.md) · [Contributing](CONTRIBUTING.md)

</div>

---

## Why Pallino

Life is rarely one thing. You study, you work, you volunteer, you have a home to run, and each part comes with its own
deadlines, people and ideas. Pallino keeps them apart in **spaces**, each with its colour, its projects and its
notes, and brings them together when you need to decide what to do next.

I built it for my own days: university, personal life and the **Rotaract** club I'm part of, where tasks are shared
with other members. That is why the sample data has a Rotaract space, with a charity dinner to organise.

Pallino is a native Android app (Kotlin and Jetpack Compose). It is **offline first**: everything lives in a database
on the phone and works without an account. **Pallino Cloud**, optional, syncs spaces, projects, notes and tasks across
devices and people, on our server or on your own. It is in beta (`0.x` versions).

> [!NOTE]
> The self-hostable Pallino Cloud server will be released as open source in the coming weeks.

| One line | Tasks | Timeline | Notes |
|---|---|---|---|
| ![The line at the bottom reads day, time, priority and project as you type](docs/preview/1_line.png) | ![Tasks from every space, by day](docs/preview/2_tasks.png) | ![The week and the day's tasks at their hours](docs/preview/3_timeline.png) | ![Notes, the last written first](docs/preview/4_notes.png) |
| **A note** | **Filters** | **Spaces** | **A task** |
| ![A note with a checklist, in its project](docs/preview/5_note.png) | ![Filters from the bottom, with one kept under a name](docs/preview/6_filters.png) | ![The spaces, over the button beside the line](docs/preview/7_spaces.png) | ![A task open: the line it could be written in, with its day, person and priority a tap away](docs/preview/8_task.png) |

Pallino 0.31.0, light **Pallino** theme, with made-up data, as the app's own tests draw it. To try it with some data,
import [`android/demo/pallino-demo.json`](android/demo/pallino-demo.json).

## What it does

- **One line**: write as you speak, in English or Italian. `Study graphs tomorrow at 18:00 !! #exams ~1h` becomes a task
  with day, time, priority, project and duration, or tap them on the sheet behind the +. The same line finds what is
  already there, and opens a project or a space.
- **By voice**: say all you have to do in one go, and look at the tasks found before they are added.
- **Tasks**: every space in one list, by day, project, priority or person, with subtasks, recurrences, deadlines, reminders
  and people to assign them to.
- **Timeline**, a swipe to the right: the day and the week, alongside the phone's calendars.
- **Notes**, a swipe to the left: plain Markdown drawn as you write it, checklists, images and linked tasks.
- **Focus**, the list pulled down for long: only what can't wait, following each space's prompt, with *Review today*.
- **Shared spaces**: invite people to a space with a link or a QR code, and assign them tasks.
- **Optional AI**: finds the tasks in a note, a photo or what you say, with your own API key. Without it, simple
  rules read your notes on the phone.
- **Themes**: Pallino, Typewriter, Material You and Dracula, light and dark.
- **Your data stays yours**: automatic backups and export to `.json`, `.md` and `.pallino`.

The full guide, feature by feature, is in [docs/FEATURES.md](docs/FEATURES.md) (in Italian).

## Install on Android

Pallino needs **Android 8.0** or later; Material You needs Android 12.

1. **Download the APK** from the latest [Release](https://github.com/GabrieleGroppo/pallino/releases/latest):
   `pallino-<version>-build<N>.apk`.
2. **Open it on your phone.** The first time, Android asks to allow installs from that source (your browser or Files
   app): allow it and go back.
3. **On first launch** choose *Offline* (no account, everything on the phone) or *Pallino Cloud*. To try it with some
   data, *Restore a backup or the demo* imports `pallino-demo.json`, attached to every Release.

Each new version installs over the previous one and keeps your data. Debug builds (Android Studio) have a different
signature: switching between them requires uninstalling, so export a backup first (Profile → *Export backup*).

## Build from source

You need JDK 25 and the Android SDK:

```bash
./gradlew assembleFossRelease   # without Google services: android/app/build/outputs/apk/foss/release/
./gradlew assemblePlayRelease   # with push notifications (Firebase) and text from photos (ML Kit)
```

Without the release key the APK is signed with the debug key. Builds, tests, releases and CI are described in
[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

Pallino Web is in [`web/`](web/README.md) (in Italian): a PWA in Svelte that shares with the Android app the rules
written in Kotlin in [`core/`](core/README.md).

## Documentation

- [pallino.me/docs](https://pallino.me/docs): the basics, on the website.

The project docs are in Italian:

- [FEATURES.md](docs/FEATURES.md): every feature, screen by screen. [POOL.md](docs/POOL.md): how the list, the line
  and the pages beside them work.
- [DEVELOPMENT.md](docs/DEVELOPMENT.md): building, testing, branches, versions, releases, CI and signing.
- [MVVM.md](docs/MVVM.md): architecture and database. [SYNC.md](docs/SYNC.md): Pallino Cloud and self-hosting.
- [MARKDOWN.md](docs/MARKDOWN.md): what you can write in notes. [FORMULAS.md](docs/FORMULAS.md) and
  [DIAGRAMS.md](docs/DIAGRAMS.md): what only the web draws. [AI.md](docs/AI.md): why the AI is only in the cloud.
- [BETA.md](docs/BETA.md), [BACKLOG.md](docs/BACKLOG.md), [BUGS.md](docs/BUGS.md),
  [PLAY-STORE.md](docs/PLAY-STORE.md): what is still missing.
- [CHANGELOG.md](CHANGELOG.md): what each version brings. The icon is in [pallino-icon](docs/pallino-icon/README.md).

## Contributing

Bug reports, ideas and pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). To report a vulnerability,
see [SECURITY.md](SECURITY.md).

## License

Pallino is free software under the **GNU Affero General Public License v3.0 or later** (`AGPL-3.0-or-later`, see
[LICENSE](LICENSE)). The `play` flavor uses Firebase Cloud Messaging, ML Kit and Google Play services, which are not
free software: the additional permission under section 7 in [LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md) allows
distributing it anyway; the `foss` flavor doesn't use them. The name "Pallino" and its logo are not covered by the
license: a modified version must be distributed under another name and icon. The bundled libraries, fonts and
palettes have their own compatible licenses (MIT, Apache 2.0, SIL OFL).
