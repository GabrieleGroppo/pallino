# Versione web: stato (8 novembre 2026)

Il piano è quello del 7 novembre 2026 (PWA in Svelte, offline-first, sync e notifiche da pallino-cloud). Qui: cosa è
fatto, le misure delle soglie, e dove il codice si discosta dal piano, con il perché.

## Fatto

- **Fase 0** per intero: SvelteKit SPA (`adapter-static`, `ssr = false`) con service worker (`@vite-pwa/sveltekit`,
  `injectManifest`); SQLite WASM in `opfs-sahpool` in un worker; dataset di §2 (`scripts/gen-dataset.mjs`); lista
  Tasks virtualizzata (TanStack Virtual) con filtri; nota da 150 KB in CodeMirror; aggiornamento dalla scrittura alla
  lista con le tabelle cambiate (e le righe, quando la scrittura le dice: si rilegge la sola task o nota); scheda
  leader con Web Locks e `BroadcastChannel`; Playwright con le soglie.
- **Fase 2** in gran parte: schema generato dai `createSql` di Room (versione 7, `PRAGMA user_version`, prova in CI),
  repository SQLite per dominio (task, note, spazi, progetti, luoghi, impostazioni, cestino, trasferimenti); Tasks,
  Notes/Lists/Bookmarks, nota (anteprima, editor, espansa, schermo intero, affiancate), Add, Search, Profile, Trash;
  scorciatoie da tastiera; backup JSON v8 e note `.pallino`/`.md`/`.zip` con `fflate`; `navigator.storage.persist()`;
  promemoria con l'app aperta (API Notification, solo dalla scheda leader); formule con KaTeX (`ui/notes/math.ts`,
  stessi limiti di `NoteMath.kt`), tollerante come la libreria del telefono: una formula che KaTeX rifiuterebbe si
  corregge come la legge il telefono (`mend`: si chiude ciò che è aperto, un comando sconosciuto si scrive col suo
  nome), i comandi che conosce solo il telefono sono in `mathMacros.ts` (112 dei 120 che KaTeX non ha), la chimica
  viene da mhchem; Low colour (`data-colour="low"` sulla radice, chiave `lowColour` come su Android).
- **Fase 5** in parte: manifest con icone e scorciatoie, aggiornamento con "New version" (il nuovo service worker
  aspetta), CSP stretta, font serviti dall'app.
- Esclusi su richiesta: la pagina **Focus** e le funzioni **AI** (sul dispositivo e nel cloud).

## Misure

Playwright, Chromium headless con CPU rallentata 4× (CDP), dataset di 10.000 task e 2.000 note, contenitore cloud
(4 vCPU Xeon 2,1 GHz, condivise). Le misure variano di ±15% tra un'esecuzione e l'altra; queste sono le ultime due.

| Cosa | Soglia | Misura |
| :--- | :--- | :--- |
| Apertura dalla cache fino alla lista Tasks con i dati | < 1 s | 1,06–1,26 s ✗ (al limite) |
| Clic su un filtro: lista aggiornata | < 100 ms | 48–60 ms ✓ |
| Long task dopo il clic su un filtro | ≤ 50 ms | 50–60 ms ✗ (al limite) |
| Tasto nella lista (task seguente) | nessun long task > 50 ms | 0–76 ms ✗ (al limite) |
| Digitazione in una nota da 150 KB: frame | ≤ 50 ms | 50 ms ✓ (al limite) |
| Anteprima Markdown di 150 KB | nel worker, senza bloccare | analisi nel worker, disegno dei soli blocchi in vista: vedi sotto ✓ (al limite con CPU 4×) |
| JavaScript iniziale (senza WebAssembly e worker) | < 200 KB compressi | 117 KB ✓ |
| Worker del database | da misurare | 67 KB compressi |
| WebAssembly di SQLite | da misurare | 398 KB compressi (in cache dopo la prima visita) |
| KaTeX (alla prima formula) | fuori dal JavaScript iniziale | 85 KB compressi con mhchem + 3,5 KB di CSS; 20 font woff2, 254 KB, in cache |

Prima delle ottimizzazioni la digitazione nella nota grande dava long task di 1,7 s e l'apertura della nota 1,2 s: il
titolo automatico rileggeva tutto il testo a ogni tasto. Ora il titolo legge solo l'inizio del testo, fino al primo
`# titolo` (`titleRegion` in `logic/notes/NoteLanguage.ts`).

### Nota Markdown pesante (`tests/note-perf.spec.ts`)

La nota di 150 KB del dataset (4.554 blocchi: titoli, elenchi, to-do, citazioni, tabelle, codice) e i casi lenti di
`docs/MARKDOWN.md`, ciascuno una nota: aperti dalla scheda, scorsi dall'inizio alla fine con la rotella (400 px a
fotogramma), saltati in cima e a metà, con un to-do spuntato a metà.

Come è fatta l'anteprima (`ui/notes/NotePreview.svelte`):

- l'inizio del testo (2.000 caratteri) si legge subito sul thread principale, il resto nel worker del Markdown, che
  manda blocchi semplici; i pezzi in linea (stili, link, tag) si leggono solo per i blocchi che entrano in vista, e
  nel tempo libero per gli altri, a fette di 8 ms;
- oltre 150 blocchi (e sempre per una nota lunga) si disegnano solo quelli in vista (TanStack Virtual), misurati tutti
  insieme dopo ogni gruppo, così la pagina si impagina una volta sola; chiavi e altezze stimate calcolate una volta per
  testo;
- un paragrafo di migliaia di pezzi (una riga di 50 KB, 8.000 grassetti) va a parti di 60 pezzi, interrotte a uno
  spazio, ognuna disegnata solo in vista;
- i pezzi si costruiscono con chiamate DOM dirette (sempre nodi di testo, mai HTML), non con un blocco reattivo per
  pezzo; ricevere i blocchi dal worker e disegnarli sono due task distinti.

| Cosa | Velocità della macchina | CPU 4× più lenta |
| :--- | :--- | :--- |
| Primi blocchi visibili dopo il clic | 114 ms | 250–360 ms |
| Nota intera letta (worker) | 176 ms | 380–500 ms |
| Blocchi nel DOM (su 4.554) | 23 | 23 |
| Long task all'apertura | 0 | 0–87 ms |
| Scorrimento con la rotella: frame più lungo | 17 ms | 50–100 ms |
| Salto in cima e a metà: long task | 0 | 0–53 ms |
| To-do spuntato a metà: long task | 0 | 0 |
| Casi lenti (50 KB di `[`, 5.000 commenti, 154 KB di stili, 48 KB di grassetto): apertura | 140–220 ms, nessun long task | 0–77 ms di long task |

Alla velocità della macchina la nota pesante scorre a 60 fotogrammi al secondo senza un long task; con la CPU 4× più
lenta i picchi restano vicini ai 50 ms (questo contenitore è rumoroso: ±30 ms tra un'esecuzione e l'altra), e il test
li segnala. Prima di queste modifiche l'apertura bloccava la pagina per 1,2 s, il caso dei 5.000 commenti per 0,8 s e
quello dei 48 KB di grassetto per 0,7 s.

**Da decidere prima della fase 3** (il piano dice: se le soglie non sono rispettate si decide prima di andare avanti):

1. Ripetere le misure sul runner della CI e sul portatile Linux più lento: questo contenitore è condiviso e lento.
2. Apertura: la query delle 10.000 task con le sottoquery di tag e promemoria, poi 10.000 righe sul thread
   principale. Opzioni: righe in un formato colonnare (meno oggetti da clonare), o la prima pagina della lista prima
   del resto.
3. Long task dei filtri e dei tasti (circa 15 ms senza rallentamento): la ricostruzione delle righe a ogni cambio.
   Opzione: tenere le righe per giorno e rifare solo quelle toccate.

## Differenze dal piano

- **Repository**: il piano mette `web/` accanto ad `app/` nel repository Android; qui è un repository suo
  (`pallino-web`), con la stessa struttura (`src/lib/data`, `logic`, `ui`). Lo schema di Room è copiato in
  `schema/room/`; il job `room-schema` della CI lo confronta con quello dell'app quando ha un token di lettura
  (`PALLINO_APP_TOKEN`).
- **Logica**: la fase 1 (Kotlin multiplatform con `@JsExport`) non c'è ancora. `src/lib/logic` è un port in
  TypeScript degli stessi file (`TaskLanguage.kt`, `Recurrence.kt`, `Reminders.kt`, `TaskFilters.kt`,
  `NoteFilters.kt`, `MarkdownBlocks.kt`, `MarkdownInline.kt`, `NoteLanguage.kt`, `Search.kt`…), con gli stessi nomi e
  i casi dei test Kotlin, da sostituire con la facciata Kotlin quando ci sarà. Due differenze volute: il Markdown in
  linea è uno scanner invece della regex con quantificatori possessivi (che JavaScript non ha), e uno stile non cerca
  la chiusura oltre 4.000 caratteri sulla stessa riga; il titolo automatico di una nota lunga cerca il `# titolo` nelle
  prime 2.000 righe.
- **Una tabella in più**: `web_note_edits` (quando è stata modificata una nota, per "Edited 2 min ago"), solo web,
  accanto alle tabelle di Room che restano identiche.
- **Backup vecchi**: si leggono i backup dalla versione 5 (spazi con id). Quelli precedenti si ripristinano sul
  telefono, che poi ne scrive uno nuovo.
- **Anteprime dei bookmark**: servono l'endpoint del server (fase 3); per ora il titolo si scrive a mano.
- **Firefox**: la configurazione di Playwright lo prova in CI; in questo contenitore c'è solo Chromium, quindi le
  misure sopra sono di Chromium.

## Prossimi passi

- Fase 3: account e sync (`/v1/sync`, SSE nella scheda leader), con le fixture condivise; la PWA dentro il binario Go.
- Fase 4: Web Push (il service worker ha già `push` e `notificationclick`).
- Fase 1: la logica Kotlin in JavaScript al posto del port.
