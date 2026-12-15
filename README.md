<div align="center">

<img src="pallino-icon/svg/icon-rounded.svg" width="128" height="128" alt="L'icona di Pallino">

# Pallino

**Note e task, offline first, per Android.**<br>
Markdown, task divise in spazi, Focus e sync facoltativa su un server tuo.

[![Release](https://img.shields.io/github/v/release/GabrieleGroppo/pallino?label=release&color=CBAE8B)](https://github.com/GabrieleGroppo/pallino/releases/latest)
[![Build](https://github.com/GabrieleGroppo/pallino/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/GabrieleGroppo/pallino/actions/workflows/build-apk.yml)
[![License: AGPL v3](https://img.shields.io/badge/license-AGPL--3.0--or--later-3B2F25)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#installare-pallino-su-android)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](docs/MVVM.md)
[![Website](https://img.shields.io/badge/web-pallino.me-CBAE8B)](https://pallino.me)

[**Sito**](https://pallino.me) · [**Documentazione**](https://pallino.me/docs) · [**Scarica l'APK**](https://github.com/GabrieleGroppo/pallino/releases/latest) · [Guida completa](docs/FEATURES.md) · [Contribuire](CONTRIBUTING.md)

</div>

---

Pallino è un'app Android, nativa (Kotlin e Jetpack Compose), per task e note divisi in spazi: Università, Personale,
un'associazione. È **offline first**: tutto sta in un database sul telefono e funziona senza account. **Pallino
Cloud**, facoltativo, sincronizza spazi, progetti, note e task tra dispositivi e persone, anche su un server proprio.
È in beta (versioni `0.x`).

> [!NOTE]
> Il server self-hostable di Pallino Cloud sarà rilasciato open source nelle prossime settimane.

| Add | Tasks | Focus | Timeline |
|---|---|---|---|
| ![Add riconosce giorno, ora, priorità, tag, progetto e durata mentre scrivi](docs/preview/1_add.png) | ![Le task di tutti gli spazi, per giorno, con le sottotask](docs/preview/2_tasks.png) | ![Focus mette in ordine le task e dice perché](docs/preview/3_focus.png) | ![La settimana e le task della giornata](docs/preview/4_timeline.png) |
| **Notes** | **Una nota** | **Spazi e progetti** | **Temi** |
| ![Le note in griglia, con le fissate in cima](docs/preview/5_notes.png) | ![Una nota con checklist e testo formattato](docs/preview/6_note.png) | ![Il menù laterale con spazi e progetti](docs/preview/7_menu.png) | ![La scelta del tema e del font in Profilo](docs/preview/8_themes.png) |

Pallino 0.27.0 sull'emulatore Pixel 10a (Android 17), tema **Material You** chiaro, con i dati d'esempio di
[`demo/pallino-demo.json`](demo/pallino-demo.json).

## Cosa fa

- **Add**: si scrive come si parla, in italiano o in inglese: `Ripassare grafi domani alle 18 !! #exam &Exams ~1h`
  diventa una task con giorno, ora, priorità, tag, progetto e durata. Anche note, liste e bookmark.
- **Tasks**: per giorno, con sottotask, ricorrenze, scadenze, promemoria, persone a cui assegnarle, filtri e swipe.
- **Focus**: le task in ordine di importanza, secondo il prompt di ogni spazio, con *Review today* e un Pomodoro.
- **Timeline**: la giornata e la settimana, insieme ai calendari del telefono.
- **Notes**: Markdown con anteprima dal vivo, checklist, formule, diagrammi, immagini, template, archivio e cestino.
- **AI facoltativa**: estrae le task da una nota o da una foto, con un modello sul telefono o con la propria chiave.
- **Temi**: Pallino, Typewriter, Material You, Fireworks e Dracula, chiari e scuri.
- **I dati restano tuoi**: backup automatico ed export in `.json`, `.md` e `.pallino`.

La guida completa, funzione per funzione, è in [docs/FEATURES.md](docs/FEATURES.md).

## Installare Pallino su Android

Serve **Android 8.0** o successivo; Material You richiede Android 12.

1. **Scarica l'APK** dall'ultima [Release](../../releases/latest) del repository: `pallino-<versione>-build<N>.apk`.
   In alternativa si può chiedere un invito a **Firebase App Distribution**: arriva per email, e l'app *Firebase App
   Tester* installa e aggiorna Pallino.
2. **Aprilo dal telefono.** La prima volta Android chiede di consentire l'installazione da quella fonte (il browser o
   l'app File): consentila e torna indietro.
3. **Al primo avvio** scegli *Offline* (nessun account, tutto sul telefono) oppure *Pallino Cloud*. Per provarlo con
   dei dati, *Restore a backup or the demo* importa `pallino-demo.json`, allegato a ogni Release.

Ogni nuova versione si installa sopra la precedente e tiene i dati. Le build di debug (Android Studio) hanno un'altra
firma: per passare da una all'altra bisogna disinstallare, quindi prima esporta un backup (Profilo → *Export backup*).

Per compilarlo da sé servono il JDK 25 e l'Android SDK:

```bash
./gradlew assembleFossRelease   # senza i servizi Google: app/build/outputs/apk/foss/release/
./gradlew assemblePlayRelease   # con notifiche push (Firebase) e testo dalle foto (ML Kit)
```

Senza la chiave di release l'APK è firmato con quella di debug. Build, test, release e CI sono in
[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

## Documentazione

- [pallino.me/docs](https://pallino.me/docs): la documentazione di base, sul sito.
- [FEATURES.md](docs/FEATURES.md): tutte le funzioni, schermata per schermata.
- [DEVELOPMENT.md](docs/DEVELOPMENT.md): compilare, provare, branch, versioni, release, CI e firma.
- [MVVM.md](docs/MVVM.md): l'architettura e il database. [SYNC.md](docs/SYNC.md): Pallino Cloud e il server proprio.
- [MARKDOWN.md](docs/MARKDOWN.md), [FORMULAS.md](docs/FORMULAS.md), [DIAGRAMS.md](docs/DIAGRAMS.md),
  [LOCAL_AI.md](docs/LOCAL_AI.md): cosa si scrive nelle note e l'AI sul telefono.
- [BETA.md](docs/BETA.md), [BACKLOG.md](docs/BACKLOG.md), [BUGS.md](docs/BUGS.md),
  [PLAY-STORE.md](docs/PLAY-STORE.md): cosa manca.
- [CONTRIBUTING.md](CONTRIBUTING.md): come contribuire. [SECURITY.md](SECURITY.md): come segnalare una vulnerabilità.
- [CHANGELOG.md](CHANGELOG.md): cosa porta ogni versione. L'icona è in [pallino-icon](pallino-icon/README.md).

## Licenza

Pallino è software libero sotto **GNU Affero General Public License v3.0 o successiva** (`AGPL-3.0-or-later`, file
`LICENSE`). Il flavor `play` usa Firebase Cloud Messaging, ML Kit e Google Play services, che non sono liberi: il
permesso aggiuntivo della sezione 7 in `LICENSE-EXCEPTION.md` consente di distribuirlo comunque; il flavor `foss` non li
usa. Il nome "Pallino" e il logo non sono coperti dalla licenza: una versione modificata va distribuita con un altro
nome e un'altra icona. Le librerie, i font e le palette inclusi hanno le loro licenze (MIT, Apache 2.0, SIL OFL),
compatibili.
