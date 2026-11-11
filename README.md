# pallino-web

Pallino sul computer: una **PWA installabile**, offline-first come l'app Android, fatta con Svelte 5 + SvelteKit in
modalità SPA e SQLite in un Web Worker. Il telefono resta l'app Android
([GabrieleGroppo/pallino](https://github.com/GabrieleGroppo/pallino)); questo repository è la cartella `web/` del piano
della versione web (`docs/WEB.md`), in un repository suo.

Stato, misure, differenze dal piano e dall'app Android (sessione di test dell'8 novembre): [docs/WEB.md](docs/WEB.md).

## Cosa c'è

- **Tasks**: lista per giorno come sul telefono (Inbox senza data, poi Overdue, Today, Tomorrow…), virtualizzata;
  campo in cima che legge il linguaggio dell'Add (`domani alle 17 !!! #docs &progetto @luca ~1h ;stasera ogni lunedì`,
  in inglese e in italiano) con i chip di quello che ha capito e i suggerimenti dopo `&` e `@`; filtri Today, Next 7
  days, Assigned to me e Filters (progetto, priorità, persona, stato, completate); pagina della task **di lato** o **al
  centro**, con sottotask, In progress, Tomorrow; editor con tutti i campi (giorno, ora, scadenza, promemoria,
  ripetizione, durata, persona, luogo, tag, nota, task genitore); completamento delle abitudini alla data seguente;
  Undo.
- **Notes, Lists, Bookmarks**: schede come nel design (Pinned e Others), filtri Pinned, With unchecked items,
  Archived, tag e checklist; la **nota** centrata, espansa, a schermo intero o **due note affiancate** con la maniglia
  per ridimensionarle; anteprima Markdown costruita come nodi DOM (mai HTML dal testo); **formule** `$…$` e `$$…$$`
  disegnate con KaTeX come sul telefono (caricato alla prima formula): come la libreria dell'app, anche una formula
  scritta a metà o con un comando sconosciuto si disegna, mai come errore; chimica con `\ce`; to-do
  spuntabili; **callout** (`> [!TIP] Titolo`, `[!WARNING]-` chiuso) col colore e l'icona del loro tipo, come sul
  telefono; editor **CodeMirror 6** caricato a richiesta (senza titoli Setext, come l'app; con delle parole
  selezionate `*`, `_`, `=`, `~`, `` ` ``, `$`, `[`, `(` le mettono tra i loro segni: `**` per il grassetto, `=` fa
  `==evidenziato==`, anche nei campi di Add); archivio, cestino, esporta
  `.md` / `.pallino` e **PDF** (menu ⋯ o `Ctrl P`: la nota come pagina HTML a sé, poi la stampa del browser, "Salva
  come PDF" in Chrome).
- **Spazi e progetti** nella barra laterale, con i conteggi; nuovo spazio; persone, progetti, luoghi noti nel Profilo.
- **Add** (`N`): task, nota, lista o bookmark, nello spazio scelto; quello che è scritto resta finché non lo salvi
  (anche chiudendo Add o ricaricando), **Clear** lo svuota. **Search** (`Ctrl K` o `/`): task e note, anche
  "due this week", "assigned to me", il nome di uno spazio; sotto ogni nota trovata, la riga dove compare la parola.
  Le note si cercano in un indice FTS5 (trigrammi: una parola si trova anche dentro un'altra, come sul telefono).
- **Profile**: nome, tema chiaro/scuro, **Low colour** (cornice e intestazioni grigie, il colore dello spazio resta
  su nome, pallini e pulsanti principali, come sul telefono), mattina-pomeriggio-sera, promemoria su questo computer (API Notification,
  con l'app aperta), spazi (al massimo 5, 10 progetti ciascuno; un progetto eliminato va nel cestino), backup e
  ripristino nel formato del telefono, note in `.zip` (Markdown o `.pallino`), demo, cancella tutto,
  stato dello storage. **Trash** per 30 giorni.
- **Offline**: l'app si apre dalla cache del service worker, sulla sezione usata l'ultima volta; i dati restano nel
  browser (OPFS), anche con più schede aperte: una tiene il database, le altre le parlano.
- **Le liste senza il testo**: Notes, i conteggi e i selettori leggono le note senza il loro testo (solo l'inizio, per
  le schede); il testo intero lo legge solo la pagina della nota. Filtri delle caselle e ricerca girano nel worker, dove
  il testo è. Tornando da una nota la lista è dove era rimasta.

Scorciatoie: `?` le mostra tutte.

## Avvio

```bash
npm install
```

```bash
npm run dev
```

Per provare la build come la servirà pallino-cloud (cache degli asset, `index.html` per ogni percorso):

```bash
npm run build
```

```bash
npm run serve
```

`?today=2026-11-04` nell'indirizzo fissa il giorno (per la demo e i test). In sviluppo `/v1` va al server Go locale
(`localhost:8080`), così l'origine resta una sola.

## Verifiche

```bash
npm run check
```

```bash
npm test
```

```bash
npm run build && npm run check:size && npm run test:e2e && npm run test:perf
```

- `check`: svelte-check con TypeScript stretto, senza avvisi.
- `test`: Vitest sulla logica portata dal Kotlin (casi presi dai test dell'app, i casi lenti di `docs/MARKDOWN.md`).
- `check:schema`: lo schema web è quello generato da Room (`schema/room/<n>.json`).
- `check:size`: JavaScript iniziale compresso sotto i 200 KB.
- `test:e2e`: Playwright su Chromium e Firefox (Welcome, Add, filtri, editor, note affiancate, ricarica, due schede,
  offline).
- `test:perf`: le soglie di `docs/WEB.md` §2 sul dataset di 10.000 task e 2.000 note (`npm run gen:dataset`), e
  Notes su un archivio realistico (le stesse task e 3.000 note da 0,5 a 30 KB, circa 14 MB di testo).

## Struttura

Per layer, poi dominio, con i nomi dell'app Android:

```
src/lib/
  data/<dominio>/            modelli, id, <Dominio>Repository (interfacce)
  data/<dominio>/local/      Sqlite<Dominio>Repository
  data/local/                worker del database, schema generato da Room, live query, codec delle righe
  data/transfer/             backup JSON (v8), file .pallino/.md, zip
  logic/<dominio>/           regole: linguaggio delle task, ripetizioni, promemoria, filtri, Markdown, ricerca
  ui/<dominio>/              <Schermata>.svelte, <Schermata>ViewModel.svelte.ts
  app/AppContainer.ts        un'istanza di ogni repository (PallinoApp)
src/routes/                  rotte sottili: montano la schermata
src/service-worker.ts        cache dell'app, push e clic sulle notifiche (fase 4)
schema/room/                 lo schema esportato da Room
scripts/                     schema, dataset, server statico, controllo del peso
tests/                       Playwright
```

Le ViewModel espongono `uiState = $state.raw(…)` e un metodo per azione; i componenti non toccano repository né SQL.

## Licenza

GPL-3.0-or-later, come l'app Android. Le icone vengono da `pallino-icon`; il font Roboto (SIL OFL) è servito
dall'app, senza richieste a terzi.
