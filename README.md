# pallino-web

Pallino sul computer: una **PWA installabile**, offline-first come l'app Android, fatta con Svelte 5 + SvelteKit in
modalità SPA e SQLite in un Web Worker. Il telefono resta l'app Android
([GabrieleGroppo/pallino](https://github.com/GabrieleGroppo/pallino)); questo repository è la cartella `web/` del piano
della versione web (`docs/WEB.md`), in un repository suo.

Stato, misure, differenze dal piano e dall'app Android (sessione di test dell'8 novembre): [docs/WEB.md](docs/WEB.md).

## Cosa c'è

- **Tasks**: lista per giorno come sul telefono (Inbox senza data, poi Overdue, Today, Tomorrow…), virtualizzata, a
  tutta altezza: si scrive in Add (`A` o `N`), che legge il linguaggio delle task (`domani alle 17 !!! #docs &progetto
  @luca ~1h ;stasera ogni lunedì`, in inglese e in italiano); una task senza `@persona` è tua; filtri Today, Next 7
  days, Assigned to me e Filters (progetto, priorità, persona, stato, completate); pagina della task **di lato** o **al
  centro**, con sottotask, In progress, Tomorrow; editor con tutti i campi (giorno, ora, scadenza, promemoria,
  ripetizione, durata, persona, luogo, tag, nota, task genitore); completamento delle abitudini alla data seguente;
  Undo. Una task completata lancia coriandoli dagli angoli in basso; una urgente o alta (`!!!`, `!!`) fa salire Pallino
  dal basso, che abbatte con i suoi razzi i pensieri che gli scappano dalla testa (nessuno dei due con *riduci il
  movimento*); la scadenza ha la sua icona, un bersaglio con un pallino.
- **Tidy** (✦ accanto a *Add task*, o `Ctrl J`, con l'AI nel cloud; come sul telefono dalla 0.23): l'AI riordina la task scritta in
  Add. Le vanno ciò che è scritto, ciò che le regole di Add vi hanno letto e gli spazi (nome, prompt, progetti);
  risponde con il titolo come azione (*devo ritirare il pane domani alle 7* → *Ritira il pane*) e la sua lettura di
  giorno, ora, scadenza, priorità, luogo, spazio e progetto, controllata come sul telefono. La sua lettura **diventa la
  task su Add**, nelle parole di Add (*tomorrow*, *at 19:00*, *by mon*, *!!*), in quello spazio e progetto; *As written*
  (sul pulsante, ora acceso, e nella riga sotto il campo) la rimette com'era scritta. Ciò che era scritto resta nella
  pagina della task, in *Written as*. Gira su Gemini (`gemini-3.5-flash-lite`) con la chiave Google AI Studio
  dell'utente, messa in **Profilo → AI** (una sola scelta, come sul telefono dalla 0.25: *Off*, *On the phone*, qui
  spenta perché un computer non ha il modello del telefono, o *Cloud*; salvata in `aiMode`) e tenuta solo in questo
  browser (mai nel database, nei backup o in Pallino Cloud); il browser chiama Google direttamente. Lì anche *Tidy as
  tasks are saved* (ogni task riordinata dopo il salvataggio, con Undo) e *When AI and rules disagree* (Rules o AI).
- **Board** (*List | Board | Calendar* in alto, o `V`; sul telefono nel ⋯): le task in colonne, come una kanban, raggruppate (il chip *Group by*, nella riga di All e Today) per stato
  (To do, In progress, Completed), data, priorità, progetto, persona o spazio. Una scheda trascinata in un'altra
  colonna ne prende il valore, con Undo (in Completed si completa, come col suo cerchio); le colonne che non possono
  prenderla si spengono mentre la si trascina, e il tasto destro ha *Move to*. Col dito: tenendo premuta una scheda si
  apre il suo menu, e muovendo il dito la si porta in un'altra colonna. Le frecce vanno su e giù per una colonna e da
  una colonna all'altra. Gli stessi filtri della lista; resta scelta sul computer. Una colonna disegna le prime schede
  e le altre man mano che la si scorre: 10.000 task restano rapide.
- **Due sezioni**, Tasks e Notes. I bookmark sono note, come sul telefono: le schede di Notes (*All*, *Notes*,
  *Bookmarks*, con i conteggi) li filtrano; `/bookmarks` porta lì. Le **liste** non sono più un tipo a sé: un elenco si
  scrive in una nota (con il suo pulsante, sotto). Quelle fatte prima restano, fra le note, e si aprono come note: il
  testo in Live, il titolo è il loro nome (⋯ → *Rename*); nei dati restano liste, per il telefono. `/lists` porta a Notes.
- **Selettore degli spazi** (`S`): in cima alla barra laterale. La vista (Today, Bookmarks, l'archivio…) resta cambiando
  spazio; lo spazio scelto resta aprendo una nota o il Profilo, e al prossimo avvio. La cornice prende una sfumatura del
  suo colore. Nella barra i progetti dello spazio scelto lì; con *All spaces* ogni spazio con i suoi progetti sotto (si
  chiude con la sua freccia e resta chiuso), e l'elenco resta anche aprendone uno: il selettore cambia solo da sé.
  Sopra i progetti di uno spazio c'è **Inbox**, ciò che non è in nessuno di loro, e con lo spazio scelto *All projects*,
  che torna a tutti. Poi *Library* (Templates, Archive, Trash).
- **Sul telefono** (finestra fino a 860 px) l'aspetto è quello dell'app Android, la navigazione è sua: un **menù
  laterale** che si apre e si chiude, con gli spazi e i loro progetti in gerarchia (quanti elementi hanno nella sezione
  mostrata; uno spazio si chiude con la sua freccia e resta chiuso) e in fondo le impostazioni; in alto il pulsante del
  menù, i filtri, la ricerca e ⋯, negli stessi posti in ogni pagina (⋯ ha ciò che la pagina ha in più, poi Pomodoro e
  il cestino); in basso Tasks e Notes. Testata nel colore dello spazio, con il titolo che
  scorrendo diventa piccolo nella barra in alto, un **+** piccolo sopra la lista (Add a pagina piena, nel colore dello
  spazio), fogli dal basso, task e note a pagina piena, schede su due colonne. Tiene conto di notch, tastiera e zoom dei
  campi di Safari.
- **Calendar** (sul computer la terza vista di Tasks, *List | Board | Calendar*; `G` poi `D`, o `/timeline`): il **mese**
  o la **settimana** a ore (*Month | Week* sotto il titolo, ricordato; le frecce accanto al titolo vanno avanti e
  indietro, `←` `→` anche, `T` torna a oggi), con le task dello spazio o del progetto scelto nei loro giorni, quelle che
  si ripetono anche nei giorni in cui si ripeteranno e le scadenze nel loro giorno. Nel mese ciò che non ci sta in un
  giorno è in *+N more*; nella settimana le task con un'ora sono lunghe quanto durano, affiancate se si sovrappongono,
  con la riga di adesso, e quelle senza ora in alto. Una task si **trascina** su un altro giorno (o un'altra ora, o in
  alto per toglierle l'ora), con Undo; un clic su un giorno vuoto (o un'ora vuota) apre Add con quel giorno (e
  quell'ora) già scritti; una task cliccata si apre di lato o al centro, come in Tasks, con un bordo nel colore del suo
  spazio. Per ora la Timeline sul computer non c'è: la sostituisce il calendario.
- **Timeline** (sul telefono la terza vista di Tasks, nel ⋯; `/timeline`): la giornata dall'alto
  verso il basso, con tutti gli spazi insieme o con lo spazio o il progetto scelto, come la lista: le task
  senza ora, le scadute e le scadenze di oggi da una parte (*Anytime*), quelle con un'ora su una linea, lunghe quanto durano,
  con il tempo libero fra loro, dov'è adesso e ciò che si sovrappone; un cerchio per fare e Undo. In alto la settimana, da
  lunedì, con le frecce per le altre; la maniglia sotto apre il mese; anche i giorni passati, con ciò che era in programma;
  sotto il titolo, nella riga dove la lista ha All e Today, *Today*, *Tomorrow* e le frecce per il giorno prima e dopo.
  La task scelta con un tocco viene davanti alla giornata, in un foglio dal basso (quando, durata, scadenza, priorità,
  promemoria, tag, luogo, ripetizione, nota, quante subtask), con spunta, *In progress*, *Tomorrow*, modifica, elimina e
  *Show in the list*; nella giornata ha un bordo nel colore del suo spazio. Le
  task assegnate a un altro sono sue e non ci sono (Profilo → *Tasks assigned to others* le mostra negli spazi tuoi).
  Con uno spazio o un progetto scelto (o *Inbox*), le task degli altri con un'ora restano sulla linea per il tempo che
  prendono, sbiadite, senza cerchio e non contate, e dicono *Overlaps* se si scontrano con una del piano; l'**occhio**
  in alto mostra la giornata di tutti gli spazi qualunque sia la scelta, ricordato (`timelineShowAll`, come sul
  telefono dalla 0.27); scegliere un altro spazio o progetto lo spegne.
- **Pomodoro** (`G` poi `F`): un focus, poi la pausa; le durate si cambiano (5-180 e 1-60 minuti) e vanno nei backup; Pausa,
  Skip, Stop; in alto, i preset 15/3, 25/5, 50/10 e 90/15. Va avanti ad app chiusa ed è lo stesso in ogni scheda. Sul
  computer è la riga larga sotto Tasks e Notes, rossa col focus e verde in pausa (tenue se fermo), con quanto manca. La fine
  suona (notifica, e un messaggio nell'app) solo con Pallino aperto in una scheda.
- **Filtri salvati** in Notes: **+** accanto alle schede sceglie tipo, pinned, checklist e tag e li tiene con un nome; un clic
  li applica o li toglie, ⋯ (o il tasto destro) li rinomina o li elimina, con Undo. Spazio e progetto non ne fanno parte; uno
  su un tag che lì non c'è non si vede. Vanno nei backup, con quelli del telefono.
- **Notes** mostra le note a schede o in elenco, con filtri per preferiti, tag e checklist. Ogni nota si apre **a tutta
  pagina**. Il pulsante Indietro riporta all’elenco con i filtri e la posizione precedenti. Durante la scrittura
  `Esc` fa uscire dal testo e un secondo `Esc` torna all’elenco. Sul computer `B` riduce la barra laterale.
  Una nota è il suo testo, senza titolo sopra: il primo `# titolo` lo apre, nella scheda e nella
  riga; il nome (del file, per Search e per le task) segue il testo finché ⋯ → *Rename* non gliene dà un altro. La nota si apre **già scritta come si vede** (*Live*): titoli, stili, link, punti,
  citazioni, linee e to-do da spuntare; come in Obsidian, sulla riga del cursore si vedono deboli i segni che la
  formattano (`**`, `-`, `$`, i recinti ```` ``` ````, `$$`), altrove la riga è disegnata. Codice, diagrammi e formule si
  scrivono **lì dove sono**, coi loro segni (il clic mette il cursore dove si è cliccato, le frecce e Backspace ci
  entrano; sotto un `$$` la formula disegnata mentre si scrive); solo una **tabella** si apre nel suo editor che scende
  dall'alto (righe, colonne, celle). Accanto a ogni **elenco** (almeno due elementi o un to-do) c'è una pillola, a destra
  della sua prima riga: per i to-do dice quanti sono spuntati ("2/5", piena quando lo sono tutti), altrimenti è una
  maniglia. Un clic apre la lista nel pannello che scende dall'alto: un elemento per riga, da spuntare e da spostare con
  la sua maniglia (trascinandola, o `↑`/`↓` su di lei) insieme ai suoi sotto-elementi; i numeri restano al loro posto;
  *Uncheck all* toglie tutte le spunte, *Checked to the bottom* tiene da lì in poi le spuntate in fondo (un commento
  `<!-- pallino: done-last -->` sopra la lista, nascosto in Live). Chiuso (la spunta, `Esc`, un clic sotto) la lista
  torna nel testo, un solo passo di `Ctrl Z`. **Task nella nota** (dalla 0.25 del telefono): una riga
  `[[ts:<id>|Titolo]]` è la task stessa, in Live e nell'anteprima, con il suo cerchio da spuntare, quando, scadenza,
  priorità e per chi; un clic la apre in un pannello dall'alto (*Open*, *Take off the note*). Nel menu *More formatting* trovi *New
  task* (Add, nello spazio e nel progetto della nota), *Attach task* (fra quelle aperte), *Make task* (le righe scelte,
  ognuna una task con i tag della nota). Rinominata la task, i suoi blocchi la seguono; eliminata, tornano i to-do che
  erano; copiata, esportata o stampata, la nota li ha come to-do. Una lista di prima si salva come nota alla prima
  apertura, il suo titolo un `#` sopra. In alto ci sono solo il
  **lucchetto**, che la lascia solo da leggere (l'anteprima, dove i to-do si spuntano ancora), e ⋯: *Pin* e *Archive*
  per primi, poi *Preview*, *Live* o *Markdown* (com'è scritto), e la nota resta così in questo browser. Liste e bookmark si aprono chiusi. `E`
  la apre per scrivere. Anteprima Markdown costruita come nodi DOM (mai HTML dal testo); **formule** `$…$` e `$$…$$`
  disegnate con KaTeX come sul telefono (caricato alla prima formula): come la libreria dell'app, anche una formula
  scritta a metà o con un comando sconosciuto si disegna, mai come errore; chimica con `\ce`; **diagrammi**
  [Mermaid](https://mermaid.js.org) (un blocco ```` ```mermaid ````: flowchart, sequence, class, state, ER, gantt, pie,
  mindmap e gli altri), nei colori della pagina e senza rete: un clic lo apre a schermo intero, dove si ingrandisce; nella
  scheda la miniatura, nel PDF nero su bianco; uno con un errore si vede come codice, con l'errore sotto; to-do
  spuntabili; i blocchi di codice hanno *Copy*; **callout** (`> [!TIP] Titolo`, `[!WARNING]-` chiuso) modificabili direttamente in Live.
  Un clic posiziona il cursore nel titolo o nel corpo. Con `Invio` continui il riquadro, con un altro `Invio` sull’ultima
  riga vuota ne esci. L’editor **CodeMirror 6** caricato a richiesta (senza titoli Setext, come l'app; con delle parole
  selezionate `*`, `_`, `=`, `~`, `` ` ``, `$`, `[`, `(` le mettono tra i loro segni: `**` per il grassetto, `=` fa
  `==evidenziato==`, anche nei campi di Add); archivio, cestino, esporta
  `.md` / `.pallino` e **PDF** (menu ⋯ o `Ctrl P`: la nota come pagina HTML a sé, poi la stampa del browser, "Salva
  come PDF" in Chrome).
- **Barra dell’editor** con titoli, liste, grassetto, corsivo, altri stili, link e immagini. Il menu ⋯ della barra
  raccoglie callout, citazioni, linea, tabelle, blocchi di codice, formule, azioni sulle task, Annulla e Ripeti.
  `Invio` continua un elenco puntato, numerato o una checklist. Su una voce vuota, rimuove il marcatore e lascia
  il cursore sulla stessa riga. In un callout resta il riquadro.
  Le scorciatoie `Ctrl B`, `Ctrl I` e `Ctrl U` applicano grassetto, corsivo e sottolineato.
- **Template** come sul telefono: Library → *Templates* (sul telefono nel menu di Notes), *New template*, *Use template* (con `@date` e `@datetime` scritti
  come il giorno), *Save as template* dal menu di una nota, e nell'editor `@` seguito dal nome di un template.
- **Immagini delle note** (`![parole](img/<sha256>.webp)`, quelle del telefono): si aggiungono dalla barra, incollandole o
  trascinandole nel testo, ridotte a 2048 px e senza ciò che la fotocamera ci ha scritto (luogo, ora); stanno in questo
  browser e vanno allo spazio della nota su Pallino Cloud. Quelle degli altri dispositivi si disegnano dalla cache o si
  scaricano da lì, controllate sull'impronta. In Live un clic seleziona l’immagine con un contorno. Le frecce tornano
  al testo, `Invio` passa alla riga sotto e `Canc` elimina l’immagine selezionata. Per cambiarne la didascalia passa
  a *Markdown*. Trascina la maniglia destra per scegliere dal 20% al 100% della colonna mantenendo le proporzioni.
  Con la maniglia selezionata usa le frecce, anche con Maiusc per passi dell’1%.
  Un doppio clic ripristina la larghezza piena. Ogni immagine conserva la sua misura nel Markdown, per esempio
  `<!-- pallino: width=60% -->` dopo il percorso. Il file originale resta invariato. Il backup `.zip` include le immagini,
  il backup `.json` le esclude.
- **Una nota si riapre dov'era**: il cursore e il punto a cui si stava leggendo, in questo browser; aperta per scrivere
  il testo è dove era, e `E` (o un clic) rimette il cursore lì; sbloccata dall'anteprima riparte dal cursore se è in
  vista, altrimenti da ciò che si sta leggendo. Sul computer una nota lunga ha la **timeline**: un punto
  per titolo (o ogni tanto una riga, se non ne ha), la parte letta piena, un clic ci va, leggendo e scrivendo.
- **Icona di ogni spazio**: la forma del suo colore, come sul telefono (gira quando è quello mostrato); *All spaces* è un
  pallino che passa per i colori di tutti.
- **Spaces** (`/spaces`, dalla matita nella barra o da *Manage spaces* nel selettore): gli spazi uno sotto l'altro; aprendone
  uno, nome, colore, cosa conta, progetti, persone, condivisione, ordine, cancellazione. Ogni **progetto ha un'icona**
  (dalla 0.25 del telefono): uno nuovo prende quella che il suo nome suggerisce (*Exams*, *Tesi* un tocco, *Viaggio* un
  aereo), e un clic sull'icona ne sceglie un'altra fra 24, o nessuna; c'è ovunque c'era la cartella. Con Pallino Cloud
  0.16 o dopo l'icona si sincronizza (dalla 0.29 del telefono), anche cambiata o tolta da sola offline; con un server
  di prima resta su questo computer.
- **Add** (`N`): task, nota o bookmark, nello spazio e nel progetto mostrati; lo spazio si sceglie da un menu,
  ognuno col suo colore. Quello che è scritto resta finché non lo salvi (anche chiudendo Add o ricaricando), **Clear**
  lo svuota. Ciò che legge in una task è colorato mentre si scrive (un giorno blu, una priorità rossa, un `#tag`
  viola…), e ciò che non sa leggere resta nel titolo, come sul telefono (`31/02`, `13pm`, `a@b.com`, `in the
  morning`). In basso **una sola barra**, col pulsante di invio accanto: il progetto e, per una task, le scorciatoie
  (giorno, priorità, promemoria, scadenza, durata, tag, persona, luogo, ripetizione), accese quando sono scritte, che
  aprono le loro scelte sopra la barra (*Remove* toglie ciò che è scritto) e scrivono nella task ciò che si
  scriverebbe; promemoria, durata, tag, persona e luogo vi iniziano il loro `;`, `~`, `#`, `@` o `at`, e le scelte
  seguono ciò che si scrive dopo, come scrivendoli a mano; *Undo* e *Redo*. Una nota si scrive con l'editor della sua
  pagina (Live, la sua barra), senza titolo. Suggerimenti
  dopo `&` (progetti) e `@` (persone); `/` o `\` e il nome di uno spazio lo portano lì; `tt`, `nn`, `bb` seguiti da
  uno spazio ne fanno una task, una nota, un bookmark, con ciò che era scritto (`Backspace` subito dopo
  rimette le lettere). La (i) in alto, o `Ctrl /`, apre la guida: la racconta Pallino, la mascotte. **Search** (`Ctrl K` o `/`): task e note, anche
  "due this week", "assigned to me", il nome di uno spazio; sotto ogni nota trovata, la riga dove compare la parola.
  Le note si cercano in un indice FTS5 (trigrammi: una parola si trova anche dentro un'altra, come sul telefono).
- In Add, **Core · TypeScript** permette di [provare il parser Kotlin/JS condiviso con Android](docs/CORE-KOTLIN.md).
  **Compare** confronta i risultati sulla bozza corrente. La scelta vale fino alla ricarica della scheda.
- **Tasto destro** su una task o sulla scheda di una nota: ciò che vi si fa senza aprirla. Task: Edit, Complete, In
  progress, il giorno e la priorità, Assign to, la sua nota, Delete; note: Open, Edit, Open in a new tab, Pin, Archive,
  Save as template, Delete. Il menu ha la tastiera; con `Shift` e su parole selezionate resta quello del browser. Sul
  telefono è la **pressione lunga**: lo stesso menu, sotto ciò che si tiene premuto.
- In **Profile**, **Save name** salva nome e cognome insieme. Se hai effettuato l’accesso, Pallino Cloud richiede
  entrambi e il salvataggio avvia la sincronizzazione. Il **tema** è come sul telefono dalla 0.26 (*Pallino*, carta e cacao dal beige e dal marrone del marchio,
  titoli in Literata e testo in Inter; *Typewriter*, carta e inchiostro, tutto in iA Writer Quattro; *Fireworks*, Pallino
  con i colori degli spazi liberi: cornice e intestazioni nel colore dello spazio, con *All spaces* la cornice che passa
  per i colori di tutti, e le note, le loro schede e la nota aperta su una sfumatura del colore del loro spazio;
  *Dracula*, con Alucard in chiaro, titoli in JetBrains Mono; *Material You* è del telefono, che ha i colori dello
  sfondo: qui c'è solo se già scelto lì, e ha quelli di Pallino), ognuno **chiaro o scuro** (o come il computer), il
  **carattere delle note** (quello del tema, System, Inter, Atkinson Hyperlegible, Literata o iA Writer Quattro; il
  codice sempre in JetBrains Mono); tutti fuori da Fireworks hanno cornice e intestazioni grigie, con il colore dello
  spazio su nome, icona e pulsanti principali. Tema e carattere hanno le chiavi del telefono (`appTheme`, `noteFont`;
  una scelta di prima, *High* o *Extra high colour* o *Material You*, diventa quella del telefono),
  mattina-pomeriggio-sera, promemoria su questo computer (API Notification,
  con l'app aperta; solo delle task tue o di nessuno, come sul telefono: quelle di un altro le ricorda a lui), backup e
  ripristino nel formato del telefono, note in `.zip` (Markdown o `.pallino`), demo, cancella tutto,
  stato dello storage. **Trash** per 30 giorni.
- **Offline**: l'app si apre dalla cache del service worker, sulla sezione usata l'ultima volta; i dati restano nel
  browser (OPFS), anche con più schede aperte: una tiene il database, le altre le parlano.
- **Le liste senza il testo**: Notes, i conteggi e i selettori leggono le note senza il loro testo (solo l'inizio, per
  le schede); il testo intero lo legge solo la pagina della nota. Filtri delle caselle e ricerca girano nel worker, dove
  il testo è. Tornando da una nota la lista è dove era rimasta.
- **Pallino Cloud**: Profilo → Pallino Cloud (o il benvenuto, su un computer nuovo) accede o crea un account; task, note,
  liste, bookmark, progetti e spazi restano allineati con il telefono e con gli altri computer, con lo stesso protocollo e
  le stesse regole dell'app Android (`docs/WEB.md`, «Pallino Cloud»). Spazi condivisi con un link d'invito e il suo
  QR (apre `/invite`), membri, «Leave»; la *History* di una nota dalle versioni del server; in Profilo ciò che il server ha
  rifiutato. Si lavora sempre sulla copia del browser: ciò che cambia offline parte al ritorno della rete.
  **Chiavi API** (Profilo → Pallino Cloud → *API keys…*): per i programmi che agiscono per te, con ciò che ognuna può
  fare spazio per spazio, il segreto mostrato una volta, rinomina, cambio dei permessi con la password, revoca.
- **Niente si perde**: ciò che è scritto in una nota e non è ancora salvato va in un diario sincrono quando la scheda si
  chiude, e torna nella nota al prossimo avvio se nessuno l'ha cambiata nel frattempo.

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

Con Pallino Cloud l'app parla solo con la propria origine (CSP `connect-src 'self'`, più Google AI Studio per Tidy): è pallino-cloud a servirla, accanto
all'API, con `WEB_DIR` puntato alla build (vedi il README di pallino-cloud, «App web»):

```bash
npm run build
```

```bash
# in pallino-cloud, con PostgreSQL e le migrazioni applicate
WEB_DIR=/percorso/pallino-web/build REGISTRATION_MODE=open go run ./cmd/api
```

L'app è allora su `http://localhost:8080`, e il link di un invito (`PUBLIC_URL/invite#…`) la apre.

## Immagine

Sulla macchina della release la build arriva in un'immagine (`Dockerfile`): Node la compila, e l'immagine finale è
busybox con la build in `/srv/pallino-web` e `deploy/publish.sh` come entrypoint. Avviata con un volume in `/web`, mette
lì la build ed esce. Lo stack della release di pallino-cloud (`deploy/compose.yaml`, servizio `web`) la esegue prima
dell'API, che serve quel volume con `WEB_DIR`.

```bash
docker build -t pallino-web .
docker run --rm -v pallino-web-build:/web pallino-web
```

- Una build già nel volume è sostituita file per file: ognuno è scritto accanto con un nome nascosto, che il server non
  serve mai, e rinominato al suo posto, con `index.html` per ultimo. Una richiesta non trova mai mezzo file né una
  pagina senza il suo codice, e il server non va riavviato.
- I file con l'hash (`_app/immutable`) delle build precedenti restano 30 giorni, per le schede ancora aperte su quelle;
  gli altri file che la build nuova non ha se ne vanno subito.
- La CI la costruisce e la prova a ogni push (job `image`, dopo i controlli e gli end-to-end), e da `main` la pubblica
  come `ghcr.io/gabrielegroppo/pallino-web:sha-<commit>` (e `:main`). La macchina serve la versione che
  `deploy/compose.yaml` di pallino-cloud nomina in `x-web-image`: un push qui non la cambia finché una release del server
  non nomina il commit nuovo (pallino-cloud, docs/DEPLOY.md, «App web»).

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
- `check:core` verifica le impronte del modulo Kotlin/JS, dei tipi, dei casi condivisi e della licenza. Viene eseguito anche da `build`.
- `check:size`: JavaScript iniziale compresso sotto i 200 KB.
- `test:e2e`: Playwright su Chromium e Firefox (Welcome, Add, filtri, editor, note a pagina intera, ricarica, due schede,
  offline, template, la scheda chiusa subito dopo aver scritto, la board, la pressione lunga e il dito sulla board, le
  liste numerate, Notes come elenco, la settimana e il mese della Timeline, i colori, i coriandoli).
- `test:perf`: le soglie di `docs/WEB.md` §2 sul dataset di 10.000 task e 2.000 note (`npm run gen:dataset`), e
  Notes su un archivio realistico (le stesse task e 3.000 note da 0,5 a 30 KB, circa 14 MB di testo), e la board delle
  10.000 task.
- `test:sync`: il motore di sync, da Node, contro un pallino-cloud vero (`TEST_CLOUD_URL=http://127.0.0.1:8080`, con
  registrazione aperta): due browser di un account, eliminazioni, conflitti di testo e versioni, spazi condivisi, giri a
  più pagine, ID della demo, record rifiutati, cambio di account. Senza `TEST_CLOUD_URL` è saltato.
- `test:cloud`: due browser (Playwright) contro un pallino-cloud che serve questa build (`WEB_DIR`): un account su due
  computer con gli aggiornamenti in diretta, una nota, uno spazio condiviso con un link, un'immagine che arriva
  dall'account, una chiave API fatta, usata, cambiata e revocata.

In CI il job `web` fa i controlli, i test e gli end-to-end; dopo, l'immagine (`image`, qui sopra). Il job `perf`, le soglie
di performance, per ora è spento (`if: false`): le misure cambiano con la macchina di GitHub, si provano in locale. Il job `cloud` avvia pallino-cloud (`dev`)
con PostgreSQL e fa girare `test:sync` e `test:cloud`; serve un token in lettura per pallino-cloud nel secret
`PALLINO_CLOUD_TOKEN` (senza, il job è saltato).

## Struttura

Per layer, poi dominio, con i nomi dell'app Android:

```
src/lib/
  data/<dominio>/            modelli, id, <Dominio>Repository (interfacce)
  data/<dominio>/local/      Sqlite<Dominio>Repository
  data/local/                worker del database, schema generato da Room (e migrazioni), live query, codec delle
                             righe, trigger che segnano le modifiche per il sync (syncMarks.ts)
  data/account/              sessione con Pallino Cloud (token, rinnovo serializzato fra le schede), API dell'account
  data/sync/                 motore di sync (ContentSync), regole degli spazi e di `who`, `data` di note e task;
                             local/: lo store nel worker (SqliteSyncStore); remote/: /v1/sync, SSE, condivisione
  app/CloudContainer.ts      Pallino Cloud cablato una volta: sessione, motore, coordinatore nella scheda leader
  data/transfer/             backup JSON (v8), file .pallino/.md, zip
  logic/<dominio>/           regole: linguaggio delle task, ripetizioni, promemoria, filtri, Markdown, ricerca;
                             logic/sync/KeepInSync: quando sincronizzare
  ui/<dominio>/              <Schermata>.svelte, <Schermata>ViewModel.svelte.ts
  app/AppContainer.ts        un'istanza di ogni repository (PallinoApp)
src/routes/                  rotte sottili: montano la schermata
src/service-worker.ts        cache dell'app, push e clic sulle notifiche (fase 4)
schema/room/                 lo schema esportato da Room
static/diagrams/             Mermaid 11.17.2, lo stesso file dell'app Android (disegna i diagrammi delle note)
scripts/                     schema, dataset, server statico, controllo del peso
tests/                       Playwright
```

Le ViewModel espongono `uiState = $state.raw(…)` e un metodo per azione; i componenti non toccano repository né SQL.

## Licenza

GPL-3.0-or-later, come l'app Android. Le icone vengono da `pallino-icon` (l'icona *Pop*, dalla 0.25 del telefono); i
caratteri Inter, Literata, Atkinson Hyperlegible Next, JetBrains Mono (Fontsource) e iA Writer Quattro (SIL OFL), la
tavolozza di Dracula (MIT; `static/licenses/`) e Mermaid (MIT, `static/diagrams/LICENSE-mermaid.txt`) sono serviti
dall'app, senza richieste a terzi.
