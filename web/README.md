# Pallino Web

La versione web di [Pallino](../README.md): una PWA installabile e offline-first costruita con **Svelte 5**, **SvelteKit (SPA)** e **SQLite WASM** in un Web Worker.

Per specifiche tecniche, misure e parità con l'app Android vedi [docs/WEB.md](docs/WEB.md). Per il core condiviso Kotlin/JS vedi [docs/CORE-KOTLIN.md](docs/CORE-KOTLIN.md), e per le novità recenti [CHANGELOG.md](CHANGELOG.md).

## Cosa include

- **Due posti, Tasks e Notes** — Il disegno è quello dell'app Android, disposto per il computer: una barra laterale con gli spazi, il percorso in alto, la ricerca (`/` o `Ctrl K`) e **Add** (`N`). Sul telefono una barra in basso, senza gesture.
- **Tasks** — Aggiunta in linguaggio naturale, in italiano e inglese: date, orari, scadenze, priorità (`!`, `!!`, `!!!`), `#progetto`, `@persona`, `~durata`, promemoria, ricorrenze. Divise per giorno, progetto, priorità o persona, in **lista** o, su desktop, in **board** (kanban drag & drop, anche per stato). Sottotask, abitudini, promemoria sul computer.
- **Notes** — Note a pagina intera, con il Markdown disegnato mentre si scrive (CodeMirror 6): titoli, grassetto, corsivo, codice, citazioni, elenchi, to-do, link e immagini ridimensionabili con didascalia. `/` mette un blocco, `[[ts:...]]` è una task nel testo, il lucchetto la rende di sola lettura. Tabelle, formule, diagrammi e callout restano nel testo come sono scritti. Ricerca full-text FTS5 ed export in `.md`, `.pallino`, `.zip` (con le immagini) e PDF. La versione con il Markdown ricco è al tag `markino-base`, da cui parte **Markino**.
- **Spazi e temi** — Organizzazione per spazi con colore e forma e per progetti con icona, cestino a 30 giorni, backup/ripristino compatibili con Android, temi (*Pallino*, *Typewriter*, *Dracula*, chiari o scuri) e scelta del font per le note. Premi `?` per tutte le scorciatoie da tastiera.
- **Offline-first & Pallino Cloud** — I dati restano nel browser (OPFS) e funzionano senza rete anche con più schede aperte, con salvataggio sincrono delle bozze alla chiusura della scheda. Con **Pallino Cloud** sincronizzi task, note, immagini, spazi condivisi (link e QR), ai quali ognuno dà il colore e la forma che vuole, cronologia delle versioni e chiavi API.
- **Core condiviso con Android** — Add, ricorrenze, abitudini, promemoria e scadenze usano il core Kotlin di Android ([`core/`](../core/README.md)), compilato in JavaScript e caricato insieme al database ([docs/CORE-KOTLIN.md](docs/CORE-KOTLIN.md)).

## Avvio in locale

Servono Node.js 22 e un JDK 25 (basta quello di Android Studio), che compila il core condiviso da `../core`; l'SDK Android non serve. I comandi si danno da questa cartella.

```bash
npm install
npm run dev
```

Per provare la build di produzione esattamente come la serve Pallino Cloud:

```bash
npm run build
npm run serve
```

- Aggiungendo `?today=2026-11-04` all'URL puoi fissare la data corrente (utile per demo e test).
- In sviluppo `/v1` viene inoltrato a `localhost:8080`. Per servire la build direttamente dal server ([`cloud/`](../cloud/README.md)), da quella cartella:

```bash
WEB_DIR=../web/build REGISTRATION_MODE=open go run ./cmd/api
```

## Verifiche e test

```bash
npm run check        # svelte-check (TypeScript stretto, zero warning)
npm test             # unit test Vitest
npm run build        # core + gen:schema + vite build
npm run check:size   # bundle JS iniziale compresso sotto i 200 KB
npm run test:e2e     # Playwright (Chromium e Firefox)
```

Altri comandi utili:
- `npm run core` — compila il core condiviso; lo fanno già `dev`, `check`, `test` e `build`. Con `PALLINO_CORE_READY=1` usano quello già compilato in `../core/build/web`.
- `npm run check:schema` — verifica che il file generato corrisponda allo schema Room in `schema/room/`.
- `npm run test:perf` — verifica le soglie di performance di `docs/WEB.md` su 10.000 task e 2.000–3.000 note.
- `npm run test:sync` / `npm run test:cloud` — test del motore di sync e test E2E multi-browser contro un'istanza locale del server (`cloud/`, `TEST_CLOUD_URL=http://127.0.0.1:8080`).

## Immagine

Il [Dockerfile](Dockerfile) compila la webapp e produce un'immagine minimale BusyBox con gli asset in `/srv/pallino-web` e [deploy/publish.sh](deploy/publish.sh) come entrypoint. Avviata con un volume montato su `/web`, copia la build nel volume ed esce:

```bash
npm run core
docker build --build-context core=../core/build/web -t pallino-web .
docker run --rm -v pallino-web-build:/web pallino-web
```

L'aggiornamento nel volume è atomico (file scritti con nome temporaneo nascosto e rinominati, con `index.html` per ultimo), quindi il server serve subito la nuova versione senza riavvii; gli asset immutabili (`_app/immutable`) delle build precedenti restano 30 giorni per le schede già aperte.

Quando cambia il web, il core o il server, la CI ([web.yml](../.github/workflows/web.yml)) verifica build, test nei due browser e sync con il server dello stesso commit. Il web non ha una versione sua: esce con il server, e la release `cloud-vX.Y.Z` pubblica su GHCR l'immagine provata come `ghcr.io/gabrielegroppo/pallino/web:X.Y.Z`. In produzione va quella ([DEPLOY.md](../cloud/docs/DEPLOY.md)).

## Struttura

```text
src/lib/
  app/         container dell'app (PallinoApp) e cablaggio Pallino Cloud
  data/        modelli, repository SQLite (worker + schema Room), sync, backup
  logic/       linguaggio task/note, ricorrenze, promemoria, filtri, Markdown, ricerca
  ui/          schermate Svelte 5 e ViewModel (*.svelte.ts)
src/routes/    rotte SvelteKit
schema/room/   schema esportato da Room (Android)
scripts/       generazione schema/dataset, compilazione del core, dimensione bundle, server locale
tests/         suite end-to-end Playwright
```

## Licenza

Distribuito sotto licenza **AGPL-3.0-or-later** ([LICENSE](../LICENSE)), come l'app Android. Font e tavolozza Dracula sono inclusi e serviti localmente senza richieste a terzi (licenze in `static/licenses/`).
