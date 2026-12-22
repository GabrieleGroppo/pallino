# pallino-web

La versione web di [Pallino](https://github.com/GabrieleGroppo/pallino): una PWA installabile e offline-first costruita con **Svelte 5**, **SvelteKit (SPA)** e **SQLite WASM** in un Web Worker.

Per specifiche tecniche, misure e parità con l'app Android vedi [docs/WEB.md](docs/WEB.md). Per il core condiviso Kotlin/JS vedi [docs/CORE-KOTLIN.md](docs/CORE-KOTLIN.md), e per le novità recenti [CHANGELOG.md](CHANGELOG.md).

## Cosa include

- **Tasks** — Aggiunta rapida in linguaggio naturale (`N` o `A`, in italiano e inglese: date, orari, scadenze, priorità, `#tag`, `&progetto`, `@persona`, `~durata`, `;promemoria`, ricorrenze). Viste **List**, **Board** (kanban drag & drop) e **Calendar** (mese e settimana) su desktop; **Timeline** su mobile. Supporto opzionale a **Tidy** (`Ctrl J`) con Gemini o Mistral tramite la propria chiave, salvata solo nel browser.
- **Notes** — Note a pagina intera con editor **Live** (CodeMirror 6), vista Markdown e modalità sola lettura tramite lucchetto. Supporta immagini ridimensionabili con didascalia, anche sotto le voci di un elenco, codice colorato secondo il linguaggio, elenchi numerati e con le lettere, checklist interattive con riordino, task collegate nelle note (`[[ts:...]]`), formule **KaTeX** (inclusa chimica `\ce`), diagrammi **Mermaid** offline, callout modificabili, tabelle, template (`@nome`), menu contestuale di formattazione sul testo, Inbox e progetti di uno spazio come cartelle, filtri salvati, ricerca full-text FTS5 ed export in `.md`, `.pallino`, `.zip` (con le immagini) e PDF.
- **Spazi, Pomodoro e temi** — Organizzazione per spazi colorati (con icone e progetti con icone personalizzabili), timer **Pomodoro** persistente, cestino a 30 giorni, backup/ripristino compatibili con Android, temi (*Pallino*, *Typewriter*, *Dracula*, chiari o scuri) e scelta del font per le note. Premi `?` per tutte le scorciatoie da tastiera.
- **Offline-first & Pallino Cloud** — I dati restano nel browser (OPFS) e funzionano senza rete anche con più schede aperte, con salvataggio sincrono delle bozze alla chiusura della scheda. Con **Pallino Cloud** sincronizzi task, note, immagini, spazi condivisi (link e QR), cronologia delle versioni e chiavi API.
- **Core condiviso con Android** — Add, ricorrenze, abitudini, promemoria e scadenze usano il core Kotlin/JS di Android, caricato insieme al database ([docs/CORE-KOTLIN.md](docs/CORE-KOTLIN.md)).

## Avvio in locale

```bash
npm install
npm run dev
```

Per provare la build di produzione esattamente come la serve `pallino-cloud`:

```bash
npm run build
npm run serve
```

- Aggiungendo `?today=2026-11-04` all'URL puoi fissare la data corrente (utile per demo e test).
- In sviluppo `/v1` viene inoltrato a `localhost:8080`. Per servire la build direttamente da `pallino-cloud`, punta `WEB_DIR` alla cartella `build/`:

```bash
WEB_DIR=/percorso/pallino-web/build REGISTRATION_MODE=open go run ./cmd/api
```

## Verifiche e test

```bash
npm run check        # svelte-check (TypeScript stretto, zero warning)
npm test             # unit test Vitest
npm run build        # check:core + gen:schema + vite build
npm run check:size   # bundle JS iniziale compresso sotto i 200 KB
npm run test:e2e     # Playwright (Chromium e Firefox)
```

Altri comandi utili:
- `npm run check:schema` / `npm run check:core` — verificano che schema Room e artifact Kotlin/JS siano allineati.
- `npm run test:perf` — verifica le soglie di performance di `docs/WEB.md` su 10.000 task e 2.000–3.000 note.
- `npm run test:sync` / `npm run test:cloud` — test del motore di sync e test E2E multi-browser contro un'istanza locale di `pallino-cloud` (`TEST_CLOUD_URL=http://127.0.0.1:8080`).

## Immagine

Il [Dockerfile](Dockerfile) compila la webapp e produce un'immagine minimale BusyBox con gli asset in `/srv/pallino-web` e [deploy/publish.sh](deploy/publish.sh) come entrypoint. Avviata con un volume montato su `/web`, copia la build nel volume ed esce:

```bash
docker build -t pallino-web .
docker run --rm -v pallino-web-build:/web pallino-web
```

L'aggiornamento nel volume è atomico (file scritti con nome temporaneo nascosto e rinominati, con `index.html` per ultimo), quindi `pallino-cloud` serve subito la nuova versione senza riavvii; gli asset immutabili (`_app/immutable`) delle build precedenti restano 30 giorni per le schede già aperte.

A ogni push su `main`, la CI verifica build e test e pubblica l'immagine su GHCR come `ghcr.io/gabrielegroppo/pallino-web:sha-<commit>` e `:main`.

## Struttura

```text
src/lib/
  app/         container dell'app (PallinoApp) e cablaggio Pallino Cloud
  data/        modelli, repository SQLite (worker + schema Room), sync, backup
  logic/       linguaggio task/note, ricorrenze, promemoria, filtri, Markdown, ricerca
  ui/          schermate Svelte 5 e ViewModel (*.svelte.ts)
src/routes/    rotte SvelteKit
schema/room/   schema esportato da Room (Android)
core/          modulo Kotlin/JS condiviso e contratti di test
scripts/       generazione schema/dataset, verifica core e dimensione bundle, server locale
tests/         suite end-to-end Playwright
```

## Licenza

Distribuito sotto licenza **GPL-3.0-or-later** ([LICENSE](LICENSE)), come l'app Android. Font, tavolozza Dracula e Mermaid sono inclusi e serviti localmente senza richieste a terzi (licenze in `static/licenses/` e `static/diagrams/`).
