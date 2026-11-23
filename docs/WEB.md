# Versione web: stato (18 novembre 2026)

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
- **Note come sul telefono** (8 novembre): i **callout** (`> [!TIP]`) con il colore e l'icona del loro tipo e il bordo a
  sinistra, chiari col testo scuro o scuri nel tema scuro (`logic/notes/callouts.ts`, toni in `app.css`), il titolo con
  gli stili, `[!TIP]-` chiuso e `[!TIP]+` aperto; gli elementi di una citazione col loro puntino; nella scheda la
  barra del callout nel suo colore e "Titolo:" davanti, la tabella con le prime righe, "2/5" per una lista a caselle.
  Nell'editor niente titoli **Setext** (`Parole` e `-` o `---` sotto restano parole e linea, come nell'app).
- **Segni attorno alla selezione** (nell'editor della nota e nei campi di testo di Add): con delle parole selezionate,
  `*` le mette tra `*…*` (un secondo `*` le fa grassetto, perché restano selezionate), `_` tra `_…_`, `=` tra `==…==`,
  `~` tra `~~…~~`, `` ` `` tra `` `…` ``, `$` tra `$…$`, `[` e `(` tra parentesi. Una selezione di più righe va riga per
  riga, dopo il segno di elenco, to-do, citazione o titolo; gli spazi ai bordi restano fuori. Un passo di Undo
  (`logic/notes/wrapMarks.ts`).
- **Esporta in PDF** (menu ⋯ della nota, o `Ctrl P` con la nota aperta): la nota diventa una pagina HTML bianca a sé,
  costruita come l'anteprima con chiamate DOM (mai HTML dal testo), tutta disegnata (formule comprese, callout chiusi
  aperti), in un iframe nascosto con i fogli di stile dell'app (Roboto e KaTeX); poi la stampa del browser, dove
  Chrome ha "Salva come PDF". Il nome del file è il titolo della nota (`ui/notes/printNote.ts`).
- **Fase 5** in parte: manifest con icone e scorciatoie, aggiornamento con "New version" (il nuovo service worker
  aspetta), CSP stretta, font serviti dall'app.
- **Le note senza il testo** (11 novembre, il piano di prestazioni dell'analisi del 10 novembre): le liste, i conteggi
  e i selettori non leggono più il testo delle note. Vedi "Note su un archivio realistico" qui sotto.
  1. **Tag della lista da `note_tags`**, non dal testo: una nota sistemata (`commit`) ha già lì i suoi `#tag`; un
     backup ripristinato li ottiene al ripristino (`filterTags`). I tag di un bookmark si leggono nelle sue note, come
     su Android.
  2. **Intestazioni**: `NoteRepository.observeNoteHeaders()` (id, spazio, titolo, pin, tipo, archivio, progetto, tag e
     l'inizio del testo: 701 caratteri, l'intera lista per una lista, il sito e l'inizio delle note per un bookmark),
     `observeNote(id)` per la pagina della nota, `observeNoteCounts()` e `TaskRepository.observeTaskCounts()` per la
     barra laterale: la cornice non aspetta più né le note né le task. Le colonne di una nota dopo il testo stanno
     dopo di esso nella riga, e un testo di qualche KB va su più pagine: leggerle dalla tabella vuol dire leggere tutto
     il testo. Per questo le liste passano da indici che hanno tutte le loro colonne (`web_notes_list`,
     `web_notes_found`, `web_tasks_open`) e l'inizio del testo sta in `web_note_previews`, tenuta dai trigger
     (`data/local/webSchema.ts`). I filtri delle caselle leggono i testi nel worker (`pallino_content`), solo mentre
     sono attivi.
  3. **La lista resta viva**: il suo ViewModel sta nella cornice (`Shell.notesList()`), si ferma mentre è aperta una
     nota e al ritorno ritrova le schede calcolate e lo scorrimento; le schede già lette non si rileggono
     (`cardPreview` per intestazione).
  4. **Ricerca nel worker** con FTS5 (tokenizer trigram, senza posizioni né copia del testo: circa un decimo del
     testo), 100 ms dopo l'ultimo tasto, con l'estratto della riga trovata e le parole evidenziate
     (`logic/search/snippet.ts`). La regola resta quella di `Search.kt`: ogni parola in titolo, testo o `#tag`, anche
     dentro un'altra parola; l'indice dice quali note possono averla, il testo di quelle (nell'ordine dei risultati,
     fino ai primi 40) lo conferma. La prima volta l'indice si fa a passi di 8 ms, 3 s dopo l'apertura; un ripristino lo
     mette da parte e lo rifà dopo. Finché non è completo la ricerca legge i testi.
  5. **Apertura sull'ultima sezione** (`start_url` `/`, `navigation.lastSection()`): `hooks.client.ts` fa partire le
     query di quella sezione e i conteggi, non più tutte le task. Le task si leggono all'avvio solo con i promemoria
     accesi.
  6. **Misure di Notes** in `tests/notes-list-perf.spec.ts`, sull'archivio realistico di `scripts/gen-dataset.mjs`.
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

### Note su un archivio realistico (`tests/notes-list-perf.spec.ts`)

L'archivio del repository ha 0,7 MB di testo in tutto e nascondeva quanto costano le liste quando leggono ogni testo.
Questo ha le stesse 10.000 task e 3.000 note da 0,5 a 30 KB (circa 14 MB di testo, `realistic.json` di
`scripts/gen-dataset.mjs`). Misure dell'11 novembre, build di produzione, Chromium headless in questo contenitore,
prima e dopo il lavoro sulle note senza testo; tre esecuzioni per condizione, valgono gli ordini di grandezza.

| Cosa | Soglia | Prima, CPU 1× | Dopo, CPU 1× | Prima, CPU 4× | Dopo, CPU 4× |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Apertura su Notes, dalla cache alla prima scheda | < 1 s | 1,5–2,5 s | 0,52–0,62 s | 2,8–4,0 s | 0,73–0,97 s ✓ |
| Apertura su Tasks, alla prima task | < 1 s | 1,2–1,5 s | 0,60–0,67 s | 1,6–1,8 s | 0,86–0,95 s ✓ |
| Blocco più lungo all'apertura di Notes | ≤ 50 ms | 301 ms | 0 | 1.294 ms | 174 ms ✗ |
| Ritorno dalla nota alla lista | < 100 ms | 416–523 ms | 31–57 ms | 2,0–2,6 s | 74–158 ms ✗ (al limite) |
| Scorrimento della lista dopo il ritorno | dove era | perso | conservato | perso | conservato ✓ |
| Clic su una scheda, fino al testo | < 100 ms | 28–36 ms | 30–61 ms | 57–130 ms | 90–143 ms ✗ (al limite) |
| Ricerca, un tasto: evento più lento | < 100 ms | 32 ms | 0 | 120 ms | 24 ms ✓ |
| Seconda scheda, apertura su Notes | < 1 s | 1,6 s | 0,28 s | 3,4 s | 0,82 s ✓ |
| Memoria JavaScript della pagina | | 23,5 MB | 6,9 MB | 23,5 MB | 6,9 MB |
| Ripristino del backup | | 4,1 s | 4,9 s | | |

- **Dove andava il tempo**: la cornice aspettava tutte le note col testo (una query, 15 MB dal worker alla pagina), poi
  i tag si cercavano nel testo intero a ogni calcolo della lista (324 ms per 15,6 MB), e la lista si ricostruiva a ogni
  ritorno. Con le sole intestazioni restava un costo nascosto: anche contare le note per tipo leggeva tutto il testo
  (735 ms a CPU 1×), perché tipo, archivio e pin stanno dopo il testo nella riga. Gli indici con tutte le colonne
  delle liste lo tolgono: conteggi in 20 ms, intestazioni in 175 ms.
- **Ricerca**: 1,5–7 ms per query su questo archivio in memoria; nel browser i risultati arrivano 0,3–0,6 s dopo
  l'ultimo tasto a CPU 4× (attesa di 100 ms compresa). L'archivio di prova è il caso peggiore per i trigrammi: 40
  parole in tutto, ognuna in quasi ogni nota. L'indice pesa circa un decimo del testo (1,7 MB per 15,6 MB); con le
  posizioni sarebbe stato 36 MB.
- **Ancora al limite** con CPU 4×: il ritorno alla lista (la lista si rimonta: la vista a tre colonne del piano la
  terrebbe montata), il clic su una scheda (la nota ora arriva dal worker invece che dalla memoria: 30–61 ms a CPU 1×)
  e il blocco all'apertura (il disegno delle prime schede). Scrivere nella nota da 150 KB resta 57–100 ms a CPU 4×:
  è il parser di CodeMirror, come prima.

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
- **Tabelle e indici solo web** (`data/local/webSchema.ts`), accanto alle tabelle di Room che restano identiche:
  `web_note_edits` (quando è stata modificata una nota, per "Edited 2 min ago"), `web_note_previews` (l'inizio del
  testo, per le schede), `web_note_search` (l'indice FTS5 della ricerca), `web_meta` (cosa il worker ha già fatto),
  gli indici `web_notes_list`, `web_notes_found` e `web_tasks_open`, i trigger che tengono anteprime e indice. Tutto
  si rifà da solo se manca (anche dopo una migrazione di Room). Con Room 8 l'anteprima diventa la colonna `preview`
  proposta per Android.
- **Backup vecchi**: si leggono i backup dalla versione 5 (spazi con id). Quelli precedenti si ripristinano sul
  telefono, che poi ne scrive uno nuovo.
- **Anteprime dei bookmark**: servono l'endpoint del server (fase 3); per ora il titolo si scrive a mano.
- **Firefox**: la configurazione di Playwright lo prova in CI; in questo contenitore c'è solo Chromium, quindi le
  misure sopra sono di Chromium.

## Sessione di test (8 novembre 2026)

Prova a mano e con script Playwright (Chromium, build di produzione servita come da pallino-cloud) di tutte le
schermate, confrontate con il README e il codice dell'app Android: Add (task, nota, lista, bookmark), linguaggio delle
task in inglese e italiano, dettaglio ed editor della task, abitudini con Undo, sottotask, eliminazione e cestino,
scorciatoie da tastiera, ricerca, note (editor, anteprima, titolo automatico, la stessa nota in due schede), liste,
filtri, archivio, Profilo (spazi, progetti, persone, luoghi), backup e ripristino, export e import delle note, tema
scuro, Low colour, finestra larga 390 px. I test nuovi sono in `tests/app.spec.ts` (25 in tutto) e in
`src/**/*.test.ts` (64).

### Bug trovati e corretti

- **Titoli Setext nell'editor**: una riga con `-` o `---` sotto diventava un titolo (CodeMirror legge il CommonMark);
  l'app li esclude apposta. Tolti dal parser dell'editor.
- **Service worker sulle pagine delle note**: registrato come `./service-worker.js`, da `/note/<id>` diventava
  `/note/service-worker.js`, cioè l'HTML dell'app (errore "unsupported MIME type" in console, e niente app offline
  per chi entrava da una nota). Ora `/service-worker.js` con scope `/`.
- **Export `.md`**: teneva `==evidenziato==` e `_sottolineato_` e metteva `# Titolo` anche sopra un testo con un suo
  `# titolo`. Ora è `noteMarkdown` dell'app (`portableMarkdown`, mai due titoli; per un bookmark solo le annotazioni),
  con i casi dei test Kotlin. Lo zip di tutte le note si sceglie in Markdown o in `.pallino`, come sul telefono (prima
  solo `.pallino`). Un export fatto mentre si scrive prende anche l'ultimo tasto.
- **Add perdeva quello che si scriveva**: chiuso con Esc o un clic fuori, si ripartiva da capo. Ora la bozza resta,
  con modalità e spazio, anche ricaricando la pagina (in `localStorage`, solo in questo browser), finché non si salva;
  **Clear** la svuota, e *Undo clear* (dentro Add: un toast starebbe sotto il dialogo) la rimette.
- **Lista da Add**: i sotto-elementi rientrati perdevano il rientro. Ora restano sotto quello sopra.
- **Progetti**: eliminarne uno dal Profilo lo cancellava subito, senza cestino né Undo. Ora va nel cestino con i suoi
  legami (le task e le note lo ritrovano tornando) e il toast ha Undo. Al massimo **10** per spazio, come sull'app
  (un `&nuovo` oltre il limite: la task si salva senza progetto, la nota tiene `&nuovo` nel testo; import e cestino
  non perdono nulla). Rinominarne uno con un nome già usato o vuoto ora lo dice e rimette il nome.
- **Tastiera nella lista Tasks**: dopo `X` o `Canc` la selezione restava sulla task sparita, e i tasti seguenti non
  facevano niente. Ora passa alla task seguente.
- **Cestino**: *Empty the trash* svuotava senza chiedere. Ora chiede conferma.
- Piccoli: "Nothing to preview yet." in una nota vuota; con il solo filtro *Checklist* Notes diceva "No notes here
  yet" invece di "Nothing matches these filters".

Nessun errore in console nei giri provati, a parte quello del service worker (corretto).

### Cosa c'è sul telefono e non qui

Esclusi su richiesta: **Focus** e **Review**, le funzioni **AI**. Account e sync ci sono (sezione «Pallino Cloud»); per
pallino-cloud resta Web Push (fase 4). Il resto, dal più utile:

- **Template**: raccolta, *Use template*, *Save as template*, `@date`, `@datetime` e `@nome` nel testo. I template di
  un backup del telefono si ripristinano ma qui **non si vedono** da nessuna parte (né in Notes né nella ricerca).
- **Ripristino di un backup**: qui **sostituisce** tutto (con conferma), sul telefono *Import* lo **aggiunge** a quello
  che c'è (spazi e progetti uniti per nome, niente doppioni). Anche la demo qui sostituisce. Mancano i **backup
  automatici** (uno al giorno, gli ultimi 7).
- **Extract tasks** con le regole (to-do aperte, righe con data o priorità): sul telefono sta nel menu AI ma non usa
  l'AI. Manca anche *Merge* delle note simili.
- **Editor delle liste**: qui una lista si modifica come testo in CodeMirror; sul telefono ha l'editor a elementi
  (stile caselle/puntini, *Indent*/*Outdent*, riordino trascinando, *Clear done*).
- **Add**: niente tile e fogli delle scorciatoie (data, priorità, promemoria, scadenza, durata, tag, persona, luogo,
  ripetizione), niente *Preview* della task, niente scelta del progetto (solo `&progetto` o lo spazio/progetto
  aperto). I suggerimenti dopo `&` e `@` ci sono nel campo in cima a Tasks, non nel dialogo Add; mancano quelli dopo
  `at ` (luoghi noti), `;` (promemoria) e `~` (durata).
- **Pagina della nota**: niente scelta del progetto (si cambia solo scrivendo `&progetto`); niente selezione multipla
  in Notes e nell'archivio (archivia ed elimina più note).
- **Filtri**: in Tasks manca *Project* (anche *No project*); in Notes mancano *Not pinned* e *Type* (qui sono le
  sezioni Notes, Lists, Bookmarks). La ricerca non ha il filtro per spazio né le ultime tre ricerche.
- **Spazi**: eliminandone uno il telefono chiede se spostarne task, note e progetti in un altro; qui vanno nel cestino
  con lui. Il **ruolo** delle persone si vede ma non si scrive. Niente foto profilo.
- **Azioni rapide sulle task**: su un computer niente swipe; ci sono `X`, `T` (domani) e `Canc`, e *In progress* e
  *Tomorrow* nel dettaglio. Mancano *Snooze*, *Remind in 1 h*, *Pick a day*, *Deadline* come azioni rapide.
- **Notifiche**: solo i promemoria, con l'app aperta (fase 4 per il resto); niente riepilogo del mattino e della sera,
  niente *Done*, *In 1 h*, *Tomorrow* sulla notifica.
- **Aspetto**: niente scelta del font delle note (Inter, Atkinson Hyperlegible, Literata, iA Writer Quattro); il
  codice non ha JetBrains Mono (usa il monospazio del sistema); `####`–`######` hanno la misura di `###` invece di
  quella del testo, più chiari. Tra un blocco e l'altro dell'anteprima c'è più spazio che sul telefono (18 px contro 6).
- **Bookmark**: titolo, descrizione e immagine del sito servono l'endpoint di pallino-cloud (fase 3).
- Diverso ma voluto: eliminare una nota non chiede conferma (c'è Undo); `Ctrl P` stampa la nota aperta invece della
  pagina dell'app.

### Limiti noti, non corretti

- Su una finestra stretta (telefono) la barra della nota va su tre righe: *Side by side* ed *Expand* lì non servono.
- Un progetto rimesso dal cestino torna in fondo alla lista dei progetti, non al suo posto.
- Completando con `X` una task che ha sottotask aperte, dopo la domanda la selezione resta su di lei.
- Firefox non c'è in questo contenitore: le prove sono solo su Chromium (la CI prova anche Firefox).

## Pallino Cloud (fase 3, 18 novembre 2026)

Il web si collega a Pallino Cloud con lo stesso protocollo (2) e le stesse regole dell'app Android: il motore, lo store e
le regole degli spazi sono il port di `CloudContentSyncRepository`, `RoomContentSyncStore`, `RoomSpaceSyncStore`,
`TaskSyncRows`, `SpaceMerge`, `SpaceWho`, `NoteDataCodec` e `TaskDataCodec` (`docs/CLOUD-PLAN.md` e `docs/SYNC.md` di
pallino), così i due client convergono sullo stesso account. Provato contro pallino-cloud `dev` (`defba79`) con in più il servizio
dell'app web (`WEB_DIR`, consegnato insieme a questo lavoro), su PostgreSQL 16.

### Che cosa c'è

- **Account**: Profilo → Pallino Cloud accede (username o email) o crea un account; un computer nuovo può partire dal
  benvenuto con «I have a Pallino Cloud account». Cambio password, uscita (i dati restano qui), eliminazione
  dell'account. Il nome nel Profilo e quello dell'account restano uguali (`SyncProfile` dell'app: vince quello del
  server se sono cambiati entrambi). Una sessione finita (90 giorni, password cambiata altrove) chiede di accedere di
  nuovo senza toccare nulla.
- **Sync**: spazi, progetti, note (liste, bookmark e template compresi) e task, con le eliminazioni, nell'ordine e nei
  limiti che il server annuncia (`/v1/capabilities`). Il testo di una nota parte dopo 15 s dall'ultima modifica; il primo
  collegamento porta tutto prima di inviare; un server ripristinato da un backup (`409 reset_required`) fa ripartire
  tutto da capo senza toccare i dati; ciò che il server rifiuta (`invalid`) resta qui, segnato in Profilo, e riparte
  quando cambia; un ID che il server non può prendere (la demo, `id_taken`) ne riceve uno nuovo con i collegamenti.
- **Quando**: 2 s dopo una modifica; all'accesso; quando la scheda torna in primo piano o torna la rete; a ogni evento
  SSE con una revisione oltre il cursore (aggiornamenti in diretta); ogni 5 minuti; dopo un errore di rete, con attese
  crescenti fino a 5 minuti. Senza novità un controllo è una richiesta piccola che non scrive nulla.
- **Spazi condivisi**: nella scheda di uno spazio, «Invite…» crea il link (`PUBLIC_URL/invite#segreto`) da copiare;
  «Members» elenca i membri e l'owner li rimuove; un membro vede chi è l'owner, non può rinominare, ricolorare o
  eliminare lo spazio (anche nel livello dati) e ha «Leave». Il link apre `/invite`, che mostra dove porta e fa entrare
  (prima di accedere il segreto resta per la scheda). I membri diventano persone dello spazio, per assegnare loro task;
  «me» viaggia come la propria membership.
- **History** di una nota (menu ⋯): le versioni del testo tenute dal server, da guardare e rimettere.
- La barra laterale dice sotto il nome *Synced*, *Syncing…*, *Offline: will sync* o *Sign in again*.

### Come è fatto

- **Schema**: il database web è passato da Room 7 a Room 15 con le migrazioni dell'app (`data/local/migrations.ts`, la
  9 → 10 parola per parola), ciascuna provata contro lo schema esportato da Room (`migrations.test.ts`). Il testo delle
  note sta in `note_bodies`; le tabelle di sync sono quelle dell'app (`space_sync`, `project_sync`, `note_sync`,
  `task_sync`, `blob_sync`, le chiavi in `meta`). Le colonne derivate di Room (`preview`, `todo_*`, `note_filter_tags`)
  restano ai valori di default: il web calcola le sue in memoria.
- **Segni**: ciò che il telefono fa in `RoomPersistence`, `NoteSyncMarks` e `TaskSyncMarks` qui sono trigger TEMP
  (`data/local/syncMarks.ts`), creati dal worker a ogni apertura e mai salvati nel file: qualunque scrittura (un
  repository, il cestino, un import) segna nella stessa transazione ciò che cambia davvero. Le scritture riscrivono
  solo le righe diverse (tag e promemoria posizione per posizione, il testo solo se cambia), così salvare qualcosa di
  uguale non segna nulla. Ciò che arriva dal server, un ripristino e Erase scrivono «in silenzio» (`temp.sync_quiet`);
  ripristino ed Erase fanno anche ripartire il sync, come sul telefono.
- **Store nel worker**: `SqliteSyncStore` gira dove sta il database, in modo sincrono, una transazione per chiamata
  (`{op: 'sync'}` nel protocollo del worker): nessuna scrittura dell'utente può cadere fra ciò che una chiamata legge e
  ciò che scrive, come con `editWithSync` dell'app.
- **Motore e coordinatore**: `ContentSync` (uno alla volta) e `KeepInSync` girano nella scheda che tiene il database; le
  altre ricevono lo stato su un `BroadcastChannel` e possono chiedere «Sync now». Se la scheda leader si chiude, quella
  che prende il database riparte.
- **Sessione**: token in `localStorage` (mai nel database, la cui copia si può scaricare, né nei backup); il rinnovo è
  uno solo per tutte le schede (Web Lock `pallino-cloud-session`, rilettura dentro il lock), perché riusare un refresh
  già consumato chiude la sessione.
- **SSE** con `fetch` (EventSource non manda il Bearer, e l'API non vuole credenziali nell'indirizzo); un minuto di
  silenzio vale come connessione persa.
- **Stessa origine**: la CSP resta `connect-src 'self'`; il server è l'origine della pagina, che pallino-cloud serve con
  `WEB_DIR`. Nessun CORS, nessun cookie.

### Prove

- `npm test`: 105 test in Node senza server, fra cui migrazioni, segni, regole degli spazi, `data` e `who`, il formato
  di `/v1/sync`, la sessione (un solo rinnovo per più chiamate), `KeepInSync` (tempo finto) e lo store (pagine applicate
  due volte, testo in scrittura, sottotask il cui padre arriva dopo, eliminazioni nel cestino, `invalid`, `id_taken`,
  reset, uscita da uno spazio condiviso).
- `npm run test:sync` contro un server vero: 8 scenari (due browser di un account, eliminazioni, lo stesso testo
  scritto due volte con la versione sul server, spazio condiviso con `who` e uscita, primo collegamento di 650 record su
  più pagine, ID della demo, progetto rifiutato, cambio di account).
- `npm run test:cloud` contro un server che serve la build: due browser veri, aggiornamenti in diretta in entrambe le
  direzioni, una nota, un invito aperto dal link.
- Le 25 prove e2e di prima restano verdi; le soglie di prestazione anche, con quella «tasto nella lista» al limite come
  già prima (54 ms in un'esecuzione, 0 nella seguente; apertura su Tasks 0,75 s con il dataset di §2).

### Differenze e limiti

- **Immagini delle note**: il web non le disegna (l'anteprima mostra il collegamento «image», come prima). Il sync le
  conserva: un testo che arriva con immagini le annota in `blob_sync` con le dimensioni dichiarate, e quando il web
  rimanda il testo le dichiara di nuovo in `text.blobs`, così il server non le rimuove. Scaricarle e caricarle
  (`/v1/spaces/{space}/blobs`) è il prossimo passo.
- **QR degli inviti**: solo il link (sul telefono c'è anche il QR, che il telefono sa leggere).
- **Spazi con lo stesso nome**: lo spazio che prende un numero lo dice in Profilo; sul telefono si sceglie se unirli.
- **Push**: niente Web Push (fase 4); con la scheda chiusa il web si aggiorna alla riapertura.
- La PR #2 (note senza leggere ogni testo, `web_note_previews`) è stata scritta su Room 7: le sue anteprime e il suo
  indice vanno riportati su `note_bodies`, che il passaggio a Room 15 introduce.

## Prossimi passi

- Fase 3, il resto: immagini delle note (scaricare per mostrarle, caricare quelle aggiunte qui), QR degli inviti,
  scegliere che cosa fare di due spazi con lo stesso nome; le fixture di contratto condivise quando il server le avrà.
- Fase 4: Web Push (il service worker ha già `push` e `notificationclick`).
- Fase 1: la logica Kotlin in JavaScript al posto del port.
