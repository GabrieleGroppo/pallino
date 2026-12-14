# pallino

A good looking task app.

Icona **Pop** da [pallino-icon](pallino-icon/README.md), nel launcher Android (anche con icone a tema),
nella barra di stato delle notifiche (la versione monocromatica) e nel logo dentro l’app.

## Beta offline per Android (Kotlin + Jetpack Compose)

App nativa nata dal design "Task app – Capture & Tasks", ora in **beta offline**: i dati stanno in un database
Room (SQLite) sul telefono. La rete serve alle anteprime web dei bookmark, all'AI cloud se scelta e a
**Pallino Cloud**, se lo si attiva nelle impostazioni: tiene nell'account il profilo (nome e cognome), gli space
(nome, colore e prompt, anche condivisi con altri account), i progetti, le note con le loro immagini e le task. Cosa manca per la beta è in [docs/BETA.md](docs/BETA.md).

### Cosa funziona

**Capture**
- Campo task con riconoscimento del linguaggio naturale (in inglese e in italiano):
  `tomorrow 5pm`, `by friday`, `!!!` / `!!` / `!` (urgente / alta / media, da soli), `#tag`,
  `&progetto`, `@nome`, `at luogo`, `~1h30` (quanto dura). I chip sotto il campo e i tile si accendono man mano che scrivi.
  In italiano: `domani`, `dopodomani`, `stasera`, `lunedì`…`domenica` (anche senza accento), `la prossima settimana`,
  `alle 17`, `alle ore 18.30`, `alle 5 di pomeriggio` (un'ora da 1 a 6 da sola è di pomeriggio: `alle 5` sono le 17),
  `entro venerdì` / `scadenza venerdì`, i luoghi noti con `a`, `al`, `alla`, `all'`, `in`, `presso`; e i promemoria:
  `;domani mattina`, `;stasera`, `;venerdì alle 18`. Un orario che non esiste (`17:75`, `25:00`) resta nel titolo.
  L'interfaccia resta in inglese.
- **Parti del giorno**: `domani mattina` / `tomorrow morning`, `venerdì pomeriggio` / `friday afternoon`,
  `domani sera` / `tomorrow evening` danno alla task l'ora della parte del giorno: 10:00, 16:00 e 21:00 di default,
  da cambiare nel Profilo → *Add* → **Morning, afternoon, evening**. Valgono anche per oggi (`stamattina`, `oggi
  pomeriggio`, `questo pomeriggio`, `stasera`, `this morning`, `this afternoon`, `this evening`, `tonight`), dopo una
  ripetizione (`ogni lunedì sera`) e per la scadenza (`entro domani sera`, `by friday evening`). Un'ora scritta vince e
  la parte del giorno dice di che metà è: `domani sera alle 8` sono le 20, `domani mattina alle 5` le 5,
  `tomorrow evening 8:30` le 20:30. Da sola (`leggere la sera`) è una parola del titolo. I promemoria (`;domani
  mattina`) hanno le loro ore.
- **Scadenza**: dice entro quando fare la task, non quando farla: la task non ne prende né il giorno né l'ora, e non
  avvisa. Con solo la scadenza la task resta senza data, nella Inbox (le scadenze più vicine in cima); `domani alle 9
  entro venerdì alle 12` è da fare domani alle 9, entro venerdì alle 12. Può avere un'**ora**: quella subito dopo è sua,
  `by fri 5pm`, `by friday at 17:30`, `entro venerdì alle 12`, `scadenza lunedì ore 18.30`; un'ora da sola è una
  scadenza nel giorno della task, o oggi: `by 5pm`, `domani entro le 12`, `entro le 5 di pomeriggio`. Senza ora vale per
  tutto il giorno. Il suo effetto è in Focus, che la porta in alto da sola, e nei riepiloghi del mattino e della sera.
- **Durata** con `~` ("circa"), staccata dal resto: `~15m`, `~30min`, `~45 min`, `~1h`, `~1h30`, `~1h 30m`, `~1.5h`,
  `~2 ore`, `~1 ora`, `~20 minuti`; da un minuto a un giorno. Dice quanto prende la task, mai quando (`~2 ore` non è
  un orario) e un numero senza unità (`~30 pagine`) resta nel titolo. Scrivendo `~` la barra sopra la tastiera propone
  15 min, 30 min, 1 h e 2 h, e una durata già intera ("~45m") compare per prima, spuntata. Nella lista va dopo l'ora
  ("3:00 PM · 1 h 30 min"), o da sola con la clessidra; la pagina della task ha *Duration*, l'editor le scelte None,
  15 min, 30 min, 1 h, 2 h e *Other…* (ore e minuti). Le ripetizioni la tengono, i sottotask no. È la base del planning
  che verrà: con un giorno e un'ora, una task è un blocco della giornata.
- Scrivendo `&` la barra sopra la tastiera suggerisce i progetti dello spazio (o "New …"); un `&nome`
  che non esiste ancora crea il progetto al salvataggio. Vale anche nelle note.
- Scrivendo `@` in una task la barra sopra la tastiera propone chi la deve fare: tu (*You*, per `@me`, `@io` o il tuo
  nome) e le persone dello spazio il cui nome, o una sua parola, comincia con quello che è scritto; toccandone una si
  scrive il suo `@nome`. Nelle note `@` resta per le date e i template.
- Pulsante unico: con testo diventa invio e salva il task nella lista Tasks.
- **Clear**: quando c'è qualcosa di scritto, in basso a sinistra un pulsante svuota tutto (task, testo della nota,
  progetto scelto) per ripartire da capo senza tenere premuto Backspace; il toast ha *Undo*. Modalità e spazio restano.
- Task / Note / Bookmark si sceglie con i pulsanti in alto (niente più doppio tap), con una vibrazione a ogni cambio come per
  lo spazio. Accanto, lo spazio ha la grafica
  delle altre schermate (come nella pagina di una task o di una nota): il pallino del suo colore e il nome, più le
  frecce che dicono che un tocco lo cambia. La sua pillola è alta quanto il selettore, e il modo scelto lo riempie
  in altezza: le due pillole stanno sulla stessa riga, con gli stessi bordi. Cambiando spazio il nome scorre su o
  giù come i pallini.
- Tap o trascinamento sui pallini a destra per cambiare spazio, con una vibrazione a ogni cambio.
  Il testo lascia ai pallini la sua striscia a destra: le maniglie degli elementi di una lista non finiscono sotto di
  loro. Stanno a metà dello schermo; con la tastiera aperta salgono quanto serve, restando sopra Preview e il tasto
  d'invio. Gli swipe fuori dal selettore non cambiano spazio.
- **Bookmark** (sperimentale): incolla un URL e vengono caricati titolo, descrizione e immagine pubblica della pagina
  (Open Graph, Twitter Card o titolo HTML). Un indirizzo scritto a mano si carica quando lasci il campo (o con Fine),
  se ha un punto nel nome: mentre lo scrivi l'app non chiede niente al sito. *Load preview* la chiede comunque,
  *No preview · Try again* la richiede se non è arrivata. Senza `https://` serve un punto nel nome (`goo` non è un link).
  Titolo e annotazioni sono modificabili; senza rete o senza metadati si può salvare comunque il link.
  In **Notes** i bookmark stanno insieme a note e liste, con un simbolo segnalibro, immagine quando disponibile,
  filtro *Bookmarks*, pin e archivio. *Open website* apre il browser; *Edit* modifica il Markdown completo.
  Il corpo è Markdown normale: un paragrafo con il link `[Titolo](<https://sito.it> "bookmark")` e, sulle righe
  subito sotto, l'immagine `![Preview](<https://sito.it/foto.jpg>)` e la descrizione come `> citazione`, quando il
  sito le ha; dopo una riga vuota le annotazioni personali (una citazione con cui iniziano resta una citazione loro).
  Quello che scrive il sito ha i segni preceduti da `\`, così non diventa tag, progetto o stile.
  Il titolo del link `"bookmark"` permette di riconoscerlo anche importando un `.md`; `.pallino`, zip e backup
  conservano tutto. Le immagini sono URL remoti, con cache locale: il backup conserva il riferimento, non il file.
  Tag e progetti si leggono nelle annotazioni e nei titoli scritti dall'utente, senza alterare URL o metadati web.
- **Condividi → Pallino** dal browser o da un'altra app apre un salvataggio rapido del bookmark, fatto come Add in
  modalità Bookmark e nel colore dello spazio: la pill dello spazio passa al successivo, quella accanto sceglie uno dei
  suoi progetti (c'è solo se lo spazio ne ha; cambiando spazio si toglie), poi titolo (quello della
  pagina finché non ne scrivi uno), link con l'anteprima, annotazioni e *Save to …*. L'anteprima si carica da sola,
  ma puoi salvare anche prima che sia pronta. Dopo il salvataggio torni all'app di partenza; la bozza in Add resta intatta.
  Se il testo condiviso contiene più link, il primo diventa il bookmark e il testo completo resta nelle annotazioni.
- Note in Markdown, scritte direttamente: `# titolo` (fino a `######`; `###` e i più piccoli hanno la stessa misura),
  `- elenco` (o `+`), `1. elenco` (o `1)`), sotto-elementi fino a tre livelli in anteprima, `- [ ] to-do`, `> citazione`
  (con una barra a sinistra; le righe di seguito sono una citazione sola, anche quelle di testo subito sotto senza `>`;
  `>>` va più dentro, con una barra sua; Invio
  continua con `> `, Invio su un `> ` vuoto la chiude), callout come su GitHub e Obsidian: `> [!NOTE]` (o `[!TIP]`,
  `[!WARNING]`, `[!info]`, qualsiasi tipo) sulla prima riga fa un riquadro con quel titolo, o con quello scritto dopo
  (`> [!TIP] Porta l'acqua`); `[!TIP]-` è chiuso e `[!TIP]+` aperto, un tocco sul titolo lo apre e chiude,
  `---` (o `***`, `___`) per una linea,
  `**grassetto**` (o `__grassetto__`), `*corsivo*`, `***entrambi***`, `_sottolineato_` (altrove `_x_` è corsivo: l'export
  Markdown lo toglie), `~~barrato~~`, `==evidenziato==`, `` `codice` `` (scritto com'è), `\*` per un simbolo che resta
  tale (`\#1` non è un tag), e `#tag` ovunque nel testo (filtrabili in Notes). Gli stili vanno uno dentro l'altro.
  Blocchi di codice tra ```` ``` ```` (o `~~~`), con la lingua dopo i primi: in anteprima com'è scritto, in un riquadro
  che scorre di lato e si copia tenendo premuto; nella scheda le prime tre righe. Quello che c'è dentro non conta come
  tag, to-do, titolo o task, e Invio non continua le liste. Un blocco non ancora chiuso resta testo.
- **Liste in una nota**: scrivendo in Live, accanto a ogni elenco con almeno due elementi o un to-do c'è una piccola
  pillola a destra, sempre sulla prima riga della lista, così scrivendo non si sposta: per i to-do dice quanti sono
  spuntati ("2/5", piena quando lo sono tutti), altrimenti è una maniglia. Un tocco apre la lista nel pannello che scende
  dall'alto, come una tabella: un elemento per riga, da spuntare e da spostare con la sua maniglia (con TalkBack *Move
  up* / *Move down*) insieme ai suoi sotto-elementi, che restano sotto di lui; i numeri si riscrivono nel nuovo ordine.
  *Uncheck all* toglie tutte le spunte. **Checked to the bottom** fa della lista una lista della spesa: da allora un
  to-do spuntato, ovunque lo si spunti (nel testo, col lucchetto, nel pannello), scende in fondo con i suoi
  sotto-elementi, dopo quelli ancora da fare e prima di quelli già spuntati (un sotto-elemento dentro il suo gruppo); tolta
  la spunta, torna ultimo tra quelli da fare. La lista lo ricorda in una riga sopra di sé, un commento
  (`<!-- pallino: done-last -->`, `DONE_LAST` in `logic/notes/NoteLists.kt`), che non si vede: in Live sparisce col suo a
  capo (scritta com'è solo sulla riga del cursore, o in Markdown) e a dirlo è una freccia ↓ sul pulsante della lista;
  l'anteprima, le altre app e le versioni precedenti non la mostrano e lasciano la lista com'è. Backspace all'inizio del
  primo elemento, o Canc alla fine della riga sopra, uniscono le due righe che si vedono e la riga nascosta va con loro.
  Spegnere l'interruttore toglie la riga. Chiuso il pannello (la spunta, Indietro, un tocco sotto), la lista torna nel
  testo com'è, un solo passo di *Undo*. Un elenco è fatto di righe di elementi una dopo l'altra (con le righe rientrate
  che continuano un elemento); una riga vuota, un paragrafo o un blocco di codice lo chiudono (`logic/notes/NoteLists.kt`).
  Tabelle come su GitHub: `| A | B |`, sotto `|---|--:|` (`:-:` al centro, `--:` a destra), poi le righe; in anteprima
  l'intestazione in grassetto su una fascia sua, una linea tra le righe, celle con stili e link; una tabella stretta
  prende la larghezza della pagina, una larga scorre di lato. Nella scheda le prime righe.
  Le note a piè di pagina non ci sono: `[^1]` e `[^1]: …` restano come sono scritti. Link per riferimento: `[parole][id]`,
  `[id][]` o `[id]`, con `[id]: https://…` su una riga (che in anteprima non si vede).
  Formule come in LaTeX: `$x^2$` nel testo, `$$ x^2 $$` da solo su una riga o tra due righe `$$` per un blocco al centro,
  che scorre di lato se è lungo (quelle in linea più larghe della pagina si tagliano al bordo). Funzionano anche in
  tabelle, citazioni e schede. I prezzi restano testo: il `$` che apre non ha spazi dopo né lettere o cifre prima, quello
  che chiude non ha spazi prima né lettere o cifre dopo (`da $5 a $10`, `US$5`, `$HOME/$USER`); `\$` è sempre un dollaro,
  e serve quando sulla stessa riga capita `$10 e 5$`. Quello che c'è dentro non conta come tag, to-do, titolo o task, un
  blocco non chiuso resta testo e una formula che non si può disegnare si vede com'è scritta.
  **Diagrammi** come su GitHub e Obsidian: un blocco ```` ```mermaid ```` (flowchart, sequence, class, state, ER,
  gantt, pie, mindmap e gli altri tipi di [Mermaid](https://mermaid.js.org)) in anteprima è il diagramma, nei colori
  dello spazio, al centro della pagina; un tocco lo apre a schermo intero, dove si ingrandisce. Lo disegna Mermaid
  11.17.2 dentro l'app, senza rete; una volta disegnato resta nella cache e la nota lo mostra subito. Nella scheda se
  ne vede la miniatura, nel PDF di **Print or save as PDF** è in bianco e nero. Il testo resta com'è scritto (export,
  sync, ricerca), e dentro non ci sono tag, to-do né task. Un diagramma con un errore si vede come codice, con l'errore
  sotto; oltre 20.000 caratteri resta codice.
  Link `[testo](https://…)`, `<https://…>` e indirizzi scritti così come sono (`https://…`, `www.…`): in anteprima si
  aprono con un tocco; incollando un indirizzo su parole selezionate diventano `[parole](indirizzo)`. Dentro un link o
  un indirizzo `#` e `&` non sono tag né progetti.
  **Testo da una foto** (OCR): in modifica il pulsante con la cornice e le righe, nella barra dopo **Picture**, apre il selettore
  di foto di sistema e scrive il testo della foto dove c'è il cursore, su righe sue; la foto non resta nella nota. Lo
  stesso da **Notes → ⋯ → Note from a photo**, che ne fa una nota nuova dello spazio mostrato (con *All*, quello di
  Add) e la apre, e da Add in modalità Note con la tile **Photo text**. Di default la foto si legge sul telefono con
  il riconoscimento del testo di ML Kit, che Google Play services installa e fa girare: niente della foto lascia il
  telefono (ML Kit manda a Google solo statistiche anonime sull'uso della sua API), le righe restano come sono, e la
  scrittura a mano si legge poco. La variante `foss` non ha librerie Google: lì si legge solo nel cloud. Con
  **Profile → AI → Text of photos in the cloud** la foto, ridotta a 2048 px e senza i dati della fotocamera, va a
  Gemini con la propria chiave (come l'estrazione di task, vedi sotto), che legge anche la scrittura a mano e
  restituisce Markdown: titoli, elenchi, to-do spuntati o no, tabelle. Una foto senza testo, una chiave mancante e
  gli altri errori hanno messaggi propri.
  Immagini: in modifica **Picture** apre il selettore di foto di sistema (nessun permesso) e scrive
  `![](img/<impronta>.webp)` su una riga sua dove c'è il cursore, come sul web. Il file, ridotto a 2048 px e senza i dati della fotocamera, sta
  nell'app con il nome dato dall'impronta SHA-256: la stessa foto in due note è un file solo. Da sola su una riga è un
  blocco a tutta larghezza, con le parole tra le parentesi quadre sotto come didascalia (`![Al mare](img/…)`); un tocco
  la apre a schermo intero, dove si ingrandisce. Nella scheda se ne vede la miniatura. Un'immagine dal web
  (`![](https://…)`) resta un link da toccare: aprire una nota non chiede niente alla rete. Esportata, una nota con
  immagini diventa uno zip con il `.md` (o `.pallino`) e la cartella `img/`, che le altre app leggono; così anche
  "Export all notes" e il backup (`backup.json` e `img/`), che si importano di nuovo con le loro immagini. Un'immagine
  che nessuna nota e nessuna voce del cestino mostra più si cancella dopo qualche giorno. Il backup di Android sul
  cloud non porta le immagini (25 MB di limite); il passaggio diretto a un altro telefono sì. Con Invio su un elemento
  di lista non vuoto
  la riga successiva riparte con lo stesso prefisso; su un elemento vuoto la lista si chiude.
  Una nota non ha titolo sopra il testo: è il suo testo (vedi **Notes**). Scrivendo una nota, sopra la tastiera c'è la
  **barra della formattazione**, la stessa del web, con **Preview** alla sua fine: il titolo (*Heading 1–3*, *Text*),
  il to-do, gli elenchi (puntato, numerato, *Indent* e *Outdent* di due spazi), grassetto e corsivo,
  evidenziato/sottolineato/barrato/codice, link, tabella, **Picture**, il testo da una foto e **⋯** con citazione,
  callout, blocco di codice, formula, linea, *Undo* e *Redo*. Scrive il Markdown che si scriverebbe a mano (nei menu
  c'è accanto, ma non le scorciatoie da tastiera del web): sulle parole selezionate o su quella del cursore, e di
  nuovo lo toglie; il titolo e gli elenchi valgono per tutte le righe selezionate. Si accende quello in cui è il
  cursore. La tastiera resta aperta, anche con un menu aperto (Indietro lo chiude), e la barra scorre di lato quando
  non ci sta. *Undo* torna indietro di una pausa di scrittura o di un comando, finché si scrive la nota. Una lista
  tiene la sua riga di spunte e rientri, con **Preview** che galleggia sulla pagina. Dal menu **⋯** di una nota, **Print or save as PDF** apre la stampa di sistema, dove
  "Salva come PDF" fa un PDF della nota con le sue immagini (le formule vi compaiono come LaTeX). In **Notes**, il
  menu **⋯** in alto (con Templates e Archive) ha **Import notes**, che aggiunge le note di un `.md`, di un `.pallino` o di uno zip (con le
  immagini) allo space mostrato.
- **Preview** è un pulsante flottante sopra quello di invio, come Edit ↔ Preview nella pagina della nota: compare
  quando c'è qualcosa di scritto e, acceso, diventa **Edit** per tornare a scrivere.
- **Project** è una tile sotto il testo e nella riga sopra la tastiera. I menu aperti dalla
  riga non chiudono la tastiera.
- **Shortcuts**: accanto a Project, una tile per ogni scorciatoia che si scrive. In fondo alla pagina si vede
  solo la prima riga, due tile (Project e Date, o le prime due); tirando su quello spazio (o toccando la sua maniglia)
  salgono le altre, più piccole e tre per riga, tirandolo giù tornano sotto, e Add ricorda come lo si è lasciato. Ogni tile dice cosa c'è già scritto (si
  accende come i chip) e apre un foglio dal basso che **scrive nel testo** quello che si digiterebbe, così il testo
  resta l'unico posto da cui la task è letta: per una task *Date* (oggi, domani, il weekend, la prossima settimana o
  una data scelta; mattina, pomeriggio e sera con le ore del Profilo, o un'ora scelta), *Priority* (`!!!`, `!!`, `!`),
  *Reminder* (le stesse proposte di `;`, o scritto: `fri 18:00`, `30m`), *Deadline* (`by fri 18:00`), *Duration*
  (`~30m`, o scritta: `45`, `1h30`), *Tags* (quelli già usati nello spazio, i più usati prima, o uno nuovo: "due parole"
  diventa `#due-parole`; toccarne uno scritto lo toglie), *Person* (tu, `@me`, le persone dello spazio per nome, o un
  altro), *Place* (i known locations, o un altro) e *Repeat* (every day, weekday, week, month, year). Per una nota
  *Tags* (su una riga di soli tag in fondo, come li riscrive l'app), *Date* (la data, o data e ora, nel punto del
  cursore: come `@date` e `@datetime`), *To-do* (una riga `- [ ] ` e il cursore pronto a scriverla) e *Template*
  (quando ce ne sono: il suo Markdown nel punto del cursore, come `@nome`); per una lista *Tags* e *Date* nel titolo.
- **L'editor delle note, anche su Add**: una nota si scrive su Add come nella sua pagina, senza titolo, con la barra
  della formattazione sopra la tastiera (con *Project* in testa, *Undo* e *Redo*, *Picture* e il testo da una foto).
  Anche una task si scrive nello stesso editor (a caratteri grandi), ma la sua barra ha altro: *Project*, poi le
  scorciatoie della task nell'ordine del Profilo (*Date*, *Priority*, *Reminder*, *Deadline*, *Duration*, *Tags*,
  *Person*, *Place*, *Repeat*), accese quando sono scritte, e *Undo*/*Redo*; ognuna apre il suo foglio e, chiuso,
  si torna a scrivere. Una lista ha il suo titolo sopra gli elementi, e nella barra spunte o pallini, *Indent*, *Outdent* e *Project*. La barra di task e liste segue
  l'interruttore *Above the keyboard* dei quick toggles.
  Ogni foglio ha *Remove* quando c'è già qualcosa; un valore scritto che non si legge (una durata come `presto`) lo dice
  e non scrive niente.
- Sono accese di default; si spengono dal Profilo → *Add* → **Quick toggles**, un foglio dal basso come quello della
  barra di navigazione con tre interruttori (*Under the text*, *Shortcuts*, *Above the keyboard*; *Reset* li riaccende).
- **Quick toggle order** (Profilo → *Add*): l'ordine di tutte le tile, Project compreso, con le frecce come per
  la barra di navigazione; ogni modalità mostra le sue in quell'ordine, e le prime due che ha sono la riga sempre
  visibile. In cima un'anteprima dice quali sono per Task, Note e Bookmark; *Reset* torna all'ordine di partenza
  (Project, Date, Priority, Reminder, Deadline, Duration, Tags, Person, Place, Repeat, To-do, Template).
- Scrivendo `at ` la riga sopra la tastiera propone i **known locations** del Profilo; un luogo noto è
  riconosciuto anche se ha più parole ("at the main library").
- **Promemoria** con `;` (uno solo, senza chiusura): `;tomorrow morning` (domani alle 9), `;fri 18:00`, `;evening`,
  `;10am`, oppure quanto prima della task: `;30m`, `;1h`, `;1d`. Giorno e ora del promemoria non diventano quelli della
  task (`Renew passport by fri ;thu evening`). Mattina 9:00, pomeriggio 15:00, sera 19:00, notte 21:00; un giorno da
  solo vuol dire la mattina, un'ora già passata oggi vuol dire domani. Scrivendo `;` la riga sopra la tastiera propone
  "10 min before", "1 h before", "1 day before" (se la task ha una data), "This evening", "Tomorrow morning/evening".
  Un promemoria relativo segue la task se la sposti; uno a un momento preciso resta lì.

**Focus** (il pallino nel cerchio): le task aperte raggruppate per importanza in *Do now*, *Up next* e *Later*,
ognuna con il motivo della scelta (priorità, scadenza, data, assegnatario). Una scadenza basta da sola: scaduta (anche
oggi, passata la sua ora) o di oggi è *Do now*, di domani in cima a *Up next*, entro tre giorni in *Up next*. Nel prototipo la
"scelta dell'AI" è un punteggio a regole. **Review today** passa le task di oggi una alla volta,
in ordine di priorità, stile Tinder: swipe a destra = fatta, a sinistra = scarta, in su = domani, in giù = salta
(o i quattro pulsanti), con Annulla per l'ultima scelta. **Skip** non cambia la task: la mette da parte e passa alla
successiva. Finite le altre, la review dice quante ne hai saltate e *Review skipped* le ripropone (nello stesso ordine,
senza quelle fatte nel frattempo); *Back to Focus* le lascia lì, ancora per oggi.

**Pallino in Focus**: in cima a Focus c'è Pallino, la mascotte, nel suo quadrato notte come nell'icona, con una
riga che dice come sta e perché; sotto, nella stessa card, il pulsante *Review today* con quante task ci sono per oggi
(senza task per oggi non c'è). La card resta in alto quando la classifica scorre. È **felice** per 10 minuti dopo una task fatta (ovunque, non solo in Focus) e quando
non resta niente; **preoccupato** se una scadenza è entro due giorni (dice quale) o se una o due task sono in ritardo;
**triste** con tre task in ritardo o più (giorno o scadenza passati). Conta le task che Focus mostra, quindi lo spazio
scelto e senza quelle degli altri. Occhi e bocca cambiano con l'umore; ogni tanto sbatte le palpebre e si guarda
intorno, se è preoccupato suda, se è triste gli scende una lacrima; salta a ogni task fatta e quando lo tocchi. Tra un
gesto e l'altro non disegna niente, e con le animazioni del telefono spente sta fermo. In Focus il toast con *Undo* sta
in basso, sopra la barra, per non coprirlo.

**Coriandoli e razzi**: spuntare una task (dalla lista, dalla sua pagina, da Focus, dalla review o da Timeline) lancia i
coriandoli dagli angoli in basso. Per una task **urgente o ad alta priorità** (`!!!` o `!!`) Pallino sale invece dal
basso: i pallini sopra la sua testa, le task, provano a scappare, e lui li abbatte con un razzo ciascuno; ognuno colpito
diventa una spunta, l'ultimo, quello bianco, esplode in coriandoli. Durano 3 secondi, non fermano i tocchi e non partono
dalla notifica (*Done*) né togliendo la spunta o con *Undo*. Con le animazioni del telefono spente non partono.

**Le task degli altri su Focus e Timeline**: Focus e Timeline mostrano quello che tocca a te, quindi lasciano fuori le
task assegnate a un'altra persona; restano le tue e quelle di nessuno. Sulla Timeline non occupano neanche la linea: il
loro tempo è di chi le deve fare. Negli spazi di cui sei owner (quelli solo tuoi e quelli che hai condiviso tu),
Profilo → *Focus and Timeline* → **Tasks assigned to others** le fa vedere di nuovo (in Focus perdono qualche punto,
come prima); in uno spazio che un altro account condivide con te restano fuori comunque. Tasks e Search le mostrano
sempre, con i loro filtri.

**Pomodoro** (il pomodoro in alto a destra in Focus): un timer per lavorare a blocchi. Toccandolo si apre la sua
pagina, con un anello che si svuota col tempo che resta; sotto, la durata del **Focus** (a passi di 5 minuti, da 5 a
180; 25 se non la cambi) e della **Break** (a passi di 1 minuto, da 1 a 60; 5 se non la cambi), che si cambiano con − e
+ quando nessun pomodoro è in corso. *Start* fa partire il focus; finito il focus parte da sola la pausa, finita la
pausa il pomodoro è concluso e la pagina è pronta per il prossimo. Mentre è in corso: **Pause**/*Resume*, **Skip**
(durante il focus fa partire subito la pausa, durante la pausa chiude il pomodoro) e **Stop**. Va avanti anche ad app
chiusa: una notifica (canale *Pomodoro*) suona alla fine del focus ("Time for a break", con il conto alla rovescia della
pausa) e alla fine della pausa ("Break over"); toccandola si apre la pagina del pomodoro. Come i promemoria, suona al
minuto con gli allarmi esatti; senza, o con le notifiche spente, la pagina lo dice e *Allow* apre l'impostazione. Mentre
un pomodoro è in corso, il pomodoro in Focus mostra il tempo che resta. Le durate sono preferenze (vanno nei backup); il
pomodoro in corso resta sul telefono (non va nei backup né in Pallino Cloud).

**Timeline** (sperimentale; la linea con i blocchi): la giornata dall'alto verso il basso, nello spazio scelto nel menù o
in tutti insieme. Con uno spazio scelto, le task con un'ora degli altri restano sulla linea, sottili e sbiadite e senza
cerchio (un tocco le apre): il loro tempo è occupato, quindi il tempo libero è lo stesso in ogni spazio; non sono invece
in Anytime, nel riepilogo e nei punti dei giorni, e due di loro che si sovrappongono non lo dicono.
In alto **Anytime**: le task del giorno senza ora e, oggi, quelle rimaste indietro (*Overdue*, con il loro giorno) e quelle
senza giorno la cui scadenza è oggi o è passata; prima le rimaste indietro, poi le scadenze, poi le altre per priorità,
le fatte in fondo. Sotto, la **timeline**: le task con un'ora, dalla prima, ognuna una pillola del colore del suo spazio
(con l'iniziale dello spazio) lunga quanto la sua durata (`~1h30`); senza durata è un momento, una pillola tonda. A
sinistra l'ora d'inizio e, se il blocco è abbastanza lungo, quella di fine. Tra due task il **tempo libero** (da un quarto
d'ora in su), oggi la linea rossa di **Now**; una task in corso si riempie man mano e dice quanto manca ("Now · 50 min
left"); una che comincia prima che finisca quella sopra dice *Overlaps*. Un tocco apre la task, il cerchio la spunta (con
Undo): le fatte restano al loro posto, barrate. In cima il riepilogo ("7 to do, 1 done · 4 h 15 min planned") e la
**settimana** del giorno mostrato, da lunedì a domenica, con un punto dove c'è qualcosa da fare e oggi cerchiato:
toccando un giorno si vede il suo piano, anche di un giorno passato (ciò che c'era quel giorno, le fatte barrate); uno
swipe la porta alla settimana prima o dopo. Sotto, una **maniglia**: tirata giù (o toccata) apre il **mese**, con le frecce
per i mesi prima e dopo (anche con uno swipe) e gli stessi punti; un giorno toccato si apre e il mese resta aperto,
per guardarne un altro: la maniglia, spinta su o toccata, lo richiude. Lontano da oggi (un altro giorno, o un'altra
settimana o mese in vista) compare in alto, accanto a Search, **Today**: un calendario con il giorno di oggi, come
nelle app di calendario, che ci torna. Un nuovo giorno riparte da oggi. Gli
eventi dei calendari si leggono una settimana alla volta. Le ripetizioni compaiono
solo al loro prossimo giorno. Nella barra in basso va dopo Focus; chi aveva già scelto l'ordine delle schede la trova in
fondo e la sposta o la nasconde da Profilo → *Navigation*.

**I calendari del telefono sulla Timeline**: Profilo → *Timeline* → *Your calendars on Timeline* chiede il permesso di
leggere i calendari (solo lettura: Pallino non li modifica); poi la riga *Calendars on Timeline*, chiusa, dice quali
sono mostrati e quanti su tutti ("Personale, Lezioni and 1 more · 3 of 8"); toccandola si apre l'elenco per account, in
cui si spuntano quelli da mostrare, e toccandola di nuovo si richiude.
Se il permesso è stato negato, la riga apre la pagina di Pallino nelle impostazioni del telefono. I loro eventi sono
sulla linea insieme alle task, in ogni spazio: una pillola bordata del colore del calendario, con l'icona del
calendario e senza cerchio (non c'è niente da spuntare); sotto il titolo l'ora, il calendario e il luogo. Il loro tempo
non è libero, e una task che comincia durante un evento dice *Overlaps*; a parità d'ora l'evento viene prima. Di un
evento che comincia il giorno prima o finisce il giorno dopo conta la parte in quel giorno. Quelli di tutto il giorno
(o che lo coprono tutto) sono in **All day**, in cima, con "Until …" se durano più giorni. Gli eventi non contano tra le
cose da fare né nel tempo pianificato: il riepilogo dice quanti sono ("· 3 events"). Un tocco apre l'evento nell'app del
calendario. Non ci sono gli eventi annullati né quelli rifiutati. La scelta dei calendari va nei backup: un calendario
di un account (Google, Exchange) è riconosciuto anche su un altro telefono, uno solo del telefono no.

**Subtask** (due livelli: task e subtask, una subtask non ha subtask): nella lista Tasks stanno rientrate
sotto il genitore, che mostra "2/3" e si può chiudere. Le subtask si fanno **per associazione**: si scrive
la task come sempre, poi nella sua pagina *Make it a subtask of…* (o, dal genitore, *Attach a task as
subtask*). *Parent task* mostra il genitore con *Change* e *Remove*. Una subtask prende i tag (prima quelli del genitore, tre in tutto) e il progetto del genitore (se il
genitore non ne ha, tiene il suo); quando il genitore cambia progetto, le subtask che erano nel suo lo seguono. Alberi più profondi delle versioni precedenti
vengono appiattiti sotto la task principale. Completare un genitore con subtask aperte chiede se completarle
tutte; eliminarlo chiede se eliminarle o tenerle un livello sopra. Focus propone le subtask al posto
del genitore, con un'importanza vicina alla sua. Le to-do delle note non diventano subtask.

**Note ↔ task** (collegamento a senso unico): ogni nota ha un UUID e una task può appartenere a una
nota. Dalla pagina della task: *Attach to a note* (elenco delle note dello spazio), *Change*, *Remove*.
Dalla nota, nel menu ✦ **AI**: **Extract tasks** mostra proposte selezionabili e modificabili prima di creare qualsiasi task.
In **Profile → Task extraction** si sceglie **Rules** (predefinita: to-do aperte, righe con data/priorità,
elementi aperti delle liste) oppure **AI**. In **Profile → AI** ogni passo dell'elaborazione AI (l'estrazione
di task e il testo delle foto) gira sul telefono oppure, con l'interruttore **… in the cloud**, su Google AI Studio con
la propria chiave (*bring your own key*, vedi sotto). Sul telefono si usa **Gemma 4 E2B** (scelta iniziale,
2,59 GB) o **Qwen3 0.6B** (614 MB). Ogni modello si scarica su richiesta, con avanzamento e annullamento, e si può
rimuovere; entrambi possono restare sul dispositivo. Il download verifica dimensione e SHA-256 prima
che il modello diventi utilizzabile. I modelli sono esclusi dai backup dei dati e da quelli Android.

L'AI locale usa LiteRT-LM direttamente sul dispositivo: il testo della nota non viene inviato a servizi remoti.

**Tidy (task riordinate dall'AI).** Su Add, dove l'AI c'è (il modello scelto è sul telefono, oppure il passo
**Tidy in the cloud** ha una chiave), la barra della task ha ✦ **Tidy**. All'AI vanno sia ciò che è scritto
sia ciò che le regole di Add vi hanno letto (titolo, giorno, ora, scadenza, priorità, luogo); risponde con il titolo
come azione nella lingua della task (*devo ritirare il pane domani alle 7* → *Ritira il pane*) e con la propria
lettura degli stessi campi. Mentre lavora c'è Pallino che pensa (*On this phone* o *In the cloud*), con *Cancel*;
poi la lettura dell'AI **diventa la task su Add**: il campo la riscrive con le parole di Add (il titolo dell'AI, poi
i segni scritti dove AI e regole concordano, così com'erano, *domani alle 7*, e quelli della barra per ciò che l'AI
legge diversamente: *tomorrow*, *at 19:00*, *by mon 17:00*, *!!*, *at Banca*), così chip e scorciatoie la mostrano
e la si cambia come ogni task, con Undo che torna indietro di un passo. Le parole sono rilette con le regole, come le
leggerà Add: tra i modi di metterle si sceglie il primo che dà la lettura dell'AI (un'ora dopo una scadenza sarebbe
della scadenza, quindi va prima). Il toast dice *Tidied*, con *As written*; anche ✦ sulla barra, ora acceso, dice
*As written* e rimette la task com'era scritta, nel suo space e progetto (di nuovo ✦ la rimette com'era riordinata,
senza chiedere di nuovo all'AI). Dove AI e regole leggono diverso (per esempio *per lunedì*: le regole lo prendono come
giorno, l'AI come scadenza) vince la lettura dell'AI, intera. Tag, persone, durate, promemoria e ripetizioni restano
sempre quelli scritti. Con **Profile → Tidy → Tidy as tasks are saved** ogni
task scritta o dettata su Add viene riordinata dopo il salvataggio, in background: un toast dice cosa è diventata, con
*Undo*; una task cambiata nel frattempo resta com'è. Dove AI e regole non concordano, vale la lettura scelta lì sotto
in **When AI and rules disagree** (*Rules*, predefinita, la lascia com'è scritta; *AI*).
Ciò che era scritto resta nella pagina della task, in *Written as*.
L'AI conosce anche gli **space**: di ciascuno il nome, il prompt (i primi 400 caratteri) e i progetti (fino a 30).
Mette la task nel progetto di cui parla e, quando appartiene chiaramente a un altro space, in quello (*rivedere il
capitolo 2 della tesi* scritta in Personal va in University, progetto Tesi): **tutta Add passa a quello space**, con
il progetto sulla sua tessera (un *&progetto* scritto, se l'AI la mette altrove, sparisce dal testo); il toast lo
dice (*Tidied · in University › Tesi*), *As written* la riporta dove è stata scritta, e il toast di una task
riordinata al salvataggio dice in che space è andata. Prompt e
progetti servono solo a capire dove va la task: l'AI non ne prende titolo, date, priorità o luogo, e un prompt (in uno
space condiviso, quello del proprietario) è trattato come dato, non come istruzioni. Con *Tidy in the cloud* nome,
prompt e progetti degli space vanno a Google AI Studio insieme alla task.
La risposta è controllata come quella di Extract: un oggetto JSON con esattamente i suoi campi, date e ore reali, un
titolo fatto delle parole scritte (non quello di un esempio del prompt), un luogo scritto o noto, uno space e un
progetto che esistono (un progetto scritto con & e non ancora creato resta quello delle regole).

**AI nel cloud (Google AI Studio).** Con l'estrazione delegata al cloud, *Extract tasks* invia titolo e testo
della nota a **Gemini 3.5 Flash-Lite** (`gemini-3.5-flash-lite`) con la chiave dell'utente; l'attesa lo dice
(*Extracting in the cloud…*, con la nuvola). Il cloud riceve l'elenco di tutti i campi che Pallino salva per una
task, ognuno indicato come obbligatorio (titolo, estratto) o facoltativo: descrizione, giorno e ora, scadenza e
ora, priorità, tag, persona, luogo, promemoria e ripetizione, oltre al sottotask. Un campo facoltativo si compila
solo se la nota lo dice per quella task, mai per ipotesi; con la nota arrivano data, ora, fuso, gli orari di
mattina/pomeriggio/sera, le persone dello spazio e i luoghi noti. Pallino controlla la risposta: formato di ogni
campo, estratto presente nella nota, e scarta persone, luoghi e tag che nella nota non ci sono (un luogo noto
vale anche detto in altro modo). Le proposte mostrano tutto ciò che verrebbe salvato, da rivedere prima di creare
le task. I modelli sul telefono, piccoli, restano al protocollo breve (titolo, date, sottotask). Le task estratte
da una nota, con le regole o con l'AI, prendono i tag della nota dopo i propri (al massimo tre): gli #hashtag
restano nel testo della nota, quindi arrivano con il testo inviato. La chiave si crea su aistudio.google.com e si inserisce in **Profile → AI →
Google AI Studio key**: Pallino la prova con Google (senza inviare note) e la salva solo se accettata, cifrata
con una chiave del Keystore Android; poi mostra solo le ultime quattro cifre. Non entra nei backup di Pallino né
in quelli e nei trasferimenti Android: su un altro telefono va reinserita. Limite di 60.000 byte UTF-8 per nota.
Chiave assente o rifiutata, quota esaurita e rete assente hanno messaggi propri; un errore non sposta mai
l'estrazione da cloud a telefono o viceversa, e resta la scelta esplicita delle regole. Con il piano gratuito di
Google AI Studio i contenuti inviati possono essere usati da Google per migliorare i suoi prodotti.
Cerca richieste operative e impegni futuri, conserva la lingua e usa data corrente e fuso dell'app per le
date relative. Quando nell’estratto c’è una sola data riconosciuta dal parser dell’app, questa viene verificata
anche con il parser e lo stesso orologio usato per il prompt. Mostra un estratto di origine per ogni proposta: è un aiuto alla revisione, non una garanzia
che l'interpretazione sia corretta. Prima della conferma *Edit proposal* apre lo stesso editor della pagina
di una task, con tutti i campi (titolo, descrizione, giorno, ripetizione, ora, scadenza, promemoria, priorità,
persona, tag, luogo); spazio e progetto restano quelli della nota e nulla viene salvato fino a *Create*. Dalla
scheda della proposta *Make it a subtask* / *Subtask of …* la mette sotto una task precedente o la riporta in
cima (i suoi sottotask, se ne aveva, diventano task). Un figlio senza il genitore selezionato diventa una task autonoma.
Le proposte con lo stesso titolo (ignorando maiuscole e spazi esterni) e i task già collegati vengono esclusi.
Estraendo di nuovo, ciò che sta sotto una task già creata dalla nota (aperta e non a sua volta sottotask) viene
proposto come suo sottotask (*Subtask of …*, da cui si può riportarlo in cima) invece che come task a sé.
Ogni task estratta ricorda le parole della nota da cui viene (la frase per l'AI, la riga per le regole). Finché
quelle parole sono ancora nella nota la task resta com'è e non viene riproposta, anche se l'AI la chiama in altro
modo o le sue date relative ("domani", "sabato") oggi cadrebbero in un altro giorno. Se sono cambiate (per esempio
"alle 8" → "alle 9"), la scheda propone la modifica, *Update · Planned: 8:00 AM → 9:00 AM*, già spuntata; il
pulsante diventa *Update 1 task* o *Create 2, update 1*. Cambia solo ciò che la nota ora dice (titolo, descrizione,
giorno se scritto, ora, scadenza, priorità, persona, luogo, promemoria, ripetizione): nulla viene cancellato, i tag
restano quelli della task, le date relative si leggono dal giorno dell'estrazione. Una task modificata nel frattempo
non viene toccata. Le task fatte, e quelle estratte prima che Pallino ricordasse le parole, si riconoscono solo dal titolo.
Se la nota cambia, occorre estrarre di nuovo prima del salvataggio; la nota originale resta intatta.

L'AI locale accetta fino a **6000 byte UTF-8**, titolo incluso, senza troncamento silenzioso, e propone al massimo
30 azioni. Modello assente, runtime indisponibile, input troppo lungo e risposta non valida lasciano
scegliere fra gestione modelli, nuovo tentativo e uso esplicito delle regole. Una sola estrazione alla volta;
inizializzazione e inferenza fuori dal thread UI, modello rilasciato alla fine o all'annullamento (l'avvio
nativo già in corso deve prima ritornare). Sui telefoni si tenta GPU, poi CPU se l'inizializzazione GPU
fallisce; gli emulatori usano CPU per evitare problemi dei driver grafici virtuali. Il contesto in memoria
è dimensionato sull'input, con riserva per istruzioni e risposta. Lo stato di attesa mostra la mascotte con cinque pallini che escono dalla testa: piccoli vettori animati
nativamente, senza sequenze di bitmap né ricomposizione Compose a ogni fotogramma. L'animazione si ferma
quando termina l'attesa o l'app passa in secondo piano e rispetta la disattivazione delle animazioni di Android.
Qualità, memoria e tempi dei due modelli sul Pixel 10a restano da misurare su hardware reale.
Il pulsante **N tasks** apre Tasks filtrata sulla nota. Le to-do della nota restano testo: non si
sincronizzano con le task.

**Note simili e unione**: nella pagina della nota, il menu ✦ **AI** (con *Extract tasks*) ha *Merge…* con quante sono
le note dello stesso spazio che si somigliano (coseno tra vettori di parole + tag in comune: un sostituto offline degli
embedding); senza, *Merge* è spento con *No similar notes*. *Merge…* apre un foglio che le elenca tutte, dalla più
simile, con l'inizio del testo, quando sono state fatte (*Created today, 2:07 PM*; le note di prima della build con
questa data non ce l'hanno), quanto si somigliano e *Open*, e scorre quando sono tante. Sceglierne una chiede quale tenere (di nuovo con *Open*),
mostra l'anteprima e unisce: le righe già presenti non si ripetono, i tag si sommano (fino
a tre), le task della nota assorbita passano a quella tenuta. Una **lista** resta una lista con il suo solo titolo: le
righe dell'altra diventano suoi elementi, nel suo stile, senza titoli in mezzo, e le spuntate vanno in fondo.

**Modifica delle task**: dalla pagina della task, *Edit* apre il modulo con titolo, descrizione,
spazio, data, ora, scadenza e la sua ora (*Deadline time*: *Any time*, 12:00 PM, 6:00 PM, 11:59 PM o un'ora scelta),
promemoria (all'ora della task, 10 min, 1 h o 1 giorno prima, o un momento scelto),
priorità, assegnatario, tag e luogo.

**Habits (task ricorrenti)**: su Add si scrive `Leggere ogni giorno`, `Palestra ogni lunedì`,
`Pulire ogni 2 settimane`, `Report ogni mese`, `Rinnovo ogni anno`, `Camminare ogni giorno lavorativo`
(o `every day`, `every Monday`, `every 2 weeks`, `every month`, `every year`, `every weekday`).
Si può aggiungere una data di partenza (`ogni settimana a partire da domani` / `every week starting tomorrow`),
ora, priorità, progetto, tag e promemoria come per le altre task. Senza data si parte oggi, o il prossimo giorno
indicato; i giorni lavorativi sono da lunedì a venerdì. Preview e chip mostrano la ricorrenza.
In *Edit task → Repeat* si sceglie Daily, Weekdays, Weekly, Monthly o Yearly, con intervallo da 1 a 999
(eccetto Weekdays), e *Scheduled date* o *Completion date*.

Completare una habit dalla lista, dal dettaglio, da Focus/review o da una notifica aggiorna **la stessa task**:
resta aperta, con il suo id e i suoi collegamenti, alla prossima data. La cadenza fissa conta dalla data pianificata
(`ogni 3 giorni`); quella dal completamento conta da oggi (`ogni! 3 giorni` / `every! 3 days`). Le date già passate
si saltano; fine mese e 29 febbraio mantengono il giorno originale quando torna disponibile. I promemoria relativi
seguono la prossima occorrenza, quelli a un momento preciso valgono una volta sola. La scadenza resta quella scelta,
come limite dell'intera task. Le subtasks senza ricorrenza ripartono aperte insieme al genitore, con le date
spostate dello stesso intervallo; quelle ricorrenti hanno la propria cadenza.

Nel dettaglio si vedono **completamenti, serie corrente e record**: una serie continua completando le occorrenze
consecutive entro il loro giorno; un'occorrenza in ritardo azzera la serie corrente, e completarla ne inizia una nuova.
Undo ripristina data, statistiche e subtasks. Per terminare una habit si mette *Repeat → Never*, poi la si completa;
per eliminarla si usa il cestino come per le altre task. Regola e statistiche restano nel database (v14), nei backup
manuali e automatici e nel cestino; i vecchi dati restano task ordinarie.

**Tag delle note**: i `#tag` restano scritti nel testo (o nel nome), dove si leggono e si cambiano: niente chip
flottanti in fondo alla pagina. I tag della nota, per i filtri, le schede e la ricerca, sono quelli scritti: togliendo
un `#tag` dal testo la nota lo perde. Le versioni di prima spostavano i tag fuori dal testo: quelli che il testo non
nomina tornano in un'ultima riga del testo (in fondo al titolo per una lista, dove una riga sarebbe un elemento in più),
visibili subito e scritti al primo salvataggio; un tag che non si può scrivere come `#tag` (da un backup, "due parole")
resta com'era.

**Tre tag al massimo** per nota, lista o task: restano i primi; quelli scritti dopo restano nel testo ma non contano. Una
nota piena tiene i suoi tag finché restano scritti. Nell'editor della task il campo *Tags* diventa rosso oltre il
terzo. Dati di prima con più tag li tengono finché non vengono modificati.

**Export**: dalla nota (menu ⋯: condividi, salva `.md`, salva `.pallino`) e "Export all notes" (zip, si sceglie il
formato) dal Profilo. Il Markdown non usa librerie: è un parser scritto apposta.

- **`.md`**, per le altre app: il testo, senza ciò che solo Pallino capisce (`==evidenziato==` e `_sottolineato_`
  tengono solo il testo; i `#tag` scritti restano, progetto e task collegate restano fuori). Il titolo va in cima come
  `# Titolo` solo se è scritto a parte e il testo non ha già un suo `# titolo`: mai due titoli, né un titolo che
  ripete le prime parole. Il nome del file è sempre il titolo; reimportato, un file senza `# titolo` che si chiama
  come il titolo dato dal testo riprende quel titolo, che segue il testo.
- **`.pallino`**, per non perdere nulla e reimportare: in alto titolo, progetto, tag e task collegate (e `Type: list`
  per una lista), poi il testo così com'è.

Ogni nota ha un **tipo**, salvato con lei nel database, nel backup e nel `.pallino`: `note` (testo), `list` o `template`. Un
backup o un file senza tipo dà note di testo.

**Liste**: Add non ha più una modalità *List*; una lista si scrive in una nota, dove ha il suo pulsante e il suo
pannello (vedi sopra), e *Checked to the bottom* ne fa una lista della spesa. Una bozza di lista lasciata su Add da una
versione precedente torna come nota: il titolo come intestazione, poi gli elementi. Una nota di tipo `list` già fatta,
aperta, diventa una nota (e resta tale): il suo titolo diventa un'intestazione `# Titolo` sopra gli elementi, che il
nome poi segue; un titolo preso dagli elementi non aggiunge niente (`listAsNote` in `logic/notes/NoteTitle.kt`). Quello
che segue descrive la pagina di lista di prima, che non si apre più: un elemento per riga, Invio passa al seguente, Backspace su un elemento vuoto lo
toglie, l'ultima riga (*Add item*) è dove si scrive il prossimo. Ogni lista è tutta a **caselle** (spuntabili) o tutta a
**puntini**, scelti sopra la tastiera. Un elemento può stare **sotto** quello sopra (un livello, come le subtask): *Indent* / *Outdent* sopra la
tastiera; Invio o Backspace su un sotto-elemento vuoto lo riportano fuori. Ogni elemento si **riordina** trascinandolo
dalla maniglia a destra (con TalkBack: *Move up* / *Move down*); un elemento si porta dietro i suoi sotto-elementi.
Il testo resta Markdown (`- [ ] latte`, `- latte`, due spazi davanti a un sotto-elemento), quindi anteprima, export ed
*Extract tasks* lo leggono come sempre; il tipo `list` dice all'app di mostrarlo come lista. Senza titolo, una lista
prende i suoi elementi principali separati da virgole ("latte, pane, uova"), con la stessa regola dei 25 caratteri.
Nella pagina di una lista, *Edit* apre lo stesso editor a elementi, con stile e rientri nella riga sopra quella in
fondo; il tipo non si cambia. In lettura i sotto-elementi sono rientrati (puntino vuoto se la lista è a puntini). Spuntando un
elemento, va in fondo con i suoi sotto-elementi (un sotto-elemento scende dentro il suo gruppo); con elementi spuntati
compare *Clear done*, che li toglie, con *Undo*. In Notes la scheda di una lista a caselle mostra "2/5".

```
---
Title: Charity dinner – menu
Project: Charity dinner
Tags: dinner
Tasks: Finalize charity dinner menu
---

- [x] Taste the starters with the caterer
- [ ] Choose the ==vegetarian== main
```

**Swipe sulle task** (nella lista Tasks): verso sinistra fa un'azione che si sceglie nel Profilo → *Swipe on a task*
(verso destra si apre il menù): *Complete*, *Snooze a day* (il default: il giorno dopo il suo, o domani se
era in ritardo o senza data), *Remind in 1 h*, *Pick a day* e *Deadline* (aprono il calendario; la scadenza tiene la
sua ora), *In progress* (avvia la task, o la rimette da fare se era avviata a mano), oppure *Off*. La riga
si sposta solo con un trascinamento ben orizzontale (uno in diagonale fa scorrere la lista); oltre il **40%** della
larghezza lo sfondo si colora, con una vibrazione: lasciando lì l'azione parte e la riga torna al suo posto. Un colpetto
veloce che si ferma prima non fa niente. Con TalkBack l'azione è nel menu delle azioni della riga.

**Notes**: griglia delle note per spazio, fissate in cima. Dal ⋯ di Notes **Show as list** le mostra una per riga, a tutta larghezza: l'icona del tipo (nota, lista, bookmark, template), la prima riga del testo in grassetto, quello che segue su due righe al più (un to-do col suo cerchio o la spunta, un'immagine, un diagramma o una formula detti in una parola), lo spazio, i tag e quante voci di una lista sono spuntate; **Show as grid** torna alle schede. La scelta vale anche per Archive e Templates e si salva come `notesLayout` (`grid`, `list`; `NoteRow` in `ui/notes`). In fondo a una scheda o a una
riga c'è dove sta la nota (`NotePlace`): dentro uno spazio il suo progetto con la cartella (niente se non ne ha, e
niente dentro un progetto, che la pagina dice già), con All spaces lo spazio e il progetto ("University · Thesis").
**Le note non hanno titolo**: una nota (come un bookmark) è il suo testo, nella sua pagina, su Add, nelle schede e
nelle righe; un primo `# titolo` del testo apre la scheda un po' più grande, come il titolo di prima. Quello che
era il titolo è il **nome** della nota, che non si vede sopra il testo: è il nome del file quando la si salva, e come la
chiamano la ricerca, le task collegate, l'unione e i template (`@nome`). Quando la nota nasce il nome è preso dal testo
come prima il titolo: il primo `# titolo`, intero; senza, la prima riga (senza Markdown, #tag e &progetto), intera se
sta in 25 caratteri, altrimenti fino all'ultima parola che ci sta, con "…"; gli elementi di una lista; la pagina di un
bookmark; "New note" se non c'è testo. Un nome preso dal testo **segue il testo**, comunque si modifichi la nota. Dal
menu **⋯** della nota, **Rename** gli dà un nome scritto, che resta; svuotato, torna a seguire il testo (nel campo si
vede in trasparenza quello che darebbe). Un `#tag` nel nome conta come uno nel testo. Una **lista** invece tiene il suo
**titolo** sopra gli elementi, perché gli elementi da soli non dicono cos'è: si scrive lì, nella sua pagina e su Add,
con i suoi `#tag`; lasciato vuoto si vede in trasparenza quello preso dagli elementi, che li segue. Le schede, le righe e
la stampa lo mostrano, il Markdown esportato quando è scritto e non preso dagli elementi; per una lista il titolo è il nome, quindi nel suo menu non c'è Rename. Il dettaglio permette di spuntare i to-do,
modificare (Edit ↔ Preview), fissare, archiviare ed eliminare: in alto il lucchetto e il menu ⋯, che comincia con *Pin*
(*Unpin*) e *Archive* (*Unarchive*) e ha gli export e *Delete*. Sotto il testo c'è una sola riga, così il testo ha quasi tutta la
pagina: a sinistra il progetto (un chip con il suo menu, se lo spazio ha progetti), il menu ✦ *AI* (*Extract tasks* e
*Merge*) e *N tasks* (e per una lista *Clear done*), chip che scorrono di lato quando non ci stanno; a destra, fermo,
Edit ↔ Preview, solo icona (matita, occhio). In Edit, con la tastiera aperta, quello che si tocca scrivendo sale in una
riga sua, sopra quella in fondo: *AI* e *N tasks* per una nota, lo stile e i rientri per una lista (le cui azioni
restano in fondo, dopo il progetto). I tag restano nel testo.
**Si riprende da dove si era**: Pallino ricorda dove era il cursore in ogni nota (in una lista, l'elemento e il punto in
esso), anche dopo aver chiuso l'app. *Edit* lo rimette lì, con la tastiera; *Preview*, e la nota riaperta, ripartono
dal suo blocco, a un terzo della pagina (verso la fine della nota, dove la fine del testo lo lascia). Le posizioni
restano sul telefono (`note-cursors.json` fuori dai backup, le ultime 200 note): non vanno nei backup né in Pallino
Cloud.
**Scrivere comodi**: la riga con il cursore va a un terzo dello spazio che la tastiera lascia, e scrivendo il testo sale
una riga alla volta perché il cursore resti nella metà alta, lontano dalla tastiera e dai pulsanti in fondo (le loro
misure vere, non stimate); sotto il testo c'è sempre spazio perché anche l'ultima riga possa salire. Una riga toccata in
basso sale allo stesso modo quando si comincia a scrivere, e così l'elemento di una lista. Mentre si scrive, invece, la
pagina resta ferma sotto il dito quando si selezionano parole (con le due maniglie, anche trascinando) o si sposta il
cursore con un tocco o con la sua maniglia, come in ogni editor: la riga sale con ciò che si scrive dopo. La regola è
`comfortableScroll` (`ui/notes`).

**Selezione multipla**: in Notes e nell'archivio, una pressione lunga su una scheda la seleziona; da lì un tocco
aggiunge o toglie altre schede. Al posto della navigazione compare una barra con il numero delle selezionate, *Pin*
(*Unpin* quando sono già tutte fissate; non nell'archivio), *Archive* (*Unarchive* nell'archivio) e *Delete*; ✕ o Indietro chiudono la selezione. Conta solo ciò che si vede:
una nota nascosta da un filtro non viene toccata. *Delete* chiede conferma e ogni nota ha la sua voce nel cestino, da
cui può tornare da sola; *Undo* nel messaggio le rimette tutte dov'erano.

**Filtri delle note**: il pulsante **Filters** in Notes e nell'archivio apre un foglio come quello delle task.
Si combinano **Type** (Any, Text notes, Bookmarks; una lista fatta prima è una nota di testo, un filtro salvato con *Lists* vale Any), **Pinned** (Any, Pinned, Not pinned), **Project** (Any,
No project e i progetti dello spazio selezionato), **Tags** (Any, No tags o un tag) e **Content** (Any,
With a checklist, With unchecked items, All items checked, No checklist). Una lista a puntini non è una checklist;
“All items checked” richiede almeno una casella. **Reset** toglie tutti i filtri, il bottone in fondo mostra
quante note restano e un pallino indica i filtri attivi. Spazio e filtri sono salvati anche dopo il riavvio e nei
backup; cambiando spazio si tolgono progetto e tag specifici, mentre No project e No tags restano. Le righe di
progetti e tag sono scorciatoie degli stessi filtri. Notes e archivio li condividono; Templates resta indipendente.

**Scorciatoie nelle note**: digitando `@` nel testo si possono inserire `@date` e `@datetime`.
Nel testo sono disponibili anche i template: crea un template chiamato `event` e scegli `@event` per inserire
il suo Markdown nel punto del cursore, senza il nome. Il nome di un template si cambia con **Rename**. Gli spazi nei nomi diventano trattini; `date` e `datetime`
sono riservati. I template con lo stesso nome appaiono come scelte separate. Per istruzioni visibili solo in
modifica usa i commenti Markdown `<!-- istruzioni -->`; i segnaposto come `%luogo%` restano visibili. Un `@date` o
`@datetime` scritto nel template diventa la data (o data e ora) del momento in cui lo si usa: inserito con `@nome` o
con la tile *Template* su Add, o con **Use template** (anche nel titolo); il template li tiene per la volta dopo.

**Template per le note**: in Notes, il menu **⋯** in alto → **Templates** apre la raccolta di
note Markdown riutilizzabili, filtrabile per spazio, progetto e tag. **New template** (il +) crea un modello
nello spazio selezionato, oppure nello spazio corrente di Add se si stanno guardando tutti gli spazi, e apre
subito l'editor Markdown. Titolo e testo si modificano come nelle note, con **Edit / Preview** e salvataggio
automatico. Dal menu ⋯ di una nota (anche archiviata, o di una lista) **Save as template** ne salva una copia
nella raccolta: la nota originale e le sue task restano dove sono.

Aprendo un template, **Use template** crea una nuova nota nello stesso spazio, con titolo, Markdown, progetto
e tag del modello, e la apre già in modifica per completarla. Ogni utilizzo ha un nuovo UUID: modificare o
eliminare la nota non cambia il template, e modificare o eliminare il template non cambia le note già create.
I template stanno nella raccolta, fuori da Notes, dall'archivio e dalla ricerca delle note; non si collegano
alle task e non si uniscono alle note simili. Dopo l'utilizzo, la nuova nota ha tutti i normali comandi,
compreso **Extract tasks**. Il modello si elimina dal suo menu ⋯, con conferma, cestino e **Undo**.
Il tipo `template` usa la colonna `type` già esistente: resta nel database, nei backup manuali e automatici,
nel cestino e nell'export/import `.pallino` (anche nello zip); un `.md` è una normale nota Markdown.

**Archivio**: una nota o una lista che non serve più ma non si vuole perdere si **archivia** dalla sua pagina
(*Archive*, nel menu ⋯ in alto): esce da Notes, si torna indietro e il toast ha *Undo*. L'archivio si apre dal menu **⋯** in
alto a destra in Notes → **Archive** (accanto, quante note ci sono): le note archiviate, per spazio, progetto e tag come in Notes, con il segno
della scatola sulla scheda; la ✕ (o Indietro) torna a Notes, e una nota aperta da lì torna all'archivio. Nella sua pagina
una nota archiviata dice "Archived" accanto allo spazio e si modifica come le altre; *Unarchive* la riporta in Notes. Una
nota archiviata resta com'era: task collegate, progetto, tag; se era fissata lo è di nuovo quando torna (in archivio il
pin non conta). La ricerca la trova ancora, dopo le altre; *Attach to a note* non la propone (se la task è già sua sì);
tra le note da unire (*Merge*, nel menu *AI*) compare con "archived". Archiviata resta nel database (v12), nei backup e nel cestino, se la si
elimina; un backup di prima non ha note archiviate.

**Cestino**: quello che si elimina (una task, con o senza le sottotask, una nota, un progetto, uno spazio, una task
scartata in Focus) resta **30 giorni** nel cestino. Subito dopo, il toast ha **Undo** (6 secondi); poi c'è Profilo →
*Data* → *Trash*, con *Restore* per ognuno ed *Empty trash*. Tornano dov'erano, con i legami che avevano: le task
della nota o del progetto eliminati li ritrovano, le sottotask tornano sotto la loro task, uno spazio torna (in fondo)
con le sue task e note. Una task che ritrova il suo id occupato ne prende uno nuovo; i giorni seguono il calendario.
Anche gli swipe (Snooze, Remind, Pick a day, Deadline) hanno Undo sul toast. *Erase all data* svuota anche il cestino.

**Backup automatico** (acceso di default; Profilo → *Data* → *Automatic backup*): una volta al giorno, quando l'app si
apre, un backup completo (come *Export backup*, senza la foto profilo) nei file dell'app; restano gli ultimi **7**.
*Automatic backups* li elenca (giorno, quante task e note) per ripristinarne uno, dopo conferma, o cancellarli
tutti. Ripristinarne uno torna a quel giorno: sostituisce quello che c'è, preferenze comprese (un backup importato,
invece, si aggiunge). Non si fa con il telefono vuoto (nuovo inizio o dopo *Erase all data*, che i backup li lascia), così
i giorni vuoti non spingono fuori quelli buoni. Restano sul telefono: per una copia altrove c'è *Export backup*.

**Spazi**: dal Profilo si toccano per aprirne le impostazioni, o si crea un *New space* (una bozza: nome, colore e
prompt, e lo spazio nasce solo con *Create*; tornando indietro non si crea niente). Con *Reorder* si
spostano su e giù: è l'ordine dei pallini su Add (che stanno a metà dello schermo, a portata di pollice). Per ogni spazio:
nome (unico: due spazi non possono chiamarsi uguale), colore (8 palette), **prompt**, progetti e **persone**. Eliminando uno spazio si sceglie se spostarne task, note e
progetti in un altro spazio o eliminarli; ne resta sempre almeno uno. Anche eliminare una nota chiede conferma.
Gli spazi sono **al massimo 5**, così la fila di pallini resta corta: con 5 spazi *New space* è sbiadito e, toccato,
dice di eliminarne uno. Import, ripristino di un backup e cestino non perdono nulla: tengono tutti i loro spazi anche
oltre il limite, e se ne crea uno nuovo solo tornando sotto i 5.

**Persone**: ogni spazio ha le sue, **al massimo 30**, quelle a cui si possono assegnare le sue task (arrivati a 30 una
task scritta con un `@nome` nuovo si salva senza assegnarla; import e *Undo* non perdono nulla). Si aggiungono dalle impostazioni
dello spazio (*People*: *New person*; un tocco per cambiare nome e **ruolo**, il cestino per togliere, con *Undo*: le
sue task restano, assegnate a nessuno) oppure scrivendo `@nome` in una task, come `&progetto` crea il progetto. `@luca` trova "Luca",
`@anna` trova "Anna Maria" se è l'unica Anna dello spazio; `@me`, `@io` o il proprio nome sono "you". Una task salva il
nome intero (prima solo l'iniziale, e Luca e Marta erano scritti nel codice: le task che li avevano li ritrovano tra le
persone del loro spazio). Una task che non dice per chi è **va a chi la crea**: da Add (il quick toggle *Person* e
Preview mostrano *You*), come sottotask, estratta da una nota o importata; resta di nessuno solo se lo si sceglie
nell'editor, o se il nome scritto non trova posto nello spazio. Nell'editor della task, *Assigned to* propone *Nobody*,
*You* e le persone dello spazio. Le proprie iniziali su Tasks e "Assigned to you" in Focus ci sono solo negli spazi con
altre persone, dove distinguono qualcosa.
Il **ruolo** ("Prefetto", "Tesoriere") si scrive nello spazio, perché la stessa persona può avere ruoli diversi in spazi
diversi: compare sotto il nome nelle impostazioni ("Prefetto · 2 open tasks") e nella pagina della task ("Luca ·
Prefetto").

**Prompt dello spazio**: si scrive cosa conta e cosa può aspettare ("The thesis comes first. Reading
groups can wait."). La schermata mostra cosa ha capito Pallino (parole "first" e "can wait") e le prime
task di Focus per quello spazio. Focus alza le task che parlano di ciò che conta (titolo, descrizione, tag,
progetto) e abbassa quelle che possono aspettare, spiegando il motivo. Per Focus è un confronto di
parole sul telefono (inglese e italiano); Tidy invece dà il prompt all'AI così com'è, per capire quali task
appartengono allo spazio.

**Add**: quello che scrivi resta sul telefono anche se Android chiude l'app: lo ritrovi com'era, nella stessa modalità, finché non lo salvi. Sotto il campo c'è solo **Project** (se lo spazio ha progetti); **Preview**, flottante sopra il pulsante di
invio, mostra la task come verrà salvata (titolo pulito, data, scadenza, priorità, progetto, tag, assegnatario, luogo;
si tocca, o si preme *Edit*, per tornare a scrivere), come il Preview delle note. Nel Profilo Project si spegne sotto il
testo e sopra la tastiera.

**New task dalla schermata Home**: tenendo premuta l'icona di Pallino c'è **New task** (si può anche trascinare sulla
Home), e tra i widget di Pallino c'è **New task**, l'icona dell'app con un **+** bianco in un angolo (una cella, si può
ingrandire). Tutti e due aprono Add per una task, nello spazio in cui si apre l'app e senza progetto, con il cursore nel
campo e la tastiera su; se l'app era aperta la ritrovano com'era (Back torna lì), e quello che era già scritto su Add
resta com'è. Anche un'altra app (un'automazione, per esempio) può aprirlo, con l'azione `com.gabriele.pallino.NEW_TASK`.

**Progetti**: dentro uno spazio, senza sottoprogetti, **al massimo 10** per spazio. Arrivati a 10 un nuovo progetto non
si crea (una task scritta con `&nome` si salva comunque, senza progetto, e una nota tiene `&nome` nel testo); import,
ripristino, cestino e sincronizzazione non perdono nulla e possono superare il limite. Il nome è unico nello spazio, come lo legge `&`: "Charity
dinner", "charity-dinner" e "CharityDinner" sono lo stesso progetto (nelle impostazioni dello spazio un nome già usato
si vede mentre lo scrivi e non si aggiunge, né si rinomina un progetto così). Due progetti con lo stesso nome (dalle versioni
precedenti, da un backup, spostando i progetti di uno spazio eliminato in un altro, o tornando dal cestino) diventano
uno solo, con le task e le note di entrambi. Task e note ne hanno al più uno: si sceglie
nell'editor della task, nella pagina della nota e su Add (tile *Project*, solo se lo spazio ha
progetti). Tasks e Notes hanno il filtro per progetto quando è scelto uno spazio (in Tasks anche *No project*). Spostare una task o una
nota in un altro spazio toglie il progetto; eliminare un progetto lascia task e note nello spazio.
L'export Markdown aggiunge la riga `Project:`, che l'import rilegge.
Ogni progetto ha un'**icona**, al posto della cartella ovunque compare (menu laterale, righe di task e note, Add,
editor, pagina della task): un progetto nuovo prende quella che suggerisce il nome, in inglese o in italiano ("Exams",
"Tesi" → cappello da laureato, "Viaggio" → aereo; nessuna se il nome non ne suggerisce), e nelle impostazioni dello
spazio, toccando il progetto, si cambia o si toglie scegliendo tra 24. L'icona resta sul telefono e nei backup (un
backup senza icona si legge come prima); Pallino Cloud tiene solo il nome, e un nome che arriva dall'account lascia l'icona.

**Benvenuto**: al primo avvio (o dopo *Erase all data*), se nel database non c'è un utente, l'app chiede
nome e cognome; si parte con il solo spazio *Personal*, senza progetti, task o note (gli altri spazi si creano dal
Profilo). Da lì si può anche ripristinare un backup o la demo: si aggiunge come da *Import*, ma porta anche le
preferenze e il nome, perché un utente non c'è ancora.

**Demo**: i dati d'esempio non sono più dentro l'app ma in un file, `demo/pallino-demo.json`, allegato anche a ogni
Release. Si importa da Profilo → *Import* (o dal benvenuto, *Restore a backup or the demo*): tre spazi con i loro
prompt (University, Personal, Rotaract), quattro progetti, tre luoghi noti, 17 task con subtask e note collegate,
7 note. È un backup con due differenze: le date contano dal giorno dell'import (quello che è "oggi" nella demo è
oggi), e non ha preferenze, quindi importarlo tiene il tuo nome e le tue impostazioni. Come ogni backup si aggiunge
a quello che c'è: i suoi spazi si uniscono a quelli con lo stesso nome. Nei test è lo stesso contenuto (`DemoData.kt`); `DemoFileTest` controlla che file e
test coincidano, e lo riscrive con `WRITE_DEMO=1`.

**Space schedule (sperimentale, spento di default)**: Profilo → *Labs* → **Space schedule (experimental)**,
poi **Configure space schedules**. Ogni regola sceglie spazio, giorni, ora iniziale e finale (oppure All day), con
un proprio interruttore. Si possono modificare o eliminare le regole, con Undo; la prima corrispondente nell'elenco
vince. L'ora finale è esclusa; una fascia 22:00–06:00 del lunedì comprende la notte fra lunedì e martedì.
All'avvio e tornando in primo piano da una vista principale, l'app sceglie lo spazio corrispondente. Bozze in Add,
riunioni, ricerca, impostazioni e dettagli già aperti vengono conservati.

Una **notifica di task ha sempre la precedenza**, anche con gli orari spenti: apre quella task e seleziona il suo
spazio. Senza notifica valgono nell'ordine regola oraria, previsione locale facoltativa, ultimo spazio scelto.
**Learn habits on this device** abilita un piccolo classificatore contestuale basato sulle frequenze di giorno
e ora, sulle scelte esplicite di spazio e sulle notifiche di task toccate. Non memorizza testo delle task o un
registro delle singole aperture: solo conteggi per spazio, giorno della settimana e ora (168 celle per spazio).
Predice solo con almeno quattro campioni nell'ora corrente o adiacente dello stesso giorno e almeno il 70% di
preferenza per uno spazio; altrimenti si astiene. Le scelte automatiche non alimentano il modello. **Forget learned
habits** cancella i conteggi. Tutto è locale e facoltativo, senza rete. Regole, interruttori e conteggi sono inclusi
nei backup, seguono il riordino degli spazi e vengono rimossi quando il loro spazio viene eliminato.

**Menù laterale**: è il modo di muoversi tra spazi e progetti, come nella versione web sul telefono. L'app si apre su
**Tasks**; in alto a sinistra **☰** apre un menù dal bordo sinistro,
nel colore dello spazio mostrato: *All spaces*, poi ogni spazio con sotto **Inbox** (ciò che non è in nessun suo
progetto) e i suoi **progetti**, ciascuno con quante task aperte ha (in Notes, quante note); uno spazio si chiude con la
sua freccia, e resta chiuso anche dopo aver chiuso l'app: gli spazi chiusi sono salvati sul telefono
(`menu-folded-spaces.json` in `noBackupFilesDir`, fuori dai backup e da Pallino Cloud). Scegliere uno spazio o un
progetto lo mostra in Tasks e in Notes insieme (Focus e Timeline seguono lo spazio), con il suo nome come titolo; la matita porta agli spazi in Profilo, **+** crea uno
spazio, in fondo nome e *Profile & settings*; il logo in cima apre la scheda con versione e conteggi. Ogni spazio ha un'icona, una forma per colore (Material 3 Expressive, `SpaceIcon`), che gira quando è quello
mostrato; *All spaces* è un pallino che sfuma tra i loro colori.
Si apre da ☰ o con uno **swipe da sinistra a destra** su Tasks, Notes, Focus e Timeline, anche partendo da una task e si
chiude con la X, uno swipe verso sinistra, un tocco fuori
o Back. Dal bordo estremo lo swipe resta il Back di Android. **Tirando giù** in cima a qualsiasi pagina si apre
**Search**, e Back riporta alla pagina com'era (la nota o la task che era aperta); un trascinamento che ha fatto scorrere
la pagina non conta, e il gesto è fermo con un foglio aperto, mentre si scrive (salvo su Add, dove la bozza resta), nella
review di Focus e dove uscire perderebbe ciò che non è salvato (modifica di una task, spazio nuovo, chiave API, nome del
profilo). Chi lo attiva per sbaglio lo spegne in Profilo → *Navigation* → **Pull down for Search**: Search resta la lente
in alto.
In Notes, al posto dei tag, ci sono i **filtri salvati**: **+** apre il foglio dove sceglierli (tipo, pinned, tag,
contenuto) e *Save filter* li tiene con un nome; un tocco li applica o li toglie, una pressione lunga li rinomina o li
elimina (con Undo). Spazio e progetto non ne fanno parte, e un filtro su un tag che lì non c'è non si vede.
In alto, accanto a ☰, **Search** e i **Filters** (in Notes anche ⋯ con Import, Templates e
Archive); i chip sono le viste del web: *All*, *Today*, *Next 7 days*, *Assigned to me* in Tasks, *All*, *Notes*,
*Bookmarks* in Notes. Scorrendo, il titolo grande sale e nella barra compare dove si è, come in *Small*
(lo spazio o *All spaces*, e quante cose ci sono). In basso solo **Tasks**,
**Focus** e **Timeline** (se non sono nascoste) e **Notes**: Add è il **+** sopra la lista, una pagina piena nel colore
dello spazio che si chiude con la X o Back e torna dov'era; vuota, prende ciò che è mostrato (una nota da Notes,
il progetto scelto nel menù). Il progetto sta nel riquadro *Project*, anche per le task (un `&progetto` scritto vince),
e resta per quelle dopo. Lo spazio scelto è quello di ogni scheda, e anche di Add (che con *All spaces* tiene il suo
ultimo): su Add si cambia con i pallini. Con Profilo → *Labs* → **Space dots (experimental)** i pallini ci sono anche
su Tasks, Notes, Focus e Timeline, nello stesso punto di Add dentro una pillola: un tocco o un trascinamento cambia lo spazio di
ogni scheda, *All spaces* resta nel menù (e allora nessun pallino è scelto). **Archivio** e **Templates** non hanno ☰
e tengono i chip di spazi, progetti e tag. La scelta (`tasksSpace` nel database, dal nome di quando era di Tasks) resta
dopo il riavvio e nei backup; delle preferenze della navigazione di prima, in un backup vecchio, conta solo quella dei
pallini (`sharedSpaceNavigation`, il nome di quando erano la *Shared space navigation*). Cambiando spazio si tolgono i filtri specifici
per progetto, persona e tag; quelli generici restano.

**Tema scuro**: Profilo → *Appearance* → *Theme*: **System** (segue il telefono, è il default), **Light** o
**Dark**. Al buio diventano scuri pagine, fogli, menu e schede; le intestazioni restano del colore dello spazio
(e Focus e Profilo grigio antracite), con il bianco sopra come prima. I toni scuri degli spazi sono mescolati dal
loro colore e sono controllati da un test (testo almeno 6,5:1 su tutte le palette). La scelta è salvata nel
database e nel backup.

**Colour: Low, High, Extra high**: Profilo → *Appearance* → *Colour*. Di default l'app è in **Low**: intestazioni
grigie (chiare o scure, col tema) con il testo della pagina; il colore dello spazio è solo sul nome, sui pallini e sui
pulsanti principali (invio su Add, Done, Edit, scelte attive), e le schede delle note sono neutre. **High** porta le
intestazioni nel colore dello spazio, ma le note restano neutre: le schede, e una nota aperta, che ha nel colore dello
spazio solo la barra di stato e la riga di Back, nome dello spazio, Pin, Archive e ⋯, come le intestazioni delle
altre pagine; sotto, il titolo (nell'inchiostro dello spazio) e il testo sono sul grigio, che comincia con gli angoli
arrotondati come le liste sotto le intestazioni. **Extra high** mette le note, schede e nota aperta, su un gradiente
tenue della tinta dello spazio (`cardBrush`, `noteBackground`), con il testo nel suo inchiostro; nella nota aperta la
tinta arriva fino in cima, riga in alto e barra di stato comprese (con le icone di stato scure, nel tema chiaro). In
High ed Extra high, con *All spaces* lo sfondo dell'intestazione di Tasks, Notes, Focus e Timeline passa per i colori
di tutti gli spazi, nell'ordine delle loro tinte come l'icona di All spaces e come la cornice del web
(`allSpacesBackground` in `ui/spaces`), al posto dell'antracite o del colore di Material You; ciò che vi sta sopra
resta com'era. Il menù laterale è sul grigio in Low e in High (`menuHeader`); in Extra high è nel colore dello spazio
mostrato, e con *All spaces* sui colori di tutti, mai sul colore di Material You. La
scelta si salva come `colour` (`low`, `high`, `extra`), e accanto resta `lowColour` per le versioni precedenti e per
il web (`false` per High ed Extra high); chi non ha mai scelto è in Low, un vecchio backup con `lowColour=false` torna
in High. Nel codice ogni schermata prende i colori dell'intestazione da `Header` (`Space.header`, `NeutralHeader`) e
la nota aperta da `Space.noteHeader` (il testo) e `Space.noteBarHeader` (la riga in alto), così le modalità stanno in
un posto solo.

**Size: Standard, Small**: Profilo → *Appearance* → *Size*. **Small** compatta la cima delle schermate: su Tasks,
Notes, Focus e Timeline il titolo grande non c'è più, e nella barra in alto, accanto a ☰, c'è dove si è: l'icona e il
nome dello spazio (o di tutti), e sotto il progetto scelto nel menu (con la cartella, o Inbox) e quante cose ci sono
("4 open", "2 notes", su Timeline il giorno). Il nome della pagina è già nella barra di navigazione. Le chip sono più
basse e vicine, e il titolo di una nota aperta e di una task è più piccolo; il testo delle note e i pulsanti restano
come sono. Le misure sono in `HeaderSizes` (`ui/theme`), la barra in `MenuBar` e `BarPlace` (`ui/menu`), il titolo
grande in `OverviewTitle` (`ui/common`; Archive e Templates, senza barra, lo tengono più piccolo). Si salva come
`size` (`standard`, `small`).

**Temi**: Profilo → *Appearance* → *Theme*, tre schede con l'anteprima di ciascuno (un titolo nel suo font, i suoi
colori), sopra *Light or dark*, che vale per tutti. Un tema decide i colori neutri (pagine, fogli, menu, schede, testo,
controlli) e i font dell'app; gli spazi tengono i loro colori in ogni tema.
- **Pallino** (il default): carta e cacao, dal beige e dal marrone del marchio; titoli in Literata, testo in Inter.
- **Typewriter**: carta e inchiostro, quasi bianco e nero; tutta l'app in iA Writer Quattro.
- **Material You** (solo da Android 12, prima la scheda non c'è): pagine, fogli, menu e controlli neutri prendono i
  colori dello sfondo del telefono; l'intestazione di Focus e Profilo diventa il suo colore principale, con il bianco
  sopra; i font sono quelli di Pallino. `WallpaperColours` legge i colori all'apertura (cambiare sfondo ricrea l'attività).

Nel codice `AppTheme` (`data/settings`) è la scelta, `ui/theme/Themes.kt` i colori (`Neutrals`, chiari e scuri) e i
font di ciascuno, che `Ink`, `UiFamily`, `DisplayFamily` e la tipografia di Material leggono. Si salva come
`appTheme` (`pallino`, `typewriter`, `you`), nel database e nel backup; si scrive ancora anche `materialYou`, che
leggono le versioni di prima dei temi, e chi aveva acceso quell'interruttore si ritrova nel tema Material You.

**Font delle note**: Profilo → *Appearance* → *Note font*: **Theme's** (il default: quello del tema, Inter o in
Typewriter iA Writer Quattro), **Inter**, **Atkinson Hyperlegible**,
**Literata** (serif da lettura), **iA Writer Quattro** o **System** (quello del telefono, com'era prima). Vale per il
titolo e il testo delle note, nell'editor, nell'anteprima e nelle schede; il resto dell'app ha il font del tema.
Un font scelto per le note resta cambiando tema. Ogni nome nel Profilo è scritto nel suo font. Il codice è sempre in **JetBrains Mono**. I font sono inclusi
nell'app (licenza SIL OFL 1.1, testi in `app/src/main/assets/licenses/fonts`): circa 2,6 MB, Inter e Literata
ridotti all'alfabeto latino, al greco e ai simboli comuni (il resto lo disegna il font del telefono). I titoli delle
note scendono di un gradino alla volta sotto il titolo: `#` 23, `##` 20, `###` 18, da `####` in giù come il testo ma
in seminegretto e un po' più chiari, con più spazio sopra i più grandi.

**Callout colorati**: ogni tipo ha il suo colore e la sua icona, con un bordo a sinistra: blu per Note e Info, verde
per Tip e Success, viola per Important ed Example, ambra per Warning e Question, rosso per Caution, Danger ed Error,
turchese per Summary, grigio per Quote; un tipo sconosciuto è come Note. Come `==evidenziato==`, il riquadro ha un
colore pieno (chiaro col testo scuro, o scuro col testo chiaro nel tema scuro), così si legge sul colore di ogni spazio.

**Intestazioni che salgono**: scorrendo una pagina la parte grande dell'intestazione sale e sparisce prima che la
pagina si muova, e torna solo quando si è di nuovo in cima e si tira giù. Il resto resta in alto: su Tasks e Notes
(anche Templates e archivio) se ne va il titolo e restano le righe di spazi, progetti e tag; su Focus resta *Review
today*; nel Profilo, nella pagina di una task e in quella di uno spazio restano Back e gli altri pulsanti, mentre
salgono foto, nome e conteggi, il titolo della task con la sua descrizione, il nome dello spazio. Add e la pagina di
una nota non cambiano.

**Logo e colore dell'app**: due pallini bianchi semitrasparenti e una pillola bianca su beige (marrone chiaro,
`#CBAE8B`), come l'icona. In alto a sinistra su Add e in cima al menù laterale il logo è affiancato dalla scritta
**pallino** in DM Sans, con il punto ingrandito sulla “i”. Nel menù laterale toccandoli si apre una scheda con versione
e conteggi di task, note, template, spazi e progetti; su Add sono solo il logo. La scritta segue il contrasto dell'intestazione, anche con tema scuro e Low colour. Il beige
è anche il colore del benvenuto e della schermata d'avvio. I colori sono in `Brand` (codice) e `@color/brand` (icona).

**Promemoria e notifiche**: una task con giorno e ora avvisa da sola all'ora della task (Profilo → *Reminders*:
Off, On time, 10 o 30 min prima); gli altri promemoria si scrivono con `;` o si mettono dall'editor. Avvisa **chi la
deve fare**: promemoria e riepiloghi sono delle task assegnate a te e di quelle di nessuno (che in uno space condiviso
suonano a tutti); una task di un'altra persona suona sul suo telefono e non sul tuo, e i suoi promemoria restano finché
non sono passati lì. La notifica
(con il colore dello spazio) ha **Done**, **In 1 h** e **Tomorrow**; toccandola si apre la task. Il permesso per le
notifiche si chiede la prima volta che serve; subito dopo, una volta, l'app propone gli **allarmi esatti** (senza,
Android può mostrare un promemoria fino a 10 minuti dopo; il Profilo lo ricorda finché non sono permessi). Si
imposta solo il prossimo allarme e lo si ricalcola a ogni modifica, dopo un riavvio, un aggiornamento o un cambio
d'ora o di fuso; i promemoria persi a telefono spento compaiono alla riaccensione se hanno meno di un giorno. Tutto
locale: nessun server, nessun permesso di rete.

**Riepilogo del mattino** (spento di default; Profilo → *Reminders* → *Morning summary*: un interruttore, e l'orario
scelto sull'orologio, 8:30 se non lo cambi):
una notifica al giorno con le task di oggi (in ordine d'ora), quelle in ritardo e le scadenze di oggi e di domani (in
ordine d'ora, "Deadline tomorrow 12:00 PM · …"; quelle senza ora dopo).
Arriva anche nei giorni vuoti, e lo dice ("Nothing planned for today"): acceso, arriva sempre. Toccandolo si apre **Tasks**.

**Riepilogo serale** (spento di default; Profilo → *Reminders* → *Evening summary*, 21:00 se non lo cambi): quello che
è ancora aperto oggi e in ritardo, le task di domani in ordine d'ora e le scadenze di domani, con la loro ora. Anche lui arriva sempre
("Nothing left for today"), ed è una notifica diversa da quella del mattino. Toccandolo si apre la **review di Focus** (lo swipe
stile Tinder) su quello che resta di oggi.

**Profilo** (in fondo al menù laterale, *Profile & settings*): **foto profilo** toccando il cerchio (il selettore di foto di
Android, senza permessi; si salva quadrata e piccola sul telefono, non va nei backup; dal cerchio la si cambia o
toglie), nome e cognome (toccandoli si apre la pagina **Profilo**, dove si cambiano e si salvano con *Save*), numeri di
task e note, riepilogo per spazio, **Known locations** (luoghi riconosciuti dopo `at`), **Reminders**, **Appearance**
(tema, chiaro o scuro, Colour e Size), i quick toggles di Add, **Pallino Cloud**, **Labs** (la provetta accanto al titolo della sezione: Space
schedule e Space dots), e in fondo la versione installata
("X.Y.Z+build.N", per esempio "0.15.0+build.130").

**Benvenuto**: al primo avvio puoi scegliere **Online**, con accesso o registrazione a Pallino Cloud, oppure
**Offline**, con il solo profilo locale. Le due schede mostrano la mascotte: online i pallini salgono nella nuvola,
offline restano con Pallino. L'accesso prende il nome dall'account e apre subito l'app; non serve creare prima un
profilo locale. Offline puoi collegarti in seguito dalle impostazioni. Il ripristino di un backup resta disponibile.

**Pallino Cloud**: il pulsante nel benvenuto e l'interruttore nelle impostazioni (icona della nuvola) aprono
l'accesso o la creazione di un account
(email, password di almeno 15 caratteri, nome e cognome). Il backend è [pallino-cloud](https://github.com/GabrieleGroppo/pallino-cloud)
(in sviluppo: `docker compose up` sul computer, e la build di debug usa `http://10.0.2.2:8080`, il computer visto
dall'emulatore; la release propone `https://cloud.pallino.me`, e l'indirizzo resta modificabile). Dopo l'accesso il profilo del telefono prende il nome
dell'account; poi un nome salvato dalla pagina Profilo va sul server, e uno cambiato altrove arriva quando l'app torna
in primo piano (se cambiano entrambi vince il server). I token sono cifrati con una chiave del Keystore di Android e
restano fuori dai backup. La sessione si rinnova da sola: l'access token dura 15 minuti, poco prima della fine il
refresh token li rinnova entrambi (il server li ruota); si rientra solo dopo 90 giorni senza aprire l'app, o se la
password cambia o si esce da un altro dispositivo. Senza rete la sessione resta.
Gli **space** sono sincronizzati con l'account: nome, colore e prompt.
- Al primo accesso quelli del telefono vengono caricati, mai eliminati.
- Uno space è il suo ID: con lo stesso ID (un backup ripristinato, un telefono cancellato) è lo stesso space, e si
  unisce da solo. Due space con lo stesso nome e ID diversi restano due: uno prende un numero (*Uni 2*), anche
  sull'account, e l'app chiede se tenerli entrambi o unirli (il contenuto passa all'altro, che resta, e il secondo va
  nel cestino). Prima di confermare elenca ogni progetto come `Space.Progetto`: *Uni 2.Tesi joins Uni.Tesi* se l'altro
  ne ha già uno con quel nome, *Uni 2.Esami moves to Uni.Esami* altrimenti. Lo stesso elenco compare eliminando uno
  space con *Move and delete*, e il cestino dice di quale space era un progetto. Fa eccezione uno space senza niente dentro, come il *Personal* di un telefono nuovo: non c'è niente da
  mescolare, quindi prende quello dell'account con il suo nome, colore e prompt, senza chiedere.
- Poi, per ogni space, vince l'ultima modifica, fatta qui o su un altro dispositivo.
- Uno space eliminato altrove va nel **cestino** del telefono con il suo contenuto, a meno che qui non sia stato
  modificato dopo; ripristinato, torna anche sull'account.
- La sincronizzazione avviene all'accesso, quando l'app torna in primo piano, un paio di secondi dopo una modifica e
  ogni 30 minuti circa anche con l'app chiusa. Prima di scaricare l'app chiede all'account se c'è qualcosa di nuovo:
  se non c'è, non scarica e non scrive nulla.
  Con l'app aperta, una modifica fatta su un altro dispositivo arriva subito: l'app ascolta gli eventi del server e
  smette di farlo quando esce dallo schermo.
- Uno space si può **condividere** con un altro account dello stesso server: nella pagina dello space, *Invite
  someone* mostra un QR code e un link, validi per una persona e sette giorni. Il QR, inquadrato con la fotocamera,
  apre Pallino direttamente su *Join* (`pallino://invite#…`), sul server del proprio account; il link si manda in un
  messaggio, e chi lo riceve entra da Profilo → *Join a shared space* (o aprendo il link). Tutti vedono e cambiano i progetti; nome, colore e prompt sono
  dell'owner, che può togliere chi vuole; un membro può uscire. Chi esce o viene tolto perde lo space dal telefono;
  task e note che aveva solo lì vanno nel suo cestino.
- Anche le **note** (liste, bookmark e template compresi) vanno sull'account e tornano, negli space propri e in quelli
  condivisi. Fissarne una non rimanda il suo testo; il testo parte qualche secondo dopo che si smette di scrivere. Se
  due telefoni scrivono la stessa nota resta l'ultimo testo, e l'altro è in *History*, nel menu della nota, da dove si
  può rimettere.
- Le **immagini** delle note vanno nello space sull'account appena aggiunte, di solito prima della nota. Sugli altri
  telefoni una nota arrivata mostra subito lo spazio dell'immagine, che si scarica quando la nota si apre; con
  Profilo → Pallino Cloud → *Pictures in advance* arrivano tutte prima, ma solo su Wi-Fi. Un'immagine oltre i 10 MB, o
  quando lo space non ha più posto (1 GB), resta solo su questo telefono. Serve un server con le immagini attive.
- Anche le **task** vanno sull'account e tornano, con sottotask, collegamenti a note e progetti, promemoria,
  ricorrenza e abitudine. Vince l'ultima modifica della task intera: se un telefono la completa offline e un altro la
  rinomina dopo, resta la rinomina. Una task assegnata a te lo è anche sugli altri tuoi telefoni; in uno space
  condiviso i membri sono persone dello space, e una task assegnata a un membro arriva a lui come sua.
- Le **chiavi API** sono per un programma che agisce per te, come un server MCP: Profilo → Pallino Cloud → *API
  keys*, con un server che le ha. Una chiave ha un nome, una scadenza (mai, 30 o 90 giorni, un anno) e, per ogni space
  del telefono che è già sull'account, che cosa può fare con task, note e progetti (leggere, creare, modificare,
  completare, rischedulare, eliminare…); un'azione diversa da leggere e creare accende anche *Read*. Crearla e
  cambiarne i permessi chiedono di nuovo la password, rinominarla no. Il segreto (`pallino_…`) si vede una sola volta,
  appena creata, fuori da screenshot e app recenti; si copia negli appunti come dato sensibile e non resta né sul
  telefono né sul server, che ne tiene solo l'impronta. I permessi su space che non sono su questo telefono restano
  come sono; *Revoke key* la spegne dalla richiesta successiva.
- Ordine degli space e delle task, persone senza account e luoghi restano sul telefono.
- *Erase all data* e il ripristino di un backup riguardano solo il telefono: non eliminano space sull'account. Al
  sync successivo gli space dell'account tornano e si uniscono per nome a quelli del telefono.

Spegnendo l'interruttore si esce anche dal server;
il profilo resta sul telefono.

**Account cloud e account locale** sono distinti.
- *Delete Pallino Cloud account*, da connessi e con la password, elimina l'account e tutto ciò che il server conserva
  (gli space). Tutti i dispositivi escono; il telefono conserva tutti i suoi dati, che restano solo locali.
- I dati del telefono si cancellano invece con *Erase all data* (sezione Data), che fa uscire anche da Pallino
  Cloud: l'account e i suoi space restano sul server e rientrando tornano.
Sezione **Data**:
- *Export all notes*: zip di file `.md` o `.pallino`;
- *Export backup*: un `.json` con tutte le task (subtask e link alle note compresi), le note, gli spazi con i loro prompt, i progetti e le preferenze;
- *Import*: un backup `.json` si **aggiunge** a quello che c'è (dopo conferma), senza cancellare niente: i suoi spazi e progetti si uniscono a quelli con lo stesso nome (uno spazio prende le persone che non ha, e il prompt se non ne ha), i luoghi a quelli noti; le task prendono id nuovi, e una nota con l'id di un'altra nota ne prende uno nuovo. Quello che c'è già uguale non si duplica (una nota con lo stesso id e lo stesso contenuto, una task uguale in tutto tranne l'id), così reimportare lo stesso file non aggiunge niente; una nota cambiata da allora entra come copia. Le preferenze restano quelle del telefono. Su un telefono vuoto (il solo *Personal* di partenza) gli spazi restano nell'ordine del backup. Un `.md`, un `.pallino` o uno zip di note vengono aggiunti allo spazio corrente;
- *Erase all data*: cancella task, note e preferenze di questo telefono, esce da Pallino Cloud (l'account resta) e
  riporta alla schermata di benvenuto.

Tutte le preferenze (utente, spazio, quick toggles, tema, chiaro o scuro, Colour, Size, spazio e filtri di Tasks, filtri salvati di Notes) sono salvate nel database.

**Voce** (solo per le task: il dettato delle note non è ancora pronto, e in modalità Note il microfono non c'è):
tieni premuto il microfono e rilascia, oppure scorri in su per bloccarlo, o tocca una volta per la
modalità mani libere (le pause vanno bene; *Done* per finire, *Cancel* per buttare). Lo fa il riconoscitore di Android
nella lingua scelta (vedi sotto), sul telefono se la lingua è scaricata (altrimenti il servizio vocale di Google,
non Pallino); il permesso del microfono si chiede la prima volta. Quello che senti compare mentre parli.
Per ora è preso alla lettera (l'AI lo leggerà meglio): in una task, una frase o un "then"/"poi" fa una task nuova; se
ne escono più d'una, un foglio le propone da scegliere (o *Keep as one*).

**Lingua del dettato**: Profilo → *Dictation* → *Language* (le lingue del telefono, più inglese e italiano; di default
la prima del telefono). Si chiede esplicitamente al riconoscitore, nella regione e nel modo (sul telefono o online)
che ha: da Android 13 lo dice lui, altrimenti si prova quello che di solito funziona finché uno va. Un telefono in
"English (Italy)" (`en-IT`, che come modello vocale non esiste) detta in inglese americano, e senza la lingua
scaricata offline si passa al riconoscimento online di Google invece di fallire.

**Parole chiave del dettato** (solo a voce; scritte restano parole), in inglese e in italiano:
- *urgent / urgente* → `!!!`; *important / importante / priorità alta* → `!!`; *low priority / bassa priorità / senza
  fretta / con calma / non urgente* → `!` (anche con "è", "it's", "molto" davanti);
- *remind me / ricordami / ricordamelo / avvisami* + quando → `;` ("ricordami domani mattina" → `;domani mattina`); con
  *30 minuti prima / un'ora prima / il giorno prima* → `;30m` / `;1h` / `;1d`; con *tra 20 minuti / tra un'ora* → l'ora
  esatta da adesso; "ricordami di chiamare Luca" è la task stessa ("Chiamare Luca");
- *project / progetto* + nome → `&nome` (un progetto dello spazio anche di più parole, se no una parola);
- *assign to / assegna a* + nome → `@nome`; *hashtag / etichetta* + parola → `#parola`.

**Barra di navigazione personalizzabile**: Profilo → *Navigation* → **Navigation bar**. Quattro voci: Focus, Timeline, Tasks
e Notes. Le frecce le spostano su e giù e l'interruttore nasconde Focus e Timeline (Tasks e Notes ci sono sempre);
l'anteprima si aggiorna subito, **Done** chiude e **Reset** ripristina l'ordine iniziale. Nascondere una voce cambia solo la barra: i suoi dati e
i collegamenti interni restano. Ordine e
visibilità sono salvati nel database e nei backup; impostazioni vecchie o incomplete vengono normalizzate.
**La prima voce da sinistra è la pagina di partenza**: l'app, riaperta dopo essere stata chiusa, parte da lì (Focus,
se l'ordine non è cambiato; la prima visibile, se Focus è nascosto), e l'Indietro torna lì prima di uscire dall'app. Riaperta
dall'icona mentre era in background, resta dov'era (`AppNavigation.start`).
La configurazione è un modello immutabile (`NavigationPreferences`), con un unico renderer `BottomNav` per tutte
le schermate, e non una serie di condizioni replicate per ogni tab.

Le ultime tre ricerche non vuote sono memorizzate localmente nella sezione **Recent**, dalla più recente; una ricerca
ripetuta torna in cima senza duplicati. Si aggiorna dopo una breve pausa, alla conferma, cancellazione o uscita.

**Search**: ricerca testuale su task e note, anche archiviate (dopo le altre; tocca una nota per aprirla), filtri Tutti/Task/Note e per spazio,
domande tipo "What's due this week?", "Rotaract tasks assigned to me".
Si apre dalla lente in alto su Tasks, Notes, Focus e Timeline, o tirando giù in cima a qualsiasi pagina (non in quella di una nota, dove tirare giù è risalire il testo o scrivere; il gesto si spegne in Profilo → *Navigation* → **Pull down for Search**): campo e tastiera
si aprono subito. Si torna usando la barra inferiore, oppure Indietro alla pagina di provenienza. Aprendo un risultato e tornando alla ricerca,
testo e filtri restano come erano.

**Tasks**: elenco raggruppato per giorno, con in cima **Inbox** per le task senza data (una task senza
data resta senza data, anche con una scadenza: non diventa "oggi"; solo un orario da solo, "at 6pm", vuol dire oggi;
nella Inbox le task con la scadenza più vicina stanno in cima), filtro per spazio, task spuntabili. Le righe sono
compatte: titolo, spazio e icone con i valori (il bersaglio e la data della scadenza, la freccia e il titolo della task
madre), senza descrizione (è nella pagina della task) né le parole *Deadline* o *Subtask of*; TalkBack le legge intere.
Foglio **Filtri**, che si sommano tra loro:
- *Priority*: Any, !!!, !!, !, *No priority*;
- *When*: Any, *Overdue* (aperte, con il giorno o la scadenza passati), *Today* e *Next 7 days* (con il giorno o la scadenza), *With a deadline*, *No date* (nella Inbox, anche con una scadenza);
- *Project*: Any, *No project* (anche su tutti gli spazi) e, scelto uno spazio, i suoi progetti (gli stessi dei chip in alto);
- *Assigned to*: Anyone, Me, *Nobody* e, scelto uno spazio, le sue persone;
- *Status*: Any, *To do*, *In progress*;
- *Hide completed*: **acceso di default**, le task completate non si vedono finché non lo si spegne.

**Status**: una task è *To do*, *In progress* o *Done*. Con un giorno **e** un'ora va *In progress* da sola quando
arriva quel momento (anche mentre la guardi), finché non è fatta, rimandata o spostata più avanti: lo snooze, *Tomorrow*,
un altro giorno o un'ora dopo la rimettono da fare. Con solo il giorno, o senza data, si avvia a mano: *Start* nella
pagina della task, lo stato nell'editor (*To do* / *In progress*) o lo swipe *In progress*; completarla, rimandarla o
spostarla più avanti la riporta da fare, e riaperta è di nuovo da fare. Una task in corso ha il **pallino pieno a
metà** (in Tasks, in Focus e nella sua pagina, dove *Status* dice anche da quando), e in Focus sale un po' ("In
progress"). Toccare il pallino la completa, come sempre. I sottotask non cambiano lo stato del genitore.

Spazio e filtri **restano come li lasci**, anche chiudendo l'app: sono tra le preferenze (nel database e nel backup).
Così le completate restano nascoste finché non si tocca *Hide completed*; con loro nascoste, una task spuntata (anche
con lo swipe) esce dalla lista e il toast ha *Undo*. Il pallino sul pulsante dei filtri dice che qualcosa è cambiato
rispetto all'inizio (anche le completate mostrate). Cambiando spazio, un progetto o una persona scelti tornano ad Any
(sono di quello spazio); *No project*, Me e Nobody restano; un progetto o una persona che non ci sono più (eliminati,
rinominati) contano come Any, e uno spazio eliminato riporta a *All*. *Reset* li riporta come all'inizio.

**Non implementato**: impostazioni spazio, account e sync, riconoscimento vocale e AI per Focus; l’estrazione di task dalle note è disponibile sul telefono e, con la propria chiave, su Google AI Studio.
Quello che manca è in [docs/BACKLOG.md](docs/BACKLOG.md).

### Compilare l'APK

`scripts/check.sh` fa test e lint e li riassume in una riga (`--install` installa anche la build di debug
sull'emulatore).

### Branch, versioni e release

Il lavoro segue **GitFlow** (non trunk-based): `main` contiene solo versioni rilasciate, `dev` integra il lavoro
finito, ogni modifica nasce su `feature/<nome>` da `dev` e ci rientra con un merge `--no-ff`. Le versioni seguono
**Semantic Versioning** (`MAJOR.MINOR.PATCH`; finché la prima cifra è 0 l'app è in beta). Le regole complete sono nelle
skill [`gitflow`](.claude/skills/gitflow/SKILL.md) e [`semver`](.claude/skills/semver/SKILL.md). Cosa porta ogni
versione è nel [CHANGELOG](CHANGELOG.md): ogni feature aggiunge le sue righe sotto `[Unreleased]` prima di entrare in `dev`.

```bash
scripts/release.sh status        # ultima versione, cosa aspetta su dev, branch aperti
scripts/release.sh start 0.15.0  # release/0.15.0 da dev: versionName, versionCode e CHANGELOG aggiornati
scripts/release.sh finish        # gate: CI verde sul branch; poi merge in main, tag v0.15.0, merge in dev
scripts/release.sh publish       # push di main, dev e del tag insieme; segue la CI fino alla Release
scripts/release.sh hotfix        # hotfix/0.15.1 da main, per un bug della versione rilasciata
scripts/dora.py                  # le quattro metriche DORA lette dai tag v*
```

Su GitHub `main` e `dev` non accettano force push né cancellazioni, e i tag `v*` non si spostano né si cancellano:
una versione pubblicata resta quella. Dependabot apre ogni settimana le pull request degli aggiornamenti delle
dipendenze verso `dev`.

**Analisi statica (SonarQube)**: `scripts/sonar.sh` avvia (se serve) un SonarQube Community locale in podman
(container `pallino-sonar`, solo su `127.0.0.1:9000`: il codice non esce dal PC), fa test con copertura (JaCoCo,
anche delle classi caricate da Robolectric), lint e analisi, e riassume in poche righe quality gate, misure, regole
e file con più problemi. Il profilo Kotlin del progetto è *Sonar way comprehensive*. Token e login stanno in
`~/.sonar/` (fuori dal repo). Prima volta su un altro PC: `podman run -d --name pallino-sonar -p
127.0.0.1:9000:9000 -e SONAR_ES_BOOTSTRAP_CHECKS_DISABLE=true docker.io/library/sonarqube:community`, poi un token
utente in `~/.sonar/pallino-token`. Le versioni delle dipendenze sono in `gradle/libs.versions.toml`.

Serve un JDK 25 (quello di Android Studio, che usano anche gli script e la CI) e l'Android SDK (API 35, build tools 36).

L'identità Android (`applicationId`) è **`it.gabrielegroppo.pallino`**: usare questo package nella registrazione
Android di Firebase. Il codice Kotlin e il namespace restano `com.gabriele.pallino`. Le vecchie build
`com.gabriele.taskapp` e `com.gabriele.pallino` sono app distinte: per trasferire task, note e preferenze esportare
un backup dalla vecchia app e ripristinarlo nella nuova. Le installazioni possono coesistere; la nuova non legge
automaticamente i dati privati delle precedenti.

```bash
./gradlew testPlayDebugUnitTest   # test: parser, database, promemoria (Robolectric)
./gradlew assemblePlayRelease     # APK: app/build/outputs/apk/play/release/app-play-release.apk
```

**Scaricare l'ultima versione**: a ogni push su un branch il workflow `.github/workflows/build-apk.yml` cerca
segreti finiti nei commit (gitleaks) e compila l'APK firmato; test e lint li fa solo dove nasce una versione, su
`main`, `release/*` e `hotfix/*` (su `dev` e sui feature branch li fa `scripts/check.sh` prima del merge). Se uno di
questi passi fallisce non si pubblica niente. Su `main`, che riceve solo i merge di release e hotfix, pubblica l'APK in una **Release** "vX.Y.Z" del
repository (privato: la vede solo chi ha accesso), con la sezione di quella versione del CHANGELOG come note. Si
ferma se `versionName` non è `X.Y.Z` o se quel tag è già su un altro commit, cioè una release senza versione nuova.
Restano le ultime 5 Release, ma i tag `v*` restano tutti. Su `dev` pubblica una prerelease "dev build N".
Dal telefono, da github.com loggato: *Releases → Latest* (`/releases/latest`) e si scarica
`pallino-<versione>-build<N>.apk`. Si installa sopra la versione precedente e tiene i dati. Sugli altri branch
l'APK è solo un artifact della run.

**Firebase App Distribution**: lo stesso APK firmato va anche ai tester, che non hanno accesso al repo. Le release di
`main` vanno al gruppo indicato nella variabile `PALLINO_DISTRIBUTION_GROUP_RELEASE`, le dev build di `dev` a quello in
`PALLINO_DISTRIBUTION_GROUP_DEV`, con le stesse note (oggi entrambe `test-a`). Il tester accetta l'invito
via email e installa e aggiorna Pallino dall'app *Firebase App Tester*; le build lì scadono dopo 150 giorni. Servono
due secret: `PALLINO_DISTRIBUTION_APP_ID` (l'App ID Firebase dell'app `it.gabrielegroppo.pallino`,
`1:…:android:…`) e `PALLINO_DISTRIBUTION_SA_JSON` (la chiave JSON di un service account con il ruolo *Firebase App
Distribution Admin*). Senza, il passo si salta e il resto della pipeline non cambia; lo stesso se manca il gruppo del
branch. I gruppi si creano nella console, in *App Distribution → Testers & Groups*: le variabili (GitHub → Settings →
Secrets and variables → Variables) vogliono il loro alias, scritto sotto il nome.

**Firma**: tutti gli APK di release sono firmati con la stessa chiave, così ognuno aggiorna il precedente. La chiave
non è nel repo: sul PC è in `~/.android/pallino-release.jks` con la password in
`~/.android/pallino-release.properties` (Gradle la usa da sola per `assembleRelease`); su GitHub è nei secret
`PALLINO_KEYSTORE_BASE64`, `PALLINO_KEYSTORE_PASSWORD`, `PALLINO_KEY_ALIAS`. **Va conservata** (copia dei due file in
un posto sicuro): senza, nessun aggiornamento si potrà installare sopra l'app. Senza chiave la build di release
usa quella di debug, e la pipeline su `main` si ferma invece di pubblicare.

Le build di debug (Android Studio, `assembleDebug`) hanno la chiave di debug: non si installano sopra una
release, e viceversa, senza disinstallare.

### Anteprime

Schermate reali acquisite su **Google Pixel 7** (1080 × 2400), con Pallino **0.14-beta**, variante Play debug,
il 4 novembre 2026. Tema chiaro e dati di esempio da [`demo/pallino-demo.json`](demo/pallino-demo.json).
La schermata Capture mostra una frase dimostrativa in italiano, non salvata come task.

| Capture · linguaggio naturale | Scrittura Markdown | Anteprima della nota | Notes |
|---|---|---|---|
| ![Capture con data, ora, priorità, tag e progetto riconosciuti](docs/preview/0_capture.png) | ![Editor Markdown di una nota](docs/preview/1_note_writing.png) | ![Nota formattata con evidenziazione e checklist](docs/preview/2_note_preview.png) | ![Griglia delle note, spazi e tag](docs/preview/6_notes.png) |
| **Tasks** | **Focus** | **Review today** | **Profilo e spazi** |
| ![Task raggruppate per giorno, con sottotask](docs/preview/3_tasks.png) | ![Task ordinate per importanza con il motivo della scelta](docs/preview/8_focus.png) | ![Revisione delle task di oggi con azioni a scorrimento](docs/preview/9_review.png) | ![Profilo locale, statistiche e spazi](docs/preview/10_profile.png) |

### Sync di space e progetti

Pallino Cloud sincronizza progetti, note (con le immagini) e task con un cursore incrementale.
La variante `play` include push FCM opzionali: per una build con il progetto Firebase configurato passare
`-PfirebaseConfig=/percorso/google-services.json` oppure la variabile PALLINO_FIREBASE_CONFIG. La configurazione
client deve riferire it.gabrielegroppo.pallino. La variante `foss` non include Firebase. Il controllo periodico (ogni
30 minuti) vale per entrambe, anche con le push.
Il backend rimane utilizzabile su un proprio server. Dettagli e limiti: docs/SYNC.md.

## Licenza

Pallino è software libero sotto **GNU Affero General Public License v3.0 o successiva** (`AGPL-3.0-or-later`, file
`LICENSE`). Il flavor `play` usa Firebase Cloud Messaging, ML Kit e Google Play services, che non sono liberi: il
permesso aggiuntivo della sezione 7 in `LICENSE-EXCEPTION.md` consente di distribuirlo comunque; il flavor `foss` non li
usa. Il nome "Pallino" e il logo non sono coperti dalla licenza: una versione modificata va distribuita con un altro
nome e un'altra icona. Le librerie e i font inclusi hanno le loro licenze (MIT, Apache 2.0, SIL OFL), compatibili.

