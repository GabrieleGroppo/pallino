# Versione web: stato (24 dicembre 2026)

## Com'è adesso (24 dicembre 2026)

**Questa sezione dice com'è l'app oggi; quelle sotto sono la storia di come ci è arrivata.** Dove si contraddicono vale
questa: Home, Timeline, calendario, Focus, Pomodoro, Go to folder, Tidy, template, archivio, formule, Mermaid, callout,
tabelle nelle celle e colori del codice, di cui sotto si parla ancora, non ci sono più. La versione che li aveva è al tag
`markino-base` (`3297f62`): da lì parte Markino. Questo lavoro parte dal tag `path` (`d8620af`), l'ultima versione con il
percorso.

Il riferimento è Android `dev` (`d819a13`, con dentro `feature/new-task-sheet`). Quello che Android non ha è stato tolto;
il disegno è lo stesso, disposto per il computer.

### Le pagine

| Cosa | Dove | Note |
| :--- | :--- | :--- |
| Cornice | `routes/+layout.svelte`, `ui/shell/` | Barra laterale (anche a sole icone); sotto 860 px barra in basso, `NavBar.svelte` |
| Tasks | `ui/tasks/TasksScreen.svelte` | Lista e board; `TasksViewModel` divide e filtra |
| Notes | `ui/notes/NotesScreen.svelte`, `NoteScreen.svelte` | Elenco, e la nota a pagina intera al suo posto |
| Add | `ui/add/AddDialog.svelte`, e il foglio sul telefono | Una bozza sola per i due (`AddViewModel`) |
| Ricerca | `ui/search/` | Cerca e basta; sopra la pagina, o al suo posto sul telefono |
| Spazi | `ui/spaces/` | Con l'aspetto personale di quelli condivisi |

Le regole sono in `logic/pool/`, portate da Android con i loro test: che cosa si legge in una riga (`PoolLine`), dove va
una task, che cosa somiglia a ciò che si cerca (`Pool.find`), le sezioni (`sections.ts`).

### Differenze volute da Android

- Niente Focus, niente Timeline e niente gesture; sul telefono una barra in basso con Tasks e Notes.
- Sul computer la board (kanban) e Add a finestra; sul telefono il foglio della nuova task.
- Una nota sta in un progetto solo (`logic/notes/noteProjects.ts`): quello scelto, o il primo che un suo `#tag` chiama. Su
  Android gli altri tag sono altri suoi progetti; qui restano scritti e non contano.
- Niente diario: né la nota di oggi né il filtro *Diary*; una nota chiamata con una data ha quel nome.
- Sul computer una task si apre di lato o al centro, a scelta (`pallino.taskOpens`), sopra la pagina: la lista non si sposta.
- La riga in alto non aggiunge: la ricerca è un pulsante e cerca soltanto, il **+** è l'unica cosa che aggiunge.

Template e archivio sono tolti per il momento, come su Android (`d819a13`): le note archiviate e i template già salvati non
stanno fra le altre (`putAway` in `data/notes/Note.ts`), ma cercando le loro parole si trovano, dopo le altre, e una
archiviata ha *Take out of the archive* nel suo menu. `type` e `archived` restano salvati com'erano
(`tests/kept.spec.ts`); `/templates` e `/archive` portano a Notes.

Android ha in più, e qui manca: la voce, il testo da una foto, *Find tasks* in una nota.

### L'aspetto di uno spazio condiviso

Chi è stato invitato sceglie colore e forma per sé, se il server annuncia `sync.space_looks`. La scelta parte con il sync
nel campo `look` dello spazio; qui sta in `meta` (`space_looks`), e la riga dello spazio ha il colore che si vede. Si vede
subito, anche senza rete, e resta in attesa finché l'account non l'ha; una risposta che non ne sa niente non la annulla.
Il proprietario cambia l'aspetto dello spazio, come prima.

### Il testo di una nota

Si disegnano solo gli elementi di Android. Tabelle, formule, callout ed evidenziazioni sono testo, tale e quale: niente
di ciò che c'era scritto cambia. Un progetto rinominato cambia il suo `#tag` nelle note del suo spazio
(`SqliteProjectRepository.rename`), una alla volta e mai sopra a ciò che si scrive intanto.

### Le liste grandi

- Le task e le intestazioni delle note arrivano dal database in un blocco solo (`data/local/allRows.ts`): il tempo se ne
  andava nel passare ogni valore da SQLite alla pagina, non nel leggerli.
- `Pool.only` restringe il pool senza rifarlo; ogni sezione lavora una volta per valore e non per task.
- `VirtualLines` disegna prima solo ciò che si vede, e il resto dopo che la pagina è apparsa.
- La ricerca si prepara a pezzi quando la pagina non ha altro da fare (`SearchViewModel.prepare`), così la prima lettera
  non aspetta.

Chromium, CPU 4× più lenta, in questo contenitore, le ultime esecuzioni:

| Cosa | Soglia | Misura |
| :--- | :--- | :--- |
| 10.000 task: apertura fino alla lista | < 1 s | 0,64–0,74 s ✓ |
| Divise in altro modo, filtrate | < 100 ms, nessun long task > 50 ms | 50–61 e 42–46 ms, 0 ✓ |
| Board: dalla lista, altre colonne, una scheda lasciata | < 100, < 100, < 200 ms | 54–57, 48–62, 145–153 ms ✓ |
| Archivio realistico: apertura su Notes | < 1 s | 0,86–0,91 s ✓ |
| Un tasto nella ricerca | < 100 ms | 96–104 ms ✗ (al limite) |
| Ritorno dalla nota all'elenco | < 100 ms | 48–52 ms ✓ |
| Scrivere nella nota da 150 KB: long task | ≤ 50 ms | 0–69 ms ✗ (solo i primissimi tasti; poi circa 25 ms) |
| Nota da 150 KB: primi blocchi, long task all'apertura | < 500 ms, ≤ 50 ms | 498–516 ms ✗, 154–162 ms ✗ |
| JavaScript iniziale | < 200 KB | 187,0 KB ✓ |

Le soglie non sono state toccate. Le tabelle più sotto sono di versioni precedenti.

# La storia

Il piano è quello del 7 novembre 2026 (PWA in Svelte, offline-first, sync e notifiche da pallino-cloud). Qui: cosa è
fatto, le misure delle soglie, e dove il codice si discosta dal piano, con il perché.

## Fatto

- **Fase 0** per intero: SvelteKit SPA (`adapter-static`, `ssr = false`) con service worker (`src/service-worker`, costruito
  da SvelteKit con Workbox; prima `@vite-pwa/sveltekit`); SQLite WASM in `opfs-sahpool` in un worker; dataset di §2 (`scripts/gen-dataset.mjs`); lista
  Tasks virtualizzata (TanStack Virtual) con filtri; nota da 150 KB in CodeMirror; aggiornamento dalla scrittura alla
  lista con le tabelle cambiate (e le righe, quando la scrittura le dice: si rilegge la sola task o nota); scheda
  leader con Web Locks e `BroadcastChannel`; Playwright con le soglie.
- **Fase 2** in gran parte: schema generato dai `createSql` di Room (versione 7, `PRAGMA user_version`, prova in CI),
  repository SQLite per dominio (task, note, spazi, progetti, luoghi, impostazioni, cestino, trasferimenti); Tasks,
  Notes, nota a pagina intera (Live, Markdown, lucchetto), Add, Search, Profile, Trash;
  scorciatoie da tastiera; backup JSON v8 e note `.pallino`/`.md`/`.zip` con `fflate`; `navigator.storage.persist()`;
  promemoria con l'app aperta (API Notification, solo dalla scheda leader); formule con KaTeX (`ui/notes/math.ts`,
  stessi limiti di `NoteMath.kt`), tollerante come la libreria del telefono: una formula che KaTeX rifiuterebbe si
  corregge come la legge il telefono (`mend`: si chiude ciò che è aperto, un comando sconosciuto si scrive col suo
  nome), i comandi che conosce solo il telefono sono in `mathMacros.ts` (112 dei 120 che KaTeX non ha), la chimica
  viene da mhchem; Low colour (`data-colour="low"` sulla radice, chiave `lowColour` come su Android; dal 25 novembre l'app è
  così di suo).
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
  1. **Tag della lista senza il testo**: i tag con cui una nota si filtra (i suoi e i `#tag` scritti nel testo) stanno in `note_filter_tags` di Room, scritta con ogni nota (`codecs.ts`), come fa il
     telefono (`NoteDerived.kt`). Una nota che arriva dal sync o da un backup è trovata sotto i `#tag` del suo testo
     senza che la lista lo legga, e i suoi tag non vengono riscritti.
  2. **Intestazioni**: `NoteRepository.observeNoteHeaders()` (id, spazio, titolo, pin, tipo, archivio, progetto, tag e
     l'inizio del testo: 701 caratteri),
     `observeNote(id)` per la pagina della nota, `observeNoteCounts()` e `TaskRepository.observeTaskCounts()` per la
     barra laterale: la cornice non aspetta più né le note né le task. Le liste passano da indici che hanno tutte le
     loro colonne (`web_notes_list`, `web_notes_found`, `web_tasks_open`) e l'inizio del testo sta in
     `web_note_previews`, tenuta dai trigger (`data/local/webSchema.ts`). I filtri delle caselle leggono i testi nel
     worker (`pallino_content`), solo mentre sono attivi.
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
- **La PR #2 su Room 15** (23 novembre): scritta quando il testo era una colonna di `notes`, è stata unita al sync e
  riportata su `note_bodies`. I trigger dell'inizio del testo e dell'indice di ricerca seguono `notes` (titolo, tipo,
  id) e `note_bodies` (testo), in qualunque ordine si scrivano, anche quando il sync dà a una nota un id nuovo; sono
  TEMP, fatti a ogni apertura come i segni del sync, così il file resta lo schema di Room; ognuno cancella prima di
  scrivere, così la clausola di conflitto di chi lo fa scattare non lascia un inizio o una voce dell'indice vecchi.
  Le migrazioni di Room tolgono i trigger permanenti di un web precedente e fanno rifare anteprime, indice e
  `note_filter_tags`, nella loro transazione. `recursive_triggers` resta spento. Misure in questo contenitore (CPU 4×,
  tre esecuzioni): apertura su Notes 0,97–1,10 s (PR #2 da sola 0,81–0,92), blocco più lungo 198–304 ms (227–262),
  ritorno alla lista 114–121 ms (105–167): il costo in più è la lettura di `note_filter_tags` (8 ms a CPU 1× per 3.000
  note), il prezzo di filtrare per tag come il telefono.
- **Niente si perde chiudendo la scheda** (23 novembre): una nota si salva 350 ms dopo l'ultimo tasto; chiudendo la
  scheda prima, gli ultimi tasti andavano persi. Ora, quando la pagina va via (`pagehide`, o nascosta), ciò che non è
  ancora nel database va subito in un diario in `localStorage` (sincrono) e il salvataggio parte senza aspettare. Al
  prossimo avvio, o in un'altra scheda aperta un momento dopo, una bozza va nella sua nota se la nota è ancora come la
  bozza l'aveva trovata; se la nota l'ha già, o è cambiata altrove (un'altra scheda, il sync), la bozza si lascia
  andare e non sovrascrive niente (`ui/notes/draftJournal.ts`, `tests/stability.spec.ts`).
- **Template** (23 novembre), come sul telefono: Notes → *Templates* (filtri di progetto e tag, *New template*); la
  pagina di un template dice la sua scorciatoia e ha *Use template* (una nota sua, con `@date` e `@datetime` scritti
  come il giorno in cui nasce, aperta per scriverci); *Save as template* nel menu di una nota; nell'editor `@` propone
  `@date`, `@datetime` e i template per nome (`logic/notes/templates.ts`, dai casi di `TemplateDates.kt`).
- **`/` e `$` nell'editor** (22 dicembre): `logic/notes/slash.ts` ha i blocchi e il filtro, `ui/notes/slashMenu.ts` l'elenco
  (`@codemirror/autocomplete`), con ciò che aggiunge la pagina (`NoteWriting.slash`). `logic/notes/dollars.ts` decide se
  `$` si chiude, passa sopra a quello che c'è o apre un blocco. In codice e formule `/` resta un carattere.
- **Le tabelle si scrivono nelle celle** (22 dicembre): `logic/notes/tableEdit.ts` cambia il Markdown (una cella, una riga,
  una colonna: si riscrivono solo le righe toccate, il resto resta com'era scritto), `ui/notes/tables.ts` la disegna e
  la fa scrivere. La tabella resta un widget di CodeMirror; la cella in cui sta il cursore è una `<textarea>` sopra una
  copia nascosta delle sue parole, che le dà la misura. Il cursore vero è sempre quello del testo: la cella lo segue
  (`settle`), così Ctrl Z, le due schede e la barra di formattazione passano dalla stessa strada del resto della nota.
  Il DOM si aggiorna riga per riga: una modifica altrove non toglie la tastiera alla cella. `inCells` tiene disegnata la
  tabella in cui si scrive (anche tornando con Ctrl Z); *Write as Markdown* la apre come testo. Una tabella con il
  cursore portato lì dal Markdown resta Markdown. Gli spazi in fondo a una cella stanno solo nel suo campo: finché ci si
  scrive, un aggiornamento dell'editor che non sposta il cursore non glielo tocca (Firefox ne ha uno a ogni tasto, e lo
  spazio appena scritto si perdeva).
- **Un tasto non rilegge la nota** (22 dicembre): quando un tasto lascia ogni riga al suo posto (`lineChanges`,
  `ui/notes/live.ts`) e la riga non ha di che aprire o chiudere un blocco (`keepsBlocks`, provata contro la rilettura
  intera), i blocchi restano quelli e si ridisegna solo quello in cui si scrive. Il testo intero si compone una volta
  sola per tasto (`docText.ts`). In una nota da 150 KB, con la CPU 4× più lenta, il lavoro di un tasto passa da 35 a
  14 ms, e dal tasto al fotogramma da 59 a 39 ms (mediana): come in una nota di 10 KB.
- **Due scritture insieme** (22 dicembre): una nota si salva solo se nel database è ancora quella letta
  (`updateNote(n, at, old)`, `must`); altrimenti i due testi si uniscono (`MergeText.kt`, nel core condiviso: per righe, poi per
  parole) e si riprova. Vale per due schede, per la sincronizzazione e per la bozza ripresa dal browser. Non si scrive
  mai sopra un testo che non si è letto, per quante volte cambi nel frattempo.
- **Tidy Markdown** (22 dicembre): `data/ai/TidyNote.ts` manda il testo della nota al servizio scelto in Profile;
  `logic/notes/tidyMarkdown.ts` accetta la risposta solo se parole, formule e codice sono gli stessi.
- **Il codice con i suoi colori** (22 dicembre): `ui/notes/codeLanguages.ts` dice i linguaggi, `codeLook.ts` li colora
  (i parser di Lezer, letti quando serve la prima volta), con le stesse tinte nell'editor, in ciò che è disegnato intero
  e in stampa. In un blocco si colora solo la parte in vista. `logic/notes/pasteCode.ts` tiene i rientri di ciò che si
  incolla in un blocco, e fa un blocco di ciò che arriva da VS Code.
- **I rientri** (22 dicembre): `ui/notes/indent.ts` ha Tab, Shift Tab e Invio dentro il codice. In una citazione o in un
  callout si sposta ciò che segue il `>` (i comandi di CodeMirror mettevano gli spazi prima, e il `>` si staccava dal
  bordo); un passo è come quelli già nel blocco, o una tabulazione se è il primo (spazi in Python, YAML e Haskell).
  Ogni riga di codice in un callout ha il suo `>` nel testo, come vuole il Markdown standard: senza, Obsidian e
  GitHub chiuderebbero il callout alla prima riga.
- **Un blocco selezionato** (22 dicembre): un clic sulla maniglia, senza trascinare, seleziona il testo del blocco
  (`ui/notes/blockPick.ts`), che resta disegnato com'è, con il contorno delle immagini, e apre il suo menu. Il contorno
  è sopra il testo e non cambia le righe. `logic/notes/calloutOff.ts` dice quali callout tocca una selezione e cosa se ne
  va quando si tolgono: i `>` e `[!NOTE]`, non le parole.
- **Le citazioni** (22 dicembre): una citazione (`>` senza `[!…]`) contiene parole con i loro stili, e nessun blocco, come
  già nella stampa (`parseBlocks`): `# `, `- ` e le recinzioni lì dentro sono testo, e i numeri non si rinumerano. La sua
  linea è lo sfondo delle righe (`decorateQuote`, `live.ts`), quindi segue quelle che vanno a capo; il `>` che si vede
  mentre si scrive sta fra la linea e le parole, largo quanto il loro rientro, e niente si sposta. `outOfQuote`
  (`format.ts`) mette i blocchi sotto. In un callout i blocchi restano, in una citazione dentro il callout no. Una riga
  sotto una citazione, senza il suo `>`, in Live è fuori; in stampa ne fa parte, come nel Markdown standard.
- **La pagina ferma mentre scorre** (22 dicembre): a scorrere è la pagina della nota, non l'editor, e lì CodeMirror tiene
  ferme le parole solo con il fuoco o dopo la rotella sul testo; `ui/notes/steady.ts` glielo dice a ogni scorrimento.
  Una pagina alla sua fine resterebbe attaccata al fondo mentre il testo cresce: un attimo prima di una modifica le si
  aggiungono pochi pixel sotto (`offTheEnd`, `codemirror.ts`), mai mentre si scorre. Prima la si tirava indietro a ogni
  giro di rotella, e il fondo di una nota tremava. Un callout è disegnato intero in un colpo solo (`flushSync`).
- **Elenchi con le lettere** (22 dicembre): `logic/notes/letteredLists.ts`. `a.` o `a)` è una voce solo in un elenco che
  parte da `a`: `e. g.` in mezzo a una frase resta com'è.
- **Didascalie e immagini rientrate** (22 dicembre): la didascalia è il testo di `![…](img/…)`; una larghezza scelta resta
  in un commento sulla stessa riga. `logic/notes/pictureIndent.ts` mette un'immagine sotto la voce in cui si scrive.
- **Una nota si salva con le sue immagini** (22 dicembre): `data/transfer/NoteBundle.ts` fa lo zip, il `.md` con accanto
  `img/`, collegate con riferimenti Markdown relativi, come l'export di Notion e una cartella di Obsidian. Il commento
  della larghezza non va nell'export. Quelle che qui non ci sono si chiedono all'account; se una manca, lo si dice.
- **Immagini delle note** (23 novembre): una riga `![parole](img/<sha256>.webp)` è un'immagine larga quanto la pagina,
  nello spazio che la sua misura tiene, con le parole sotto. Il browser tiene quelle che ha (Cache Storage); quelle che
  non ha si chiedono allo spazio della nota su Pallino Cloud, si mostrano solo se i byte sono quelli che il nome dice,
  e si tengono. Una che l'account non ha ancora è il suo spazio, «On its way from Pallino Cloud», richiesta ogni
  mezzo minuto mentre la nota è aperta. Le schede la dicono con le sue parole; la stampa mette quelle già mostrate.
- **Chiavi API** (23 novembre): Profilo → Pallino Cloud → *API keys…*, come sul telefono (vedi «Pallino Cloud»).
- **Progetto di una nota** dal suo menu, fra quelli del suo spazio o nessuno.
- **Ricerca**: Invio apre ciò che risponde alle parole scritte, anche appena digitate; prima, con la ricerca nel
  worker, poteva aprire un risultato delle parole di prima, o nessuno.
- **Telefono, spazi e note lunghe** (23 novembre, sera). Sul telefono conta la rapidità, qui il metodo: due sezioni
  (Tasks e Notes), le liste e i bookmark come filtro delle note (tolti il 20 dicembre), gli spazi in un
  selettore (`ui/shell/SpaceSelector.svelte`), che resta quello scelto sulle pagine che non ne dicono uno. Fino a 860 px
  (`ui/phone.svelte.ts`) la cornice è quella dell'app Android: `BottomNav`, il + (`routes/+layout.svelte`), i dialoghi
  come fogli o pagine (`Dialog`, `full`), la barra in alto fissa col titolo (dal 20 dicembre; prima la testata si chiudeva,
  `titleGone`). Il `theme-color` segue la testata.
  Safari copre la pagina con la tastiera invece di accorciarla: la cornice prende ciò che resta (`--app-height`).
- **Il menù laterale del telefono** (23 novembre, dopo le prove di un amico che preferiva la gerarchia di prima): fino a
  860 px gli spazi e i progetti stanno in `ui/shell/SpaceTree.svelte`, dentro `SideMenu.svelte` (un `<dialog>` nativo:
  Esc e Indietro del telefono lo chiudono, come un tocco fuori, un dito verso sinistra o un collegamento scelto), con il
  Profilo in fondo; i progetti non sono più anche sotto la testata. In basso restano solo Tasks e Notes; nella testata
  (`PageHeader`) ci sono il pulsante del menù, i pulsanti della pagina (i filtri), la ricerca e ⋯ (`MoreMenu`), negli
  stessi posti in ogni pagina (dal 3 dicembre: prima ⋯ c'era solo in Tasks e Notes, e da Pomodoro, Trash, Spaces e
  Profilo non si arrivava agli altri due). ⋯ ha ciò che la pagina dà in più (`more`: le altre viste di Tasks, Import,
  Templates e Archive di Notes), poi Pomodoro e Trash, tranne quella in cui si è. Sul computer il selettore in
  cima alla barra (`SpaceSelector`) resta, ed è solo suo; con tutti gli spazi la barra ha lo stesso albero, con uno
  spazio i suoi progetti. Lo spazio del selettore (`selector.space`) è altra cosa da ciò che la pagina mostra: con tutti
  gli spazi resta così mentre l'albero sceglie (e così si riapre), con uno spazio segue quello mostrato
  (`routes/+layout.svelte`).
- **Inbox di uno spazio** (23 novembre): ciò che non è in nessun progetto, come un progetto vuoto (`Scope.inbox`,
  `?noProject=1`, che nelle note di tutti gli spazi resta un filtro). Ciò che si scrive lì non ha progetto.
- **La pagina degli spazi** (23 novembre): `ui/spaces/SpacesScreen.svelte` (`/spaces`), fuori dal Profilo. È una pagina e non
  una finestra: i messaggi con Undo le stanno sopra, e sul telefono Indietro la lascia. Un nome non accettato (vuoto, o di
  un altro) torna quello di prima. I luoghi noti non si cambiano più dal web: quelli che ci sono valgono ancora.
- **Add nello spazio e nel progetto mostrati** (23 novembre): si vedono e si cambiano nella sua testata; un `&progetto`
  scritto vince. Una bozza lasciata tiene i suoi finché è riaperta sulla stessa pagina, altrove prende quelli di lì.
- **La barra dell'editor** (23 novembre): `ui/notes/FormatBar.svelte` sotto il testo, su `logic/notes/format.ts` (puro,
  con i suoi test), che riceve solo le righe toccate e restituisce una modifica sola, un passo di Ctrl Z. I segni sono
  quelli di Pallino (`_` è sottolineato). Un clic non toglie il fuoco all'editor, né la tastiera al telefono.
- **Immagini dal web** (23 novembre), come `data/attachments` e `data/blobs` del telefono. `ImageReduction` le riduce
  (WebP; in Safari, che non lo scrive, JPEG, o PNG se c'è trasparenza), `BrowserAttachmentRepository` le tiene in Cache
  Storage con la riga in `attachments`; `note_attachments` segue il testo a ogni scrittura (`codecs.ts`). `BlobTransfer`
  manda ciò che il suo space non ha (`SqliteSyncStore.uploads`): un secondo dopo, e dopo ogni sync, così di solito prima
  del testo, che riposa 15 s; ciò che il server dice mancante (`missing_blobs`) riparte, ciò che rifiuta no. Una aggiunta
  qui non è mai presa per una che l'account deve dare (`picturesCame`). Quelle che nessuna nota mostra più se ne vanno
  dopo 3 giorni, e tutte con Erase.
- **Il titolo scorre con la nota, e il testo arriva in fondo** (23 novembre, notte). Leggendo, il titolo è in cima a ciò
  che `NotePreview` scorre (`head`; la lista virtuale parte sotto di lui, `scrollMargin`); scrivendo, a scorrere non è più
  CodeMirror ma ciò che ha intorno (`.write`, `data-scroller`), titolo compreso: l'editor è alto quanto il testo e disegna
  lo stesso solo le righe in vista. Edit, Done e la barra galleggiano sul fondo, e il testo va sotto di loro; la riga che
  si scrive resta sopra (`scrollMargins`). Quando è stata modificata si legge sotto il titolo.
- **La nota che tornava indietro mentre si scriveva** (23 novembre): dopo il salvataggio il modello lasciava la bozza
  prima che il database la restituisse, e se il momento della modifica (`observeEdits`) arrivava prima della nota il
  testo tornava un istante quello vecchio; l'editor lo prendeva, lo salvava come scritto lì, e i due testi si
  scambiavano ogni 350 ms: il cursore in due punti, e le ultime parole perse. Visto su Chrome per Android, più lento.
  Ora la pagina mostra ciò che sta salvando finché il database non lo ha, poi lo tiene come nota
  (`NoteViewModel.flush`); ciò che arriva da altrove non si salva come scritto qui, e cambia solo ciò che differisce
  (`codemirror.ts`, `fromElsewhere`). `NoteViewModel.test.ts` ha un database che risponde quando vuole il test.
- **Dove si era rimasti e la timeline** (23 novembre): `ui/notes/notePlace.ts` tiene cursore e riga in cima delle ultime
  300 note in `localStorage` (righe e un'impronta della riga del cursore, mai le parole), ritrovando la riga se il testo
  è cambiato; `logic/notes/outline.ts` legge i titoli fuori da codice e formule, `NoteTimeline.svelte` li mostra.
- **Le note si aprono sempre a pagina intera**. La lista porta direttamente a `/note/…` e mantiene filtri e posizione
  al ritorno. Il pulsante Indietro usa la cronologia se `page.state.fromNotes` è attivo. I link aperti direttamente
  hanno come destinazione di ritorno l’elenco. I vecchi link con `?with=` aprono la nota principale.
- **Scrittura in Live**. Durante il trascinamento CodeMirror mantiene la formattazione delle righe, così le parole
  restano sotto il puntatore. Il titolo e il corpo di un callout fanno parte del testo modificabile. Solo i prefissi
  e l’eventuale corpo ripiegato sono nascosti. La larghezza di un’immagine è una percentuale salvata nella riga
  Markdown. Il trascinamento genera una sola modifica alla fine, annullabile con `Ctrl Z`.
- **La barra laterale si chiude** (24 novembre): il suo pulsante, o `B`, la riduce a una striscia di 56 px
  (`pallino.sidebar` in `localStorage`); col puntatore sulla striscia compare sopra la pagina, e il pulsante la riapre.
- **Diagrammi** (25 novembre): un blocco ```` ```mermaid ```` è disegnato, come sul telefono. Il contratto è
  `docs/DIAGRAMS.md` dell'app Android (branch `feature/mermaid-diagrams`): stesso file di Mermaid 11.17.2, stesse opzioni e
  stessi colori (`logic/notes/diagrams.ts` e `diagramTheme.ts`; `diagrams.test.ts` ha i casi di `DiagramsTest.kt` e
  l'impronta del motore). Il motore (`ui/notes/diagrams.ts`) si carica al primo diagramma e se ne va dopo 30 s senza; sta
  nella cache del service worker (3,6 MB, riscaricati solo se cambia versione), così anche il primo si disegna offline.
  Un diagramma è testo di chiunque condivida uno spazio: Mermaid non lavora nella pagina dell'app ma in un iframe
  nascosto, con una CSP sua che ammette quello script (per impronta) e nessuna rete, e ciò che ne esce si mostra come
  immagine (`<img>`), mai come HTML. L'iframe è `srcdoc`, perché pallino-cloud manda `X-Frame-Options: DENY`; lo script
  ci entra come testo e non con un indirizzo, perché in Firefox la CSP ereditata rifiuta l'indirizzo quando risponde il
  service worker: per questo la sua impronta è anche in `vite.config.ts`. Per aggiornare Mermaid: il file, il suo
  nome in `ui/notes/diagrams.ts`, l'impronta in `logic/notes/diagrams.ts` e in `vite.config.ts`, con l'app Android.
- **Ciò che il telefono aveva di nuovo** (25 novembre, dal `dev` Android `678e5dd` e dal branch `feature/daily-timeline`
  `db4a00a`): ogni modulo è il port di quello Kotlin, con i casi dei suoi test.
  - **Low colour di suo**: `lowColour` manca = sì, come su Android; nel Profilo l'interruttore è *High colour*. Chi usava già
    il web resta com'era: ogni modifica alle impostazioni scriveva anche quelle non scelte, quindi il suo `lowColour=false` è
    salvato e non si distingue da una scelta. Ora `SqliteSettingsRepository.update` scrive solo ciò che cambia.
    `data-colour="low"` è già in `app.html`, così la prima immagine non è quella sbagliata.
  - **Icone degli spazi**: `ui/theme/spaceShapes.ts` (gli angoli come `androidx.graphics.shapes`, in archi SVG) e
    `ui/spaces/SpaceIcon.svelte`, al posto dei pallini e delle iniziali nella barra, nel selettore e in Spaces.
  - **Filtri salvati**: `data/settings/SavedNoteFilters.ts`, sotto la chiave del telefono (`savedNoteFilters`), quindi nei
    backup; non si sincronizzano, come le altre preferenze. Una chiave che questo web non conosceva già restava nei backup.
  - **Pomodoro** (`/pomodoro`): non c'è Focus, quindi ha la sua voce: dal 2 dicembre una riga larga sotto Tasks e Notes,
    come loro ma più bassa, del colore della fase mentre va (il rosso del focus, il verde della pausa, come la pagina;
    una sfumatura di questo se fermo) e con quanto manca. In alto nella pagina, nella riga dei chip, i preset
    (`POMODORO_PRESETS`, per ora nel codice: 15/3, 25/5, 50/10, 90/15), che cambiano le due durate insieme; spenti
    mentre va, come − e +. Solo sul web. Il timer sta in `localStorage` come istanti assoluti
    (`BrowserPomodoroRepository`), uguale in tutte le schede con l'evento `storage`; la fine la dice la scheda leader
    (`ui/notify/pomodoroEnds.ts`), una volta. Con Pallino chiuso non suona niente: servirebbe il Web Push (fase 4).
  - **Timeline** (`/timeline`): `logic/timeline/dayPlan.ts`. Non è la timeline di una nota (`NoteTimeline`, i suoi titoli).
  - **Calendar** (vista di Tasks sul computer): `logic/calendar/calendar.ts`, `ui/calendar/`.
    Su Android è ancora in un branch, sperimentale.
  - **QR degli inviti**: `logic/sharing/qrCode.ts`, senza librerie, come il telefono; sempre nero su bianco.
  - **Import da Notes** (⋯): nello spazio mostrato; con tutti gli spazi, in quello di Add.
  - Lasciati fuori: i sondaggi (su Android e sul server sono solo in `feature/polls`), Testo da una foto, Hop e lo switcher
    (Labs), Skip della review (con Focus), Material You.
- **Si scrive solo su Add** (26 novembre): il campo sopra le task non c'è più; `A` in Tasks, `N` ovunque e `?add=1` aprono
  Add per una task. Ciò che quel campo aveva in più è passato in Add: i suggerimenti dopo `&` (i progetti dello spazio) e
  `@` (tu e le persone dello spazio), sotto il campo; `Tab` scrive quello scelto, `↑` `↓` scelgono, e `Invio` prende un
  suggerimento solo se scelto con le frecce, così una task con un `&progetto` nuovo si aggiunge ancora con `Invio`.
  - **Comandi di Add** (`logic/add/AddCommands.ts`, puro, con i suoi test): `/` o `\` all'inizio di una parola, poi il nome
    di uno spazio, porta Add in quello spazio (nel suo Inbox); gli spazi compaiono sotto il campo mentre si scrive, il
    primo già scelto, e uno spazio dopo un nome che solo uno spazio ha basta. `tt` e `nn` da soli e seguiti da uno spazio
    fanno di Add una task o una nota: ciò che era scritto va nell'altro tipo. `Backspace` subito dopo, o *Undo*, rimette
    le due lettere; rimesse, restano parole. `nn` vale nel campo della task, `tt` all'inizio del testo di una nota, di
    qualunque lunghezza (dal 20 dicembre; prima solo in una nota di una riga): le sue righe diventano una sola nel campo
    della task, e più avanti nel testo `tt` resta una parola (anche "tt" per "tutti"). Non in Add aperto da una nota, che
    resta nel suo spazio e progetto. `3/11`, `and/or` e i percorsi non sono comandi.
  - **La guida di Add** (`ui/add/AddGuide.svelte`, la (i) nella testata di Add o `Ctrl /`): la racconta Pallino
    (`ui/components/Mascot.svelte`: la mascotte dell'app Android, `pallino_thinking_head.xml` e
    `pallino_thinking_animated.xml`, cioè la testa del logo senza lo sfondo e cinque pallini che ne escono nel colore dello
    spazio, con gli stessi tempi e le stesse traiettorie; compare, e con *reduced motion* i pallini stanno fermi dove li ha
    l'immagine ferma del telefono). Dice i comandi, con la scorciatoia
    più corta di ogni spazio dell'utente (`/u` per University), ciò che una task legge (con un esempio colorato e le parole
    in italiano) e i tasti.
  - **Una task senza persona è tua**, come sul telefono (`DataEditor.addTask`): `SqliteTaskRepository.add` mette `me` a
    quelle che non dicono per chi sono, anche alle sottotask. Add lo dice con un chip tenue *You* accanto a ciò che legge.
- **Promemoria solo delle tue task** (26 novembre): `logic/tasks/reminders.ts` (`alarms`) suonava per ogni task aperta,
  anche per quelle che uno spazio condiviso assegna a un altro. Ora, come sul telefono (`Reminders.kt`, `isYours` in
  `People.kt`, portato in `logic/tasks/people.ts`), solo per le tue e per quelle di nessuno; quelle di un altro le ricorda
  a lui, sul suo telefono o computer. Il caso è quello di `ReminderTest.onlyYoursAndNobodysGoOff`, e
  `tests/reminders.spec.ts` lo prova dal Profilo con le notifiche del browser. Il `push` del service worker (fase 4) non
  ha ancora un'iscrizione: quando ci sarà, sarà il server a mandare solo i tuoi.
- **Il tasto destro** (27 novembre): su una task o sulla scheda di una nota, ciò che vi si può fare senza aprirla. Il menu
  (`ui/components/ContextMenu.svelte`) parte dal puntatore, e dall'altra parte dove la finestra finisce; ha la tastiera
  (frecce, `Esc`) e la restituisce dov'era; un clic fuori, uno scorrimento o un comando lo chiudono. La riga o la scheda
  di cui è resta segnata finché è aperto. Con `Shift` o su parole selezionate resta il menu del browser. Sul telefono è
  la pressione lunga (vedi sotto).
  - **Task**: Edit, Complete o Reopen, In progress; il giorno (Today, Tomorrow, Next week, No date) e la priorità in
    righe di chip; Assign to, con le persone dello spazio; la sua nota; Delete. Un'abitudine prende il nuovo giorno come
    quello della sua regola, e una task rimandata a un giorno dopo oggi non è più in corso (`logic/tasks/tasks.ts`,
    `plannedOn`, con i suoi test).
  - **Note**: Open ed Edit a pagina intera, Open in a new tab; Pin, Archive, Save as template (Use this template per un
    template); Delete, che chiede prima, con Undo.
- **In High colour** la nota usa lo sfondo neutro della pagina. Un bordo di 3 px riprende il colore dello spazio.
- **La cornice di tutti gli spazi** (27 novembre, High colour): con *All spaces* la cornice passa per i colori degli
  spazi, nell'ordine delle loro tinte, come il loro pallino (`ui/theme/palettes.ts`, `spectrumStyle`): sul computer una
  sfumatura scura di ciascuno, come la cornice di ogni spazio; sul telefono i loro colori, come le testate. È dipinta
  fissa alla finestra (`--frame-paint` in `app.css`), così la barra laterale sopra la pagina la continua; ciò che vi sta sopra è più chiaro, perché la sfumatura si veda.
- **La board delle task** (27 novembre, sul computer e sul telefono): *List | Board* nella testata di Tasks (`V`; sul
  telefono in ⋯) mostra le task in colonne, come una kanban; *Group by* sceglie le colonne (dal 2 dicembre un chip con la
  sua lista, `ui/components/ChoiceMenu.svelte`, nella riga dei chip: non più una riga sua, che rendeva l'intestazione
  più alta di quella della lista). La scelta resta sul computer
  (`pallino.taskView`, `pallino.taskBoard` in `localStorage`, come *di lato* e *al centro*). La logica è in
  `ui/tasks/taskBoard.ts`, con i suoi test; le colonne in `TaskBoard.svelte`, le schede in `TaskCard.svelte`.
  - **Colonne**: per *stato* To do, In progress (iniziata a mano, o la sua ora è venuta) e Completed; per *data* No
    date, Overdue, Today, Tomorrow, Next 7 days, Later (Overdue, ed Earlier per le completate di giorni passati, solo
    quando hanno qualcosa); per *priorità* Urgent, High, Medium, No priority; per *progetto* No project e i progetti
    degli spazi mostrati (con *All spaces* il nome dello spazio accanto, la colonna nei suoi colori); per *persona* You,
    le persone degli spazi, chi non c'è più ma ha ancora task, Nobody; per *spazio* (solo con *All spaces*) gli spazi.
  - **Le schede**: ogni task che passa i filtri, anche una sottotask, con il titolo della genitrice sopra; una genitrice
    conta le sue (`1/3`). Ciò che la colonna dice già non è ripetuto. In una colonna per giorno e ora, quelle senza data
    in fondo, poi per priorità; le completate dalla più recente. Una colonna disegna le prime 6 schede, che la
    riempiono, e altre 12 quando la si scorre vicino alla fine (il pulsante *Show 12 more* in fondo si preme da sé
    entrando in vista, una colonna per frame); le schede sono fatte solo per le task disegnate.
  - **Filtri**: quelli della lista (Today, Next 7 days, Assigned to me, Filters); per stato *Hide completed* non conta,
    perché le completate sono una colonna.
  - **Spostare** una scheda in un'altra colonna (trascinandola, o con *Move to* del tasto destro) la cambia: stato,
    giorno (Today, Tomorrow, Later = fra una settimana, No date, come *plannedOn* del tasto destro), priorità, progetto,
    persona, spazio (senza progetto, genitrice e nota, come nell'editor). Completed la completa con le domande di
    Complete (le sottotask aperte), un'abitudine va alla data seguente. Ogni altro spostamento ha Undo, che rimette
    anche le sottotask. Non si può mettere una task fra le Overdue, fra le Earlier o in Next 7 days (sono più giorni),
    in un progetto o a una persona di un altro spazio, un'abitudine senza data, né in To do una task la cui ora è già
    venuta (sarebbe in corso lo stesso): quelle colonne si spengono mentre la si trascina, e *Move to* non le ha.
  - **Tastiera**: `J`/`K` o le frecce su e giù per la colonna, `←`/`→` alla colonna accanto che ha schede; gli altri
    tasti di Tasks (`X`, `E`, `T`, `Delete`, `Esc`) come nella lista. La pagina della task di lato o al centro, come
    nella lista.
  - **Col mouse** il trascinamento è quello del browser (HTML5). **Col dito** (`pointer: coarse`) una pressione lunga
    su una scheda apre il suo menu, con *Move to*; se poi il dito si muove, il menu se ne va e una copia della scheda lo
    segue, la pagina non scorre, la board va di lato vicino ai suoi bordi, e lasciandola sopra una colonna ci va (come
    il menu contestuale e il trascinamento di iOS). `tests/board.spec.ts` e `tests/long-press.spec.ts` lo provano su
    Chromium e Firefox.
- **Il bordo della task aperta** (27 novembre): al centro, sopra la pagina scurita, la scheda ha un bordo di 3 px nel
  colore del suo spazio (grigio in Low colour), come una nota; di lato il bordo è più marcato, come quello delle schede
  della board. In tema scuro si confondeva con lo sfondo dietro.
- **La pressione lunga** (27 novembre, sul telefono): su una riga di Tasks, una scheda della board o una scheda di Notes
  apre il menu del tasto destro, sotto ciò che si tiene premuto, con una breve vibrazione dove c'è
  (`ui/components/longPress.ts`). 450 ms fermi (10 px di tolleranza: di più è uno scorrimento); poi il dito è della
  pressione: la pagina non scorre e il clic che farebbe sollevandolo non apre la task. Il menu del browser (Android) e il
  callout di iOS non vengono su quelle righe e schede. Delle note: Open ed Edit aprono la sua pagina, come un tocco;
  niente *Open in a new tab*.
- **La nota aperta sul telefono è sul grigio** (27 novembre, High colour): non più nel colore pieno del suo spazio da
  bordo a bordo, che era troppo acceso, ma come sul computer (`data-quiet`): il grigio della pagina, il titolo
  nell'inchiostro dello spazio, il suo pallino, Pin ed Edit nel suo colore, e una fascia di 4 px in alto, sotto la barra
  del browser nello stesso colore.
- **Esc e un dialogo riaperto subito** (27 novembre): `Esc` chiude il `<dialog>` del browser subito, ma l'evento `close`
  arriva un attimo dopo; chi lo apre lo sapeva solo allora. Aperto di nuovo in quel momento (`Ctrl /` in Add, appena
  chiusa la sua guida) restava chiuso. Ora lo dice l'evento `cancel`, che arriva subito (`ui/components/Dialog.svelte`).
  Il test della guida di Add falliva così una volta su cinque; ora 60 su 60.
- **Le icone si copiano** (27 novembre): ogni icona (`ui/components/Icon.svelte`) legge i suoi tracciati una volta e
  poi li copia (`cloneNode`), invece di farli rileggere al browser da una stringa (`{@html}`) a ogni icona disegnata. Lo
  stesso DOM; nel profilo della board era la funzione più costosa.
- **Live come Obsidian, la Timeline divisa, il to-do fra le liste** (2 dicembre): vedi *Live, il lucchetto e l'editor a
  parte* e *Timeline* qui sotto. La barra dell'editor ha il to-do come prima voce del menu delle liste (*To-do list*,
  `- [ ]`), con puntate e numerate, e il menu è acceso anche su un to-do. I pulsanti di `EmbedPanel` hanno un bordo e,
  in tema scuro, il testo `--on-accent` sul pulsante pieno (era chiaro su chiaro).
- **Due test della nota** (2 dicembre), che fallivano già su `851d97b`: *Rename* (`tests/app.spec.ts`) apriva *Gift ideas for
  Marta* come una lista, ma nel demo è una nota (ora crea una lista da Add); `tests/places.spec.ts` cercava il titolo
  nell'anteprima, che dopo *Rename* è scorsa oltre e disegna solo ciò che è in vista (ora lo legge nella timeline della
  nota).
- **La vista rapida su Firefox** (2 dicembre): con una nota nella vista rapida, la finestra stretta come un telefono
  la apre come pagina sua; su Firefox una parte della vista la rileggeva uscendo, quando non c'era più, e la pagina si
  fermava sulla lista (`NotesScreen.svelte`, `shownId`). Fallivano anche, dall'allineamento a 0.22, il test di Add sul
  telefono (lo spazio e il progetto sono ora i pulsanti della barra) e quello delle immagini col .zip (dopo *Erase* la
  nota si apre per scrivere: il test la chiude col lucchetto).
- **Il JavaScript iniziale sotto i 200 KB di nuovo** (2 dicembre): con l'allineamento a 0.17-0.22 era a 203 KB
  (`main` 178,7). L'editor di una tabella (`EmbedPanel.svelte`, ora solo tabelle: codice, diagrammi e formule non ci
  passano più, e non porta più con sé `math.ts` e `diagrams.ts`) si carica quando se ne apre una; i coriandoli e i razzi
  (`confetti.ts`) alla prima task fatta (`ui/components/celebrate.ts`), la Timeline quando la si sceglie. 194,2 KB.
- Esclusi su richiesta: la pagina **Focus** e le funzioni **AI** (sul dispositivo e nel cloud), tranne **Tidy** (10 dicembre, sotto).

## Un Pallino più semplice (20 dicembre 2026)

- **Il core Kotlin al posto del codice Svelte** per ciò che è già migrato del tutto: Add, ricorrenze, abitudini,
  promemoria e scadenze passano solo da `logic/core` ([CORE-KOTLIN.md](CORE-KOTLIN.md)); Tidy resta in TypeScript.
- **Niente bookmark e niente liste come tipo**: Add fa task e note (`tt`, `nn`), Notes non ha più schede di tipi
  (`/bookmarks` e `/lists` non ci sono più), il vecchio formato `type: list` non si legge più. `NoteType` è
  `note | template`; ciò che arriva dal telefono con un altro tipo è una nota. I link nel testo di una nota restano link.
  Le tabelle del worker (`web_note_previews`, `note_filter_tags`) si rifanno una volta senza il tipo.
- **Le cartelle di uno spazio**: *All projects* mostra l'Inbox e i progetti come cartelle (nome, numero di note, i primi
  titoli), e da lì le loro note; ⋯ → *Show all notes* torna all'elenco di tutte, e la scelta resta in questo browser
  (`pallino.notesFolders`, `ui/notes/noteFolders.svelte.ts`). Con un filtro attivo si vedono le note.
- **I filtri salvati si cambiano da *Filters***: sopra l'elenco restano solo come chip da applicare; nel pannello
  *Filters* in alto si salvano, si rinominano e si eliminano (con Undo). La vista delle task (List, Board, Calendar,
  Timeline) si sceglieva dal ⋯ della testata; con l'interfaccia a cartelle, sotto, ha le sue schede (`TaskViews.svelte`).
- **Telefono**: la barra in alto è fissa, col titolo e il sottotitolo piccoli, come l'app Android; niente titolo
  grande che si chiude scorrendo (`PageHeader.svelte`, sparito `titleGone`). Solo Profile tiene il suo avatar sopra.
- **Callout in Live**: mentre lo si scrive, il callout mostra i suoi `>` allineati, senza icona; l'icona e il titolo
  disegnati tornano quando il cursore esce.
- **Proporzioni del Markdown**, confrontate con Notion, Obsidian e Bear: su un testo di 17 px i titoli sono 30, 24 e
  20 px (in Notion 30, 24 e 20 su 16 px; in Obsidian 28,8, 25,6 e 22,8), il codice 13,6 px come in Notion, l'interlinea
  1,55 fra Notion e Obsidian (1,5) e Bear (1,7). Restano così.

## L'interfaccia a cartelle (20 dicembre 2026)

Dal branch `experiment/filesystem`: Pallino si attraversa come un file system, e da qui in poi l'interfaccia segue
questa direzione. Fatto:

- **La barra del percorso** (`ui/shell/WorkspaceBar.svelte`, in testa a ogni pagina, anche da `PageHeader.svelte`) al
  posto della barra laterale (`Sidebar`, `SpaceTree`, `SpaceSelector`, `SpaceMenu` e `SideMenu` del telefono tolti, con
  `pallino.sidebar`): `~ / tasks / Spazio / Progetto / nota`, ogni parte un link; la freccia (`Alt ↑`) sale di un livello;
  la matita, o `Alt L`, apre `FolderInput.svelte`, dove si scrive un percorso (`~/notes/University/Thesis/`, anche
  `~/spaces/`, `~/profile/`, `~/trash/`) con i suggerimenti. A destra la sezione sorella nello stesso posto
  (Tasks ⇄ Notes), Search e il profilo.
- **La ricerca nella barra** (`ui/search/SearchInput.svelte`, da `SearchDialog.svelte`, tolto): `/`, `Ctrl K`, o `Tab`
  con niente selezionato nella pagina; filtri per tipo e per spazio, che restano per la visita (`ShellViewModel`,
  `searchType` e `searchSpace`); `Tab` dentro la barra passa fra ricerca e percorso, ciascuno con ciò che vi era scritto.
  Da un pulsante `Tab` va avanti come ovunque: prima riapriva la ricerca anche dalla matita, e la tastiera non usciva
  più dalla barra.
- **Home** (`routes/home`, `G H`): le task di oggi (si completano lì, con Undo), le note recenti
  (`ui/notes/recentNotes.ts`, per data di modifica) e le cartelle Tasks, Notes e Spaces. Sul telefono è la prima voce di
  `BottomNav`.
- **Le cartelle** (`ui/shell/WorkspaceFolders.svelte`): spazi e progetti sotto la testata di Tasks e di Notes, col loro
  numero; ciò che di uno spazio non sta in un progetto è *Loose* (prima *Inbox*, nome che resta ai giorni senza data
  della lista).
- **Tasks**: la testata è `TaskHeader.svelte`, con le viste in schede (`TaskViews.svelte`); una task si apre in
  `TaskPanel.svelte`, sopra l'elenco, anche dal blocco di una task in una nota (dal 20 dicembre, `97ba27d`, senza il
  pannello di prima).
- **Spaces** (`/spaces`, `S`): l'elenco degli spazi con task e note; uno si apre, si modifica, si elimina. L'ordine si
  cambia nell'elenco, con la maniglia a destra di ogni riga: trascinata, o ↑ e ↓ su di lei (come gli elementi di un
  elenco in una nota); la scheda di uno spazio non ha più le frecce su e giù. L'elenco mostra subito l'ordine nuovo e
  scrive le mosse una dopo l'altra (`SpaceRepository.move`), finché gli spazi letti non arrivano in quell'ordine.
  `SpaceRepository.add` aspetta che il nuovo spazio sia fra quelli correnti, così si apre subito.
- **Il titolo di una nota** (`NoteLanguage.leadingH1Title` e `followedH1`, `NoteViewModel`, `SqliteNoteRepository`):
  un `# titolo` sulla prima riga è il nome della nota, e lo segue; un nome dato con *Rename* al posto del titolo resta
  (prima il tasto dopo lo riportava al titolo). Senza titolo iniziale il nome salvato resta anche se il testo cambia
  (*New note* è il nome di una nota non ancora scritta, che il testo sostituisce); un nome vuoto torna dal testo. Sul
  telefono, oggi, il nome segue il testo finché coincide con la sua prima riga (`NoteTitle.kt`): da allineare.
- **La ricerca delle note** va nell'ordine della lista, archiviate in fondo, senza le fissate prima: l'indice
  `web_notes_found` diventa `web_notes_by_position`; quello vecchio si toglie all'apertura dai database che lo hanno.
- **Le task di una nota**: *Attach task* offre solo quelle dello spazio e del progetto della nota (o fuori dai
  progetti, per una nota fuori dai progetti); Add aperto da *New task* tiene spazio e progetto della nota, e nemmeno
  `/spazio`, `&progetto` o Tidy li cambiano. Sul telefono una pressione lunga sul blocco apre il suo menu.
- **La maniglia per spostare** (`ui/notes/moveHandle.ts`, `logic/notes/noteParts.ts`, solo sul computer): a sinistra
  del paragrafo, dell'elenco o della selezione sotto il puntatore, si trascina; le parti si leggono una volta per
  versione del testo, al primo passaggio del puntatore. Gli elenchi numerati si rinumerano (`NumberedList.kt`, nel core condiviso),
  e una voce trascinata in testa tiene il numero di partenza.
- **Manage list** al posto della pillola alla fine di un elenco in Live: nel menu *Lists* della barra e nel menu del testo.
- **In pausa**: il Pomodoro (`POMODORO_ENABLED` in `navigation.ts`: niente route, scorciatoie né avvisi; `/pomodoro`
  porta a Home; i suoi test si saltano) e il calendario di Tasks (`CALENDAR_ENABLED`, accanto: sul computer le viste
  sono List e Board; `?view=calendar`, `?view=timeline`, `G D` e una vista salvata mostrano la lista; `CalendarScreen` e
  `calendar.spec.ts` restano, saltati, con un test che controlla che non si veda); sul telefono la board e la Timeline
  (`PHONE_TASK_VIEWS_ENABLED`: la lista sola, senza schede, e `?view=` mostra lei; `timeline.spec.ts` saltato, con un
  test della lista sola). Con le due pause `G D` non fa niente e non è fra le scorciatoie.

## Il telefono come l'app, e Home da scegliere (21 dicembre 2026)

La vista sotto gli 860 px prende la forma dell'app Android (`ui/workspace`, `ui/home`, `ui/search`). Quella grande è la
stessa di prima, confrontata schermata per schermata con la build precedente (chiaro e scuro, 1280 e 900 px, e i tre
temi); di nuovo ha solo la scelta di ciò che Home mostra. Fatto:

- **Il percorso** (`ui/shell/PhonePath.svelte`, dentro `PathField.svelte`): un solo campo, nel colore dello spazio, che
  fa da titolo della pagina; le parti prima dell'ultima sono link, e si stringono a icone quando non ci stanno. Un tocco
  altrove apre **Go to folder** (`GoToFolderSheet.svelte`): i posti di Pallino e le cartelle della sezione da cui lo si
  apre (`places.ts`, con i suoi test), filtrati da ciò che si scrive; la tastiera aspetta un tocco sul campo. Il foglio
  si carica solo su un telefono. Una nota ha una barra sua (`PhoneNoteBar.svelte`): indietro, la cartella, le azioni.
- **Una trascinata verso il basso** di 72 px dalla cima di una pagina apre lo stesso foglio (`pullDown.ts`; non in una
  nota). Si spegne da Profile, *Navigation*: chiave `pullToSearch`, quella del telefono.
- **La ricerca è una pagina** (`/search`, `ui/search/SearchScreen.svelte`), uno dei posti del percorso: niente lente
  nelle altre. Le parole restano nell'indirizzo (`?q=`) quando si apre un risultato. La logica è in comune con la barra
  del computer (`useSearch.svelte.ts`); su una finestra larga `/search` porta a Home.
- **Home** (`ui/home/PhoneHome.svelte`): Overdue, Today, Coming up, Recent notes e, a scelta, Notes to finish, cinque
  righe al massimo ciascuna (`logic/tasks/homeTasks.ts`). *Choose what to show* le accende e le spegne.
- **Home del computer** (`HomeScreen.svelte`) si sceglie allo stesso modo, con le cartelle in più: le task a sinistra e
  le note a destra; se resta un solo tipo, le parti si alternano fra le due colonne. Le due scelte sono separate
  (`data/settings/HomeSections.ts`): il telefono usa `homeSections`, la chiave di Android, che un backup porta con sé; il
  computer `homeSectionsDesktop`, così un backup del telefono non cambia la Home grande. Ciò che solo Android ha
  (Pallino, le scorciatoie, Focus) resta scritto nella chiave e qui non si vede.
- **Tasks e Notes**: gli spazi e i progetti sono pillole che scorrono con la lista in Tasks e righe in Notes; i filtri
  dei giorni restano in vista, con *Overdue* (`?when=overdue`); le note sono schede con la data. Il **+**
  (`AddFab.svelte`) sta sopra l'elenco, in Home, Tasks e Notes.
- **La barra in basso**: un tocco sulla voce già aperta torna in cima, un altro esce dalla cartella.
- **Spaces**: un tocco apre lo spazio, l'ingranaggio le sue impostazioni.
- **Fireworks non c'è più** (richiesta), e con lui la cornice nei colori degli spazi (`data-colour`, `data-spectrum`,
  `spectrumStyle`): le regole del *low colour* sono ora quelle di base. Chi l'aveva scelto, qui o in un backup del
  telefono, dove il tema resta, ha Pallino (`readAppTheme`).
- **Il JavaScript iniziale** era salito a 201,4 KB: il foglio delle cartelle, la barra di una nota e i filtri di Tasks si
  caricano quando servono. 199,6 KB, al limite della soglia di 200.

## Icone dei progetti sincronizzate (17 dicembre 2026)

Come il telefono dalla 0.29 (`2930681` di pallino) con pallino-cloud 0.16 (migrazione 016): l'icona di un progetto
viaggia con lui quando il server annuncia `sync.project_icons` in `GET /v1/capabilities`, a prescindere dal protocollo.

- **Cosa va**: `ContentSync` mette `icon` nei progetti di `POST /v1/sync` solo con quella capacità (un server di prima
  rifiuta il campo anche `null`, quindi `requestBody` lo omette quando non c'è). La chiave vuota toglie l'icona; una
  chiave malformata (da un backup) non parte, perché non blocchi il progetto (`[a-z][a-z0-9_-]{0,31}`, come l'app).
- **Cosa arriva**: `SqliteSyncStore.takeProject` applica l'icona ricevuta, nelle pagine e negli esiti; un campo assente
  o `null` (un server o un progetto di prima) lascia quella scelta qui, anche se il nome cambia; una chiave che il web
  ancora non conosce resta nel progetto e si disegna come cartella. Un progetto cambiato di nuovo mentre era in viaggio
  non si fa riportare indietro dall'esito (`unchanged` confronta anche l'icona).
- **Cambiare la sola icona**, anche offline, è una modifica da inviare: il trigger `sync_project_update`
  (`data/local/syncMarks.ts`) la segna se nel `meta` c'è `sync_project_icons = 1`, che `startKinds` scrive per l'account
  a ogni sync, come `RoomContentSyncStore` sul telefono. Non riavvolge il cursore e non rimanda in blocco i progetti già
  sincronizzati: ognuno porta la sua icona alla prossima modifica. Cambio d'account, uscita, ripristino ed Erase la
  tolgono con le altre chiavi del sync (`SYNC_META`).
- Il database resta alla 16.

Verifica: test dello store (icona applicata, tenuta, tolta; capacità per account; esito superato da una modifica), dei
trigger e del formato; `cloud.test.ts` contro pallino-cloud `dev` (`ad0b3ae`, 0.16.0) su PostgreSQL 16, con un test
nuovo: due browser dello stesso account, l'icona creata, cambiata da sola e tolta da sola arriva all'altro. 9 test su
9. Contro un server senza la capacità (che quel test tratta: l'icona resta locale) non provato; il campo omesso è nei
test del formato.

## Allineamento con Android 0.23-0.28 (15 dicembre 2026)

Dall'11 al 15 dicembre l'app Android è passata dalla 0.22 alla 0.28. Confrontato il suo `CHANGELOG.md` (e i commit,
`v0.22.0..v0.28.0`) con il web, è stato portato tutto **tranne la struttura delle pagine** (0.26-0.27: la barra in alto
compatta, i titoli, le schede del telefono): su un computer c'è più spazio e le informazioni si mostrano in un altro
modo, e il web sul telefono non è la priorità. Restano, su richiesta, **Notes e Bookmarks separati** (le schede che il
web aveva già; il 20 dicembre i bookmark sono stati tolti del tutto, sopra) e l'**occhio della Timeline**. Focus resta
escluso. Fatto, ognuno col suo commit:

- **Checked to the bottom** (0.23, dati): nel pannello di una lista tiene le spuntate in fondo, da lì in poi, ovunque si
  spuntino (il pannello, una casella in Live, l'anteprima); la lista lo tiene in un commento sopra di lei
  (`<!-- pallino: done-last -->`), nascosto in Live salvo sulla riga del cursore (`logic/notes/noteLists.ts`, porto di
  `NoteLists.kt` con i suoi test).
- **Una lista di prima si salva come nota** (0.23, dati) alla prima apertura: il suo titolo un `#` sopra le sue voci
  (`listAsNote`, porto di `NoteTitle.kt`).
- **L'icona dei progetti** (0.25, dati): il database va alla **16** (`projects.icon`, lo schema Room copiato); la
  migrazione dà ai progetti l'icona che il loro nome suggerisce con una funzione SQL registrata nel worker
  (`pallino_project_icon`, `logic/projects/projectIcons.ts`, le parole inglesi e italiane del telefono). Le 24 icone sono
  i path di `Icons.kt`; un clic sull'icona di un progetto, nella sua scheda di Spaces, ne sceglie un'altra. Il backup la
  tiene in un campo suo; Pallino Cloud solo il nome, come il telefono (fino alla 0.29: sotto, «Icone dei progetti
  sincronizzate»).
- **AI, una sola scelta** (0.25): *Off*, *On the phone* o *Cloud* in Profilo, salvata in `aiMode` (e nelle chiavi che
  leggevano le versioni prima); *On the phone* qui è spenta, un computer non ha il modello del telefono; una chiave già
  salvata la fa *Cloud*. Tidy è in Add solo con l'AI nel cloud.
- **Task nelle note** (0.25, dati): una riga `[[ts:<id>|Titolo]]` è la task stessa (`logic/notes/noteTaskRefs.ts`,
  porto di `NoteTaskRefs.kt` con i suoi test; `ui/notes/NoteTaskBlock.svelte`), in Live (un widget a blocco con
  `atomicRanges`: il cursore non ci si ferma mai, `Backspace` e `Canc` accanto la tolgono) e nell'anteprima; il pannello
  (`NoteTaskPanel.svelte`) ha *Open* e *Take off the note*. *Tasks* nella barra: *New task* apre Add nello spazio e nel
  progetto della nota (`openAdd(…, forNote)`), *Attach task* cerca fra le aperte, *Make task* fa una task di ogni riga
  scelta con `TaskParse` e i tag della nota. `SqliteTaskRepository` rinomina i blocchi quando la task cambia titolo e li
  rifà to-do quando va nel cestino; spuntare un blocco spunta la task. Copia (`clipboardOutputFilter`), `.md`,
  `.pallino` e PDF li hanno come to-do, spuntati se la task è fatta.
- **Add** (0.27): `@` è una persona solo senza niente prima (*a@b.com* resta nel titolo); *next monday*, *lunedì
  prossimo* e *il prossimo lunedì* sono il giorno intero, mai oggi; *settimana prossima*; il 29/02 è dell'anno che lo
  ha. **La pagina di una task** dice la data una volta, e di una scaduta *Overdue · il giorno*.
- **La Timeline segue lo spazio o il progetto scelto, con l'occhio** (0.27): le task degli altri con un'ora restano
  sulla linea, sbiadite, non spuntabili né contate, e dicono *Overlaps* se si scontrano con una del piano da una parte o
  dall'altra (`logic/timeline/dayPlan.ts`, `elsewhere`, con i casi di `DayPlanTest.kt`); l'occhio mostra la giornata di
  tutti gli spazi, ricordato in `timelineShowAll`, e si spegne scegliendo un altro spazio o progetto.
- **Temi** (0.26-0.28): *Pallino* (carta e cacao, titoli in Literata, Inter), *Typewriter* (carta e inchiostro, iA
  Writer Quattro), *Dracula* con Alucard (0.28); ognuno chiaro o scuro. *Fireworks* è stato tolto il 21 dicembre.
  I neutri di `Themes.kt` sono variabili CSS per `data-app-theme` (`app.css`); la cornice in low colour ora è fatta dei
  neutri, così ogni tema la ha. *Material You* vuole i colori dello sfondo del telefono: qui non è offerto, e chi lo ha
  scelto là ha i colori di Pallino. Le chiavi sono quelle del telefono (`appTheme`, con `materialYou`, `colour` e
  `lowColour` per le versioni prima: *High colour*, che il telefono non ha più, diventa Pallino). Il **carattere delle
  note** (`noteFont`): quello del tema, System, Inter, Atkinson Hyperlegible, Literata o Quattro; il codice in
  JetBrains Mono, senza legature. I caratteri sono quelli di Fontsource (solo latin e latin-ext, caricati quando
  servono) e Quattro dai file del telefono, in WOFF2; Roboto non c'è più. Il tema e il carattere restano in
  `localStorage` per il primo disegno della visita dopo, prima di leggere le impostazioni.
- **L'icona Pop** (0.25): le icone di `pallino-icon/png/web`, e la mascotte con la testa dell'icona (ombra, occhi che
  guardano su, bocca piccola, guance).

- **Il JavaScript iniziale** era salito a 203,6 KB (da 195,9 di `dev`: le icone dei progetti nella barra, il menu
  *Tasks* della barra dell'editor, i temi). Ora Search, *New space*, le scorciatoie e la barra dell'editor in Add si
  caricano la prima volta che si aprono: 197,1 KB.
- Le soglie di prestazione (`@perf`) che falliscono qui falliscono anche su `dev` (in Firefox *frames while typing in
  150 KB* 134 ms qui, 117 su `dev`, oltre i 50; in Chromium *long task after a filter click* 55 ms): non vengono da
  questo allineamento.

Non portato: la **selezione di più note** e il loro *Pin* insieme (0.23), perché il web non ha ancora la selezione
multipla; *Size* tolto e gli orari degli spazi, del telefono; Focus.

## Le liste di una nota (11 dicembre 2026)

Da Android `dev` (`2f2b15c`, dopo 0.22, non ancora in una release): `feature/list-tools` e `feature/note-actions-menu`.

- **Manage list** è nel menu *Lists* della barra di formattazione e nel menu contestuale del testo in Live.
  Il comando appare quando il cursore si trova in un elenco con almeno due elementi o un to-do.
- **Il pannello della lista** (`ui/notes/ListPanel.svelte`, caricato al primo uso) scende dall'alto come quello delle
  tabelle: spunta, sposta un elemento con i suoi sotto-elementi trascinando la maniglia (o `↑`/`↓` su di lei, al posto
  di *Move up*/*Move down* di TalkBack), *Uncheck all*. I numeri restano dove erano scritti (`reordered`). Chiuso, la
  lista torna nel testo in un solo passo di Undo, solo se il testo sotto non è cambiato.
- **Pin e Archive nel menu ⋯** della nota, per primi (Pin non per una nota archiviata, nessuno dei due per un
  template); in alto restano il lucchetto e ⋯. Il *Pin* di più note selezionate del telefono qui non c'è: manca ancora
  la selezione multipla (sotto, *Cosa c'è sul telefono e non qui*).
- **Le liste non sono più un tipo** (richiesta, prima del telefono): Add non le fa più (né la scheda *List* né
  `ll`), e Notes non ha più la scheda *Lists* (né `G` poi `L`); `/lists` e `?kind=lists` portano a Notes, un filtro
  tenuto su *Lists* diventa *Notes*. Le liste che ci sono restano `type: list` nei dati, per il telefono, ma qui sono
  note: contano fra le *Notes* e si aprono come una nota (Live, modalità e *Rename* nel ⋯, niente titolo sopra né stile
  della lista); il loro titolo è il nome, come per una nota rinominata. Una bozza di lista rimasta in Add riapre come
  nota.

## Tidy (10 dicembre 2026)

Dal branch Android `claude/epic-carson-fmlywh` (fino a `867cfc7`, non ancora in una release): l'AI riordina una task
scritta in Add. Portati parola per parola il protocollo (`logic/tasks/TaskTidyProtocol.ts`, da `TaskTidyProtocol.kt`,
v2 con gli spazi), il confronto fra le due letture e la task che ne esce (`logic/tasks/Tidied.ts`, da `Tidied.kt` e
`TidiedText.kt`), con i casi dei loro test (`tidy.test.ts`). Differenze:

- **Solo nel cloud**: un computer non ha il modello del telefono, quindi Tidy usa Gemini o Mistral con la chiave
  dell'utente (sotto, *Due servizi nel cloud*).
- **Il pulsante è a schermo**, accanto a *Add task* (sul telefono un tondo accanto all'invio), sempre, anche senza
  chiave: premuto, dice dove metterla, con un link al Profilo. Sul telefono Android è il primo della barra e c'è solo
  quando l'AI è pronta. `Ctrl J` fa lo stesso.
- L'attesa (Pallino che pensa, *Cancel*) e l'esito (*Tidied · in University › Thesis*, *As written*) sono nella riga sotto
  il campo, non in un toast, che starebbe sotto Add. *Tidy as tasks are saved* usa invece il toast, con Undo.
- Le impostazioni hanno le chiavi di Android (`tidyOnSave`, `tidyAiWins`), quindi passano con i backup e la sync.
- **Caricato quando serve**: protocollo, prompt e Gemini (`data/ai/TidyTask.ts`) arrivano alla prima pressione di Tidy
  (`app.tidy()`); nella pagina restano la chiave e i messaggi (`data/ai/tidyProblems.ts`). Il JavaScript iniziale passa
  da 194,0 a 196,4 KB (201,4 caricandolo subito).

### Due servizi nel cloud (21 dicembre 2026)

Come nell'app Android (`22acbf3`), **Profile → AI → Cloud service** sceglie dove gira Tidy: **Google** (Gemini 3.5
Flash-Lite) o **Mistral** (Mistral Small 4, `mistral-small-2603`), ognuno col suo logo. La scelta è l'impostazione
`cloudAi` di Android (`Google`, `Mistral`; senza, Google), quindi passa con i backup e la sync. Si usa solo il servizio
scelto: un errore non passa mai all'altro.

- **Mistral è in Kotlin**, nel core condiviso (`logic/ai/MistralChat.kt`, esportato da `MistralAi.kt`): modello,
  indirizzi, richiesta, lettura della risposta e significato degli errori sono gli stessi del telefono. In TypeScript
  resta solo lo scambio con `fetch` (`data/ai/mistral.ts`, su `exchange` di `CloudAiApi.ts`). Il core è già caricato
  prima di mostrare qualcosa (`docs/CORE-KOTLIN.md`), quindi non serve altro da scaricare. Gemini resta in TypeScript
  (`data/ai/gemini.ts`), dietro la stessa interfaccia `CloudAiApi`.
- **Una chiave per servizio**, in `localStorage` (`data/ai/AiKey.ts`), come i token della sessione: `pallino.aiKey` per
  Google, dov'era, e `pallino.aiKey.mistral`. Mai nel database, quindi mai in un backup, nello scaricamento dei dati o in
  Pallino Cloud. Il Profilo la prova con il suo servizio (`GET …/models/…`) prima di salvarla.
- Il browser chiama il servizio direttamente: la CSP aggiunge a `connect-src` `https://generativelanguage.googleapis.com`
  e `https://api.mistral.ai`, che accetta le richieste da ogni origine (CORS aperto, provato il 21 dicembre 2026).
- Il piano gratuito di Mistral non comprende l'API: senza un piano o credito risponde 402, e Tidy lo dice. I messaggi di
  errore, come sul telefono, non nominano il servizio; quelli della chiave nel Profilo sì.
- **Tidy Markdown** (`data/ai/TidyNote.ts`, dal ⋯ di una nota): con Google lo stesso modello, con Mistral **Mistral 5
  Nano** (`mistral-5-nano`, in anteprima pubblica dal 17 dicembre 2026); se non c'è o non finisce la risposta, **GLM 5.3
  Flash** (`zai-glm-5-3-flash`), sulla stessa API e con la stessa chiave. Vale solo una risposta con le stesse parole, formule e codice (`logic/notes/tidyMarkdown.ts`).
- Prove: `data/ai/cloudAi.test.ts` (i casi di `MistralAiProviderTest`) e `tests/tidy.spec.ts`.

## Allineamento con Android 0.17-0.22 (2 dicembre 2026)

Dal 26 novembre al 2 dicembre l'app Android è passata dalla 0.16 alla 0.22. Confrontato il suo `CHANGELOG.md` con il web,
voce per voce, è stato portato prima ciò che tocca i dati che i due si passano, poi ciò che si vede di più su un
computer. Fatto:

- **Liste numerate** (0.22, dati): una lista può essere a caselle, a puntini o numerata (`1.`, `2.`, e di nuovo da `1.`
  sotto un elemento, tre spazi di rientro come in Markdown). `ListStyle` ha `Numbers`, `listBody` e `listNumbers` sono
  quelli di `NoteLanguage.kt`, con i casi di `NoteLanguageTest`. Prima il web la leggeva come puntini, e spuntare una
  casella o rimettere in fondo gli elementi fatti l'avrebbe riscritta così. In Add, sotto gli elementi, *Checks*,
  *Bullets*, *Numbers* (resta scelto per la lista seguente; i segni scritti a mano cedono allo stile scelto, una `[x]`
  resta spuntata); nel menu ⋯ della lista gli stessi tre la riscrivono (`restyleList`).
- **Copy sui blocchi di codice** (0.22): nell'anteprima, nell'angolo del blocco; prende il codice intero, una selezione
  ne prende ancora una parte.
- **Timeline** (0.18, 0.19): in alto la settimana del giorno mostrato, da lunedì, con le frecce per le settimane prima e
  dopo; la maniglia sotto apre il mese (sei settimane, con le frecce), che resta aperto finché la maniglia non lo
  chiude. Un punto sotto i giorni con task aperte (`openByDay`). I giorni passati si possono aprire: c'è ciò che era in
  programma; il titolo è la data, non *Overdue*. Lontano da oggi, in alto, il calendario con la data di oggi riporta a
  oggi. Le frecce della tastiera vanno di un giorno (e di una settimana nel mese). Un giorno scelto vale per quel
  giorno: il giorno dopo si riparte da oggi (`Picked(day, on)`). **Solo web**, la Timeline è la terza vista di Tasks sul
  telefono (nel ⋯), ricordata come la board (`ui/tasks/taskView.svelte.ts`, chiave `pallino.taskView`): `/tasks` mostra
  `TimelineScreen` (caricato quando serve), `?view=` sceglie la vista e `/timeline` (un segnalibro, `G D`) ci porta; non
  è più nella barra laterale. **Dal 3 dicembre sul computer non c'è, per ora**: al suo posto il calendario (sotto);
  `timeline` e `calendar` stanno l'una per l'altra dove c'è una sola delle due (`shownView`), così la chiave e
  `/timeline` valgono su entrambi. Il codice della finestra larga (sotto) resta, e il suo test è saltato. Mostra lo spazio o il progetto scelto, come
  la lista (`TimelineViewModel.show`). Sotto il titolo, dove la lista ha i suoi
  chip, *Today*, *Tomorrow* e le frecce di un giorno (al posto del calendario con la data di oggi del telefono): le tre
  viste hanno l'intestazione alta uguale e il selettore delle viste, ultimo, non si sposta. Su una finestra larga (`min-width:
  1181px`, dove Tasks ha il dettaglio di lato): metà pagina a sinistra col mese sempre aperto (`DayPicker calendar`) e
  sotto la task scelta (`TimelineTask.svelte`, `?task=` nell'indirizzo), metà a destra la giornata; sta in 1366×660
  senza scorrere. Mese e task sono larghi al più 500 px, al centro della loro metà: su uno schermo molto largo non si
  stirano. Più stretta, la task scelta viene davanti (`TimelineTask front` in un `Dialog`, come il dettaglio di Tasks al
  centro; sul telefono un foglio dal basso): prima apriva la lista. Così cambiare vista tiene la task scelta solo dove
  sta di lato; davanti, il dialogo va chiuso prima. Nella giornata una task è un riquadro con spazio attorno alle parole
  (l'ora d'inizio, l'iniziale dello spazio e il titolo su una riga); il puntatore lo riempie appena, la task scelta ha un
  bordo nel colore del suo spazio. Sul telefono la settimana sta 10 px sotto i chip della testata.
- **Calendar** (3 dicembre, **solo web**, sul computer): la terza vista di Tasks, *List | Board | Calendar*
  (`ui/calendar/CalendarScreen.svelte`, caricato quando serve), al posto della Timeline. Sotto il titolo, nella riga dei
  chip delle altre viste (l'intestazione resta alta uguale), solo *Month | Week* (chiave `pallino.calendarMode`); le
  frecce del mese o della settimana sono accanto al titolo (`lead` di `PageHeader`), `←` `→` le stesse, `T` torna a oggi.
  `logic/calendar/calendar.ts` mette le task nei giorni (`calendarEntries`): la task nel suo giorno, i giorni in cui si
  ripeterà dopo (dalla regola con `nextOccurrence`, il giorno del mese tenuto; non per una ripetizione dal completamento,
  che dipende da quando si fa; al più 60) e il giorno della scadenza quando non è il suo; prima ciò che non ha ora, poi
  per ora. Nel **mese** (`MonthGrid`) le settimane che servono (4-6), in ogni giorno quante voci ci stanno (misurate) e
  *+N more* che apre il giorno intero sopra di esso; nella **settimana** (`WeekGrid`) 48 px l'ora, le task con un'ora
  lunghe quanto durano (almeno mezz'ora) e affiancate dove si incontrano (`layoutDay`), quelle senza in alto, la riga di
  adesso. Si **trascina** (drag and drop HTML, come la board) una task nel suo giorno: su un altro giorno (l'ora resta),
  su un'altra ora a quarti d'ora (presa dove la si è afferrata), in alto per toglierle l'ora; con Undo
  (`CalendarViewModel.move`, le subtask com'erano). Un clic su un giorno vuoto (o sul suo +) o su un'ora vuota apre Add
  con il giorno e l'ora scritti nel testo (`openAdd('task', { day, time })`, `TaskParse.withDate/withTime`: le parole di
  una bozza restano; con l'anno per un giorno passato o di un altro anno). Una task cliccata si apre come in Tasks: di
  lato o al centro, con la stessa scelta (`pallino.taskPanel`), al centro sempre fino a 1180 px; ha un bordo nel colore
  del suo spazio. Come la Timeline, lascia fuori le task degli altri.
- **Le task degli altri** (0.18): la Timeline mostra ciò che è da fare per te; una task assegnata a qualcun altro è sua, né
  nel piano né a occupare tempo sulla linea; restano le tue e quelle di nessuno (`logic/tasks/othersTasks.ts`, porto
  di `OthersTasks.kt`). Profilo → Timeline → *Tasks assigned to others* le rimostra negli spazi tuoi; in uno spazio che
  un altro account condivide con te restano fuori. Chiave `othersTasks`, come sul telefono, quindi nei backup.
- **Colour: Low, High, Extra high** (0.18): al posto dell'interruttore *High colour*, tre scelte. Salvato in `colour`
  (`low`, `high`, `extra`) con accanto `lowColour` per le versioni di prima, come `ColourMode.read`: un backup va e
  torna fra telefono e web. High ora tiene sul grigio anche le schede delle note, come sul telefono (prima erano nel
  colore dello spazio); Extra high (`data-colour="extra"`) mette schede, righe e nota aperta su una sfumatura del
  colore del loro spazio.
- **Notes come elenco** (0.18): una nota per riga, larga quanto la pagina: il tipo, il titolo, l'inizio del testo su due
  righe al massimo, dove sta e i tag (`NoteRow.svelte`). Sul computer *Grid | List* nell'intestazione, come *List |
  Board* di Tasks; sul telefono ⋯ → *Show as list*. Chiave `notesLayout`, come sul telefono; l'archivio e i template la
  seguono. Resta virtualizzata come la griglia.
- **Coriandoli** (0.18): una task completata (cerchio, `X`, la board, il menu, la Timeline) lancia coriandoli dagli
  angoli in basso, su un canvas sopra la pagina che non prende clic e se ne va dopo 3 s (`ui/components/confetti.ts`,
  la fisica di `CelebrationLayer.kt`). Niente con *riduci il movimento* del sistema, né togliendo la spunta o con Undo.
- **Icona della scadenza** (0.19): un bersaglio con un pallino in mezzo, ovunque (righe, schede, dettaglio, Timeline,
  guida di Add); prima erano una sveglia, un calendario o la bandierina, che è la priorità.
- **Add lascia nel titolo ciò che non sa leggere** (dopo la 0.22: `BUGS.md` dell'app, D1–D14, dal branch
  `feature/bug-fixes` `bcf57cd`): un giorno in cifre che non esiste (`31/02`, `12/31/2026`) non è più oggi; `31/12/2026`
  si legge con l'anno, e un giorno già passato quest'anno dice l'anno seguente (`Mon 1 Nov 2027`); `13pm` e `;18:75`
  restano scritti; `a@b.com` non è una persona; un luogo non salvato solo dopo `at` e mai una parolina (`in homework`,
  `in the morning`, `at the`); `next monday` è il lunedì dopo oggi; di due `by` il primo è la scadenza, il secondo
  resta testo. `logic/tasks/words.ts` (`NUMERIC_DAY`, `isDayWord`), `TaskLanguage.ts`, `reminders.ts`.

- **La nota senza titolo sopra il testo** (0.20): una nota e un template sono il loro testo, sulla loro
  pagina, nella scheda, nella riga e nel PDF; il primo `# titolo` apre la scheda, un po' più grande, e la riga in
  grassetto. Il nome è lo stesso campo `title`, che segue il testo finché ⋯ → *Rename* non gliene dà un altro (vuoto,
  torna a seguirlo): è il nome del file, ciò che Search e le task chiamano, e per un template ciò che si scrive dopo
  `@`. La riga del titolo non si salta più (`titleHeadingLine` non serve all'anteprima né alla scheda). Una lista tiene
  il titolo sopra le voci. *Template* e *Archived* sono nella pillola dello spazio, *Edited…* piccolo sopra il testo.
- **Live, il lucchetto e l'editor a parte** (0.22): la nota si apre scritta come si vede, in CodeMirror con le
  decorazioni (`ui/notes/live.ts`): ciò che dice `logic/notes/liveMarkdown.ts`, porto di `LiveMarkdown.kt`, riga per
  riga sulle sole righe in vista; i segni deboli sulla riga del cursore (con il fuoco), altrove fuori vista; il punto
  di un elenco, la casella di un to-do (un clic la spunta; si chiama come le sue parole), la barra di una citazione, la
  linea. Codice (con *Copy*), diagrammi, formule `$$` e tabelle disegnati interi (decorazioni a blocco da uno
  `StateField`). Diverso dal telefono (vedi *Differenze dal piano*): codice, diagrammi e formule si scrivono **nel
  testo**, come in Obsidian: col cursore dentro il blocco è scritto, coi recinti e i `$$` deboli (di una formula `$$`
  si vede il sorgente sul suo sfondo, e il disegno ne prende il posto quando il cursore ne esce); un clic mette il
  cursore dove si è cliccato, le frecce e `Backspace`
  accanto ci entrano. Una formula nella riga è disegnata, scritta coi `$` deboli sulla riga del cursore. Una
  **tabella** si scrive nelle sue celle (dal 22 dicembre, sotto; prima in un editor a parte, `EmbedPanel.svelte`). I
  blocchi disegnati non hanno margini CSS, solo `padding`: CodeMirror misura un widget dal bordo, e un margine
  spostava i clic sulla riga sotto. Il
  **lucchetto** in alto (`Lock: read only` / `Unlock to write`) mostra l'anteprima, dove i to-do si spuntano ancora;
  ⋯ ha *Preview*, *Live*, *Markdown*: la scelta resta per quella nota in questo browser (`ui/notes/noteModes.ts`,
  chiave `pallino.noteModes`, come `NoteModeRepository`: né nei backup né sul cloud). Spariti *Edit* e *Done*: `E` sblocca (o mette il cursore nel testo), `Esc` esce dal testo, che si assesta
  (`#tag`, `&progetto`) quando lo si lascia.
- **Il cursore che riprende dov'era** (0.19): c'era dal 23 novembre (`notePlace.ts`); ora che la nota si apre scritta,
  l'editor parte dal cursore e dalla riga in cima lasciati, `E` rimette il cursore lì; sbloccata dall'anteprima parte
  dal cursore se è in vista, altrimenti da ciò che si leggeva.
- **Add** (0.20, 0.22): **una sola barra** in basso con il pulsante di invio accanto: il progetto (non più un selettore
  in alto) e, per una task, le scorciatoie Date, Priority, Reminder, Deadline, Duration, Tags, Person, Place, Repeat,
  accese quando scritte, *Undo* e *Redo*. Ognuna apre le sue scelte sopra la barra (come `AddShortcuts.kt`: giorni,
  parti del giorno, *Pick a date…* e *Pick a time…* col calendario e l'orologio del browser, *Remove*) e scrive nella
  task ciò che si scriverebbe (`TaskParse.withDate` e gli altri, portati); Reminder, Duration, Tags, Person e Place non
  scritti vi iniziano `;`, `~`, `#`, `@`, `at`, e le scelte seguono ciò che si scrive dopo: i suggerimenti dopo `;`,
  `~`, `#` e `at` ora ci sono anche scrivendoli a mano. La **sintassi colorata** mentre si scrive (`TaskParse.marks`,
  i colori di `TaskMarks.kt`, disegnati sotto il campo): niente più chip di ciò che legge. Lo **spazio da un menu**,
  ognuno col suo colore. Una **nota** si scrive con l'editor della sua pagina (CodeMirror, Live, la barra di
  formattazione, `@` per date e template, l'editor a parte), senza titolo. `nn ` porta ciò che è scritto nel testo della nota.
- **Pallino con i razzi** (0.18): una task urgente o alta (`!!!`, `!!`) completata fa salire Pallino nel suo quadrato,
  che abbatte con un razzo ciascuno i tre pensieri che gli scappano dalla testa; il bianco finisce in coriandoli (la
  fisica e i tempi di `RocketShow`, su un canvas come i coriandoli). Uno spettacolo alla volta: un'altra spunta intanto
  ha i coriandoli.

Prove: `tests/lists.spec.ts` (liste numerate e Notes come elenco), `tests/celebrations.spec.ts` (coriandoli e razzi), in
`tests/timeline.spec.ts` la settimana, il mese e le task degli altri, in `tests/app.spec.ts` i tre colori, la nota
senza titolo, Live, il lucchetto, le tre viste, *Rename*, la casella in Live, la barra di Add e i suoi colori, in
`tests/places.spec.ts` dove una nota è lasciata, in `tests/diagrams.spec.ts` Copy; in Vitest gli stili delle liste,
`openByDay`, `mondayOf`, `OthersTasks`, la lettura di `colour`, in `TaskLanguage.test.ts` i casi D1–D14 di Add, i
segni e le scorciatoie, in `liveMarkdown.test.ts` Live e i blocchi; in `tests/timeline.spec.ts` anche la finestra
larga (il mese, la task scelta, `Esc`) e le tre viste di Tasks (lo spazio scelto, `V`, `/timeline`), in
`tests/format.spec.ts` il to-do fra le liste.

Resta di 0.17-0.22, dal più utile:

- **Size: Small** (0.18) per il telefono; **i calendari** sulla Timeline (0.18, del telefono: per il web servirebbe
  un'altra fonte); **il testo di una foto** (0.16, ML Kit o Gemini); la scorciatoia **New task** dalla schermata home
  (0.17: per il web sarebbe `shortcuts` nel manifest).
- In Add, sul telefono la barra di una lista ha anche *Indent* e *Outdent*, e i tag e la data di note e liste stanno in
  *More*: qui una lista si scrive come testo (Tab rientra), e i tag si scrivono.
- **Licenza**: Android è passato all'AGPL-3.0-or-later (0.22); il web è ancora GPL-3.0-or-later. Da decidere.
- Da verificare: dentro uno spazio la scheda di una nota dovrebbe dire il progetto invece del nome dello spazio (0.18).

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
| JavaScript iniziale (senza WebAssembly e worker) | < 200 KB compressi | 194,0 KB ✓ (3 dicembre, `npm run check:size`; il calendario si carica quando lo si sceglie) |
| Worker del database | da misurare | 94,7 KB compressi |
| WebAssembly di SQLite | da misurare | 398 KB compressi (in cache dopo la prima visita) |
| KaTeX (alla prima formula) | fuori dal JavaScript iniziale | 85 KB compressi con mhchem + 3,5 KB di CSS; 20 font woff2, 254 KB, in cache |
| Mermaid (al primo diagramma) | fuori dal JavaScript iniziale | 953 KB compressi, 3,6 MB in cache |

### La board di 10.000 task (`tests/board-perf.spec.ts`, 27 novembre)

Sul computer di sviluppo, con CPU rallentata 4× su Chromium (Firefox a piena velocità). Il calcolo delle colonne in
Node (`taskBoard.bench.test.ts`, a piena velocità) è di 2,6–4,6 ms; era di 11–22 ms prima di chiavi numeriche per
l'ordine, indici invece di un oggetto per task e schede fatte solo per quelle disegnate.

| Cosa | Soglia | Chromium 4× | Firefox |
| :--- | :--- | :--- | :--- |
| Dalla lista alla board (per stato: tutte le 10.000) | < 100 ms | 57–60 ms ✓ | 17–21 ms ✓ |
| Un altro *Group by* | < 100 ms | 34–51 ms ✓ | 15–35 ms ✓ |
| Una scheda lasciata in un'altra colonna (scrittura nel database e 10.000 task rilette) | < 200 ms | 122–149 ms ✓ | 26–34 ms ✓ |
| 12 schede in più in una colonna | < 100 ms | 6–13 ms ✓ | 7–11 ms ✓ |
| Long task: passaggio alla board, *Group by*, dopo un drop | ≤ 70 ms | 50–60 ms ✓ | — |
| Long task: un tasto, altre schede | ≤ 50 ms | 0 ✓ | — |

La soglia dei long task della board è 70 ms, non i 50 della lista: la lista disegna le 15 righe che si vedono, la board
disegna da capo le prime schede di ogni colonna; con la CPU normale sono circa 15 ms. All'inizio (50 schede per
colonna, icone lette da una stringa) erano 172–231 ms per rispondere e long task di 230 ms. Sulla stessa macchina il
test della lista (`perf.spec.ts`) dà il clic su un filtro in 35–40 ms senza long task, e la digitazione nella nota da
150 KB con long task di 137–148 ms, anche su `dev` prima di questi cambi: un limite di questa macchina, non della board.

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

- **Repository**: fino al 24 dicembre 2026 il web è stato un repository suo (`pallino-web`); ora è in `web/` accanto ad
  `app/`, come dice il piano, con la sua storia. Lo schema di Room è ancora copiato in `schema/room/`, e la CI
  (`web.yml`) lo confronta con quello dell'app.
- **Logica**. Il [core Kotlin/JS condiviso con Android](CORE-KOTLIN.md) copre Add, le ricorrenze nel
  calendario, il completamento, le serie, gli orari dei promemoria e le scadenze nella lista delle task.
  Si sceglie in Add per la scheda corrente. TypeScript rimane il predefinito e gestisce filtri, note
  e ricerca. La scheda leader controlla il fuso e invia le notifiche con l’app aperta. Il Markdown in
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
- **Live**: sul telefono (0.22) codice, diagrammi e formule si aprono in un editor che scende dall'alto; qui, su
  richiesta, si scrivono nel testo come in Obsidian. Le tabelle restano nell'editor a parte, come sul telefono.
- **Timeline**: sul telefono (0.18, 0.19) è una schermata sua, con tutti gli spazi; qui, su richiesta, è una vista di
  Tasks accanto alla lista e alla board, e segue lo spazio o il progetto scelto. Sul computer, per ora, al suo posto c'è
  il **calendario** (mese e settimana), che sul telefono non c'è.
- **Elenchi con le lettere, immagini rientrate** (22 dicembre): il testo è Markdown che il telefono legge e tiene com'è,
  ma finché non li disegna anche lui possono comparirvi come righe di testo.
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
  `# titolo`. Ora è `noteMarkdown` dell'app (`portableMarkdown`, mai due titoli),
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

Esclusi su richiesta: **Focus** e **Review**, le funzioni **AI**. Fatti dopo la sessione dell'8 novembre: account e
sync (sezione «Pallino Cloud»), template, immagini delle note (vederle e aggiungerle), chiavi API, backup aggiunto e non sostituito
(come *Import* del telefono), eliminazione di uno spazio con lo spostamento del suo contenuto, ruolo delle persone,
filtri *Not pinned*, *Project* e *No project*, filtro per spazio e ultime tre ricerche, progetto di una nota dalla sua
pagina, misure dei titoli e dello spazio fra i blocchi, conferma prima di eliminare una nota. Resta, dal più utile:

- **Il backup con le immagini**: sul telefono è uno zip con il `.json` e `img/`; qui è il solo `.json`, e le immagini
  vanno e tornano con le note nello `.zip` (o dall'account).
- **Selezione multipla** in Notes e nell'archivio (archivia ed elimina più note).
- **Extract tasks** con le regole (to-do aperte, righe con data o priorità) e *Merge* delle note simili.
- **Add**: niente ricerca in cima; la barra delle scorciatoie e i suggerimenti dopo `&`, `@`, `/`, `;`, `~`, `#` e
  `at` ci sono (sopra). `tt`/`nn`/`ll`/`bb` e `/spazio` sono solo del web, per ora.
- **Backup automatici** (uno al giorno, gli ultimi 7).
- **Spazi con lo stesso nome**: lo spazio che prende un numero lo dice in Profilo; sul telefono si sceglie se unirli.
- **Azioni rapide sulle task**: su un computer niente swipe; ci sono `X`, `T` (domani) e `Canc`, e *In progress* e
  *Tomorrow* nel dettaglio.
- **Notifiche**: solo i promemoria, con l'app aperta (fase 4 per il resto).
- **Aspetto**: niente scelta del font delle note; il codice usa il monospazio del sistema. Niente foto profilo.
- **Bookmark e liste**: tolti dal web il 20 dicembre, per semplificare; un bookmark o una lista del telefono qui è una
  nota col suo testo.
- Diverso ma voluto: `Ctrl P` stampa la nota aperta invece della pagina dell'app.

### Limiti noti, non corretti

- iPhone: provato su WebKit (Playwright, profilo iPhone 15), non su un telefono vero: notch, tastiera e app installata
  sono scritti secondo Safari ma non visti girare.
- La timeline delle note è disponibile solo sul computer.
- Da sistemare: il test «a note saved from Add with the page reloaded at once» (`tests/stability.spec.ts`) ogni tanto
  fallisce su Firefox (24 novembre: 1 volta in un giro intero, 0 su 80 ripetizioni; in CI già il 23, `22784c6` e `65d506d`,
  passato al secondo tentativo). Quando la nota è ancora in Add preme
  `n` appena la pagina è caricata, forse prima che l'app ascolti i tasti: in quel momento il tasto va perso 25 volte su 25,
  un secondo dopo no. La bozza non si perde. Manca l'attesa della lista pronta (`.scroller[data-ready="true"]`) prima di `n`.
- Un progetto rimesso dal cestino torna in fondo alla lista dei progetti, non al suo posto.
- Completando con `X` una task che ha sottotask aperte, dopo la domanda la selezione resta su di lei.
- Firefox non c'è in questo contenitore: le prove sono solo su Chromium (la CI prova anche Firefox).

## Pallino Cloud (fase 3, 18 novembre 2026)

Il web si collega a Pallino Cloud con lo stesso protocollo (2) e le stesse regole dell'app Android: il motore, lo store e
le regole degli spazi sono il port di `CloudContentSyncRepository`, `RoomContentSyncStore`, `RoomSpaceSyncStore`,
`TaskSyncRows`, `SpaceMerge`, `SpaceWho`, `NoteDataCodec` e `TaskDataCodec` (`docs/CLOUD-PLAN.md` e `docs/SYNC.md` di
pallino), così i due client convergono sullo stesso account. Provato contro pallino-cloud `dev` (`defba79`) con in più il servizio
dell'app web (`WEB_DIR`, consegnato insieme a questo lavoro), su PostgreSQL 16; il 23 novembre contro pallino-cloud 0.3.0
con `WEB_DIR` (branch `ccr-70a9ec08-i5pknj` di pallino-cloud), anche per le immagini e le chiavi API.

### Che cosa c'è

- **Account**: Profilo → Pallino Cloud accede (username o email) o crea un account; un computer nuovo può partire dal
  benvenuto con «I have a Pallino Cloud account». Cambio password, uscita (i dati restano qui), eliminazione
  dell'account. Il nome nel Profilo e quello dell'account restano uguali (`SyncProfile` dell'app: vince quello del
  server se sono cambiati entrambi). Una sessione finita (90 giorni, password cambiata altrove) chiede di accedere di
  nuovo senza toccare nulla.
- **Password dimenticata**: «Forgot password?», nel Profilo e nel benvenuto, chiede al server un'email con un link; c'è solo
  dove le capacità dicono `password_reset`. Il link apre `/reset` (`ui/cloud/ResetScreen.svelte`): il segreto si legge dal
  fragment, sparisce subito dall'indirizzo e resta solo nella pagina. È la sola pagina che si vede prima del benvenuto,
  perché il link si può aprire in un browser che non ha mai visto Pallino. La usa anche l'app Android. Prove:
  `tests/reset.spec.ts`.
- **Sync**: spazi, progetti (con la loro icona, dove il server la tiene), note (template compresi; una lista o un bookmark
  del telefono arriva come nota) e
  task, con le eliminazioni, nell'ordine e nei limiti che il server annuncia (`/v1/capabilities`). Il testo di una nota
  parte dopo 15 s dall'ultima modifica; il primo collegamento porta tutto prima di inviare; un server ripristinato da un
  backup (`409 reset_required`) fa ripartire tutto da capo senza toccare i dati; ciò che il server rifiuta (`invalid`)
  resta qui, segnato in Profilo, e riparte quando cambia; un ID che il server non può prendere (la demo, `id_taken`) ne
  riceve uno nuovo con i collegamenti.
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
- **Stessa origine**: la CSP resta `connect-src 'self'` (più Google AI Studio e Mistral, per Tidy: «Tidy»); il server è l'origine della pagina, che pallino-cloud serve con
  `WEB_DIR`. Nessun CORS, nessun cookie.
- **Sulla macchina della release**: la build arriva nell'immagine `ghcr.io/gabrielegroppo/pallino/web:sha-<commit>`,
  pubblicata dalla CI da `dev` (README, «Immagine»). Lo stack della release di pallino-cloud la mette in un volume
  prima dell'API e la serve da lì; la versione è quella che il suo `deploy/compose.yaml` nomina.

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

- **Immagini delle note**: il web le scarica dallo spazio della nota (`GET /v1/spaces/{space}/blobs/{sha256}`) e le
  disegna; il sync le conserva (`blob_sync`, e `text.blobs` quando il web rimanda il testo). Non le carica: aggiungerne
  dal computer è il prossimo passo.
- **Chiavi API**: Profilo → Pallino Cloud → *API keys…* (con un server che le ha, `capabilities.agent`): elenco, dove
  arriva ciascuna e quando è stata usata; una nuova chiede nome, durata e, per ogni spazio dell'account e ogni tipo,
  le azioni che il server offre (ogni azione tranne Read e Create porta Read con sé), poi la password; il segreto si
  vede una volta sola, con *Copy*. Si rinomina senza password, si cambia con la password (i permessi sugli spazi che
  non sono qui restano), si revoca dopo una conferma.
- **Diagrammi**: la miniatura sulla scheda si vede se il diagramma sta nell'inizio della nota che la lista legge (700
  caratteri); uno più lungo è le sue prime righe di codice (sul telefono la scheda ne legge fino a 16.000). Mermaid
  lavora sul thread della pagina: caricarlo costa circa 0,3 s una volta (1 s con la CPU 4×), un diagramma di 480 archi
  circa 1 s. Provati su Chromium e Firefox, non su Safari.
- **Spazi con lo stesso nome**: lo spazio che prende un numero lo dice in Profilo; sul telefono si sceglie se unirli.
- **Push**: niente Web Push (fase 4); con la scheda chiusa il web si aggiorna alla riapertura.
- La PR #2 (note senza leggere ogni testo) è unita qui e riportata su `note_bodies` (sezione «Fatto»).
- **Soglie di performance in CI**: dopo l'unione del sync, su Chromium con la CPU rallentata 4× scrivere nella nota da
  150 KB blocca la pagina per 155-192 ms (soglia 50; erano 58-76 prima) e aprire Notes sull'archivio realistico
  richiede 1,1-1,3 s (soglia 1 s). Da correggere. Il job `perf` lo segnalava a ogni run; **dal 24 novembre è spento**
  (`if: false` in `ci.yml`), perché le misure cambiano con la macchina di GitHub: lo stesso commit (`9fc2117`) ha aperto
  Notes in 995 ms in un run e in 1.569 nell'altro. Si prova in locale (`npm run test:perf`); poi si riaccende. Negli ultimi
  sei run scrivere nella nota da 150 KB è sempre fuori soglia, anche in locale (133 ms); le altre, anche su Firefox, secondo
  la macchina. La vista veloce ha portato il ritorno alla lista da 94-189 a 28-52 ms; il fotogramma più lungo mentre si
  apre la nota da 150 KB, senza soglia, da 50-83 a 83-150.

## Prossimi passi

- Una nota molto lunga (150 KB): i primi blocchi e il long task all'apertura, con la CPU 4× più lenta.
- Template e archivio, quando si decide che cosa diventano su Android.
- Scegliere che cosa fare di due spazi con lo stesso nome, come sul telefono.
- La selezione di più note in Notes.
- Web Push (il service worker ha già `push` e `notificationclick`).
