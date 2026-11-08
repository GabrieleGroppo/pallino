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
  promemoria con l'app aperta (API Notification, solo dalla scheda leader).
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
| Anteprima Markdown di 150 KB | nel worker, senza bloccare | analisi nel worker ✓; disegno a fette di 150 blocchi, long task fino a 180–330 ms ✗ |
| JavaScript iniziale (senza WebAssembly e worker) | < 200 KB compressi | 117 KB ✓ |
| Worker del database | da misurare | 67 KB compressi |
| WebAssembly di SQLite | da misurare | 398 KB compressi (in cache dopo la prima visita) |

Prima delle ottimizzazioni la digitazione nella nota grande dava long task di 1,7 s e l'apertura della nota 1,2 s: il
titolo automatico rileggeva tutto il testo a ogni tasto. Ora il titolo legge solo l'inizio del testo, fino al primo
`# titolo` (`titleRegion` in `logic/notes/NoteLanguage.ts`).

**Da decidere prima della fase 3** (il piano dice: se le soglie non sono rispettate si decide prima di andare avanti):

1. Ripetere le misure sul runner della CI e sul portatile Linux più lento: questo contenitore è condiviso e lento.
2. Apertura: la query delle 10.000 task con le sottoquery di tag e promemoria, poi 10.000 righe sul thread
   principale. Opzioni: righe in un formato colonnare (meno oggetti da clonare), o la prima pagina della lista prima
   del resto.
3. Long task dei filtri e dei tasti (circa 15 ms senza rallentamento): la ricostruzione delle righe a ogni cambio.
   Opzione: tenere le righe per giorno e rifare solo quelle toccate.
4. Anteprima: il disegno di 3.900 blocchi; opzione: virtualizzare anche l'anteprima, come la lista.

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
