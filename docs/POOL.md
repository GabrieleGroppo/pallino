# Il pool

Pallino con meno da imparare: **una lista e una riga**. È l'app dalla 0.31: tre pagine affiancate (Timeline, le task,
le note) sulla stessa riga in basso. Viene dai punti 1, 2, 3, 6 e 7 di *Finding things faster* in
[BACKLOG.md](BACKLOG.md).

## Com'è

- **Una pagina sola**, senza titolo: in alto la sua icona, la data (o lo spazio scelto), che cosa c'è oggi in due parole e
  le iniziali; sotto, le task.
- **Dove si è**: mentre si passa da una pagina all'altra, sopra la riga compaiono le tre icone, con quella della pagina
  accesa; un secondo dopo non ci sono più. Con la tastiera aperta il dito non cambia pagina.
- **La lista** ha le task di tutti gli spazi, divise come si vuole: *Day*, *Project*, *Priority* e, se si condivide uno
  spazio, *Person*. Se ne sceglie una alla volta e resta anche al riavvio. Cambiano solo i titoli: le task ci sono sempre
  tutte, e dentro ogni gruppo vanno per data. Done è in fondo, chiuso.
  - *Day*: Overdue, Today, Tomorrow, This week, Next week, i mesi, No date;
  - *Project*: per primi quelli con più da fare, in fondo le task senza progetto. Il titolo di un progetto mostra solo le
    sue task, per data; il suo nome in alto, con la ×, torna a tutte. Quello che si scrive intanto va sotto di lui.
- **I filtri** si aprono dal basso, dal tondo a destra dei gruppi (e dei filtri delle note), sotto le iniziali: *When*,
  *Priority*, *Status* e, se si condivide uno spazio, *Who*; per le note che cosa c'è da fare dentro. La lista dietro cambia
  subito e un secondo tocco toglie. *Keep this filter* tiene la scelta con un nome: da lì in poi è in cima al foglio, sotto
  *Yours*, e tenendola premuta si rinomina o si elimina (con Undo). Fuori dal foglio non c'è altro che il tondo, pieno
  finché un filtro è acceso. Al riavvio si riparte senza filtri accesi; quelli tenuti restano, anche nei backup. Una task
  appena scritta che i filtri nascondono lo dice.
- Ogni riga ha la casella nella forma e nel colore del suo spazio. Lo swipe su una task è spento, perché il dito
  verso sinistra porta alle note; si riaccende dal Profilo, e allora alle note si va da fuori dalle righe. Se la lista è lunga, il bordo destro si trascina dall'inizio alla fine.
- **La riga in basso** scrive, trova e apre:
  - `Buy candles tomorrow at 18 !! #dinner` è una task, e sopra la riga si legge che cosa sarà e dove andrà;
  - intanto la lista mostra quello che c'è già di simile: task, progetti e spazi;
  - `#dinner` da solo mostra le sue task; un elenco incollato diventa una task per riga;
  - nessun simbolo è obbligatorio: le date si scrivono anche `5 gennaio`, `January 5th`, `at 18`. Sopra la riga si propone
    solo quello che può essere un `#` o un `@` che si sta scrivendo.
- **La riga cerca, il + crea.** Invio, che sulla tastiera è una lente, non crea niente: chiude la tastiera e lascia quello
  che si è trovato (o apre il progetto o lo spazio, se c'è scritto solo il suo nome). Il + della riga apre dal basso il
  riquadro della task (`NewTaskSheet`) con le parole già dentro; il + tondo sulla pagina delle task, la scorciatoia e il widget lo aprono senza passare dalla riga.
  - Una fila di chip ha tutto quello che una task può avere (`TaskChips`): un tocco apre un menù senza chiudere la
    tastiera, e la scelta scrive nel testo quello che si potrebbe scrivere a mano. I luoghi non ci sono: "at" è ambiguo
    con l'ora.
  - La freccia, o Invio, aggiunge la task, e il riquadro resta per un'altra. Si chiude con "indietro" o toccando fuori;
    quello che vi resta scritto è sulla riga, perché il testo è lo stesso.
- **A voce, con Rambler**, dal riquadro del +: finché non c'è scritto niente, al posto della freccia c'è il pallino che
  parla (`AppIcons.Rambler`). Un tocco e Rambler prende il posto della scrittura, a tutto schermo (`RamblerPage`), con un campo di
  pallini attraversato da un'onda alta quanto la voce (`VoiceDots`: i pallini stanno fermi e crescono, niente salta).
  - Si dice tutto di seguito e le task arrivano mentre si parla, una scheda ciascuna (`RamblerCard`): titolo, dettagli, giorno,
    scadenza, priorità, ripetizione, promemoria, persona e luogo nei colori che hanno quando si scrivono, e in fondo lo
    spazio e il progetto. Le ultime parole restano sotto le schede finché non sono lette anche loro.
  - A ogni pausa si rilegge tutto da capo, non solo il nuovo: così un ripensamento ("anzi, venerdì") corregge la scheda di
    prima (`Rambler`). In cloud ogni lettura è una richiesta con la propria chiave: una alla volta, e non più di una ogni 4
    secondi. Alla fine, se l'ultima lettura aveva già tutto, non se ne fa un'altra.
  - *Done* (o "indietro") finisce di ascoltare. Poi una × lascia fuori una task, un tocco sullo spazio lo cambia, *Say more* ne
    dice altre e *Add N tasks* le salva, con Undo.
  - **Un tocco su una scheda la apre per modificarla** (`RamblerCardSheet`), come si scrive una task: la riga in cui si sarebbe
    potuta scrivere, luogo e promemoria compresi (`wholeLineOf`), la descrizione, i chip e lo spazio. La tastiera esce solo
    toccando il testo, dove c'è la parola da correggere. Comunque si chiuda, le modifiche restano. Se si sta ancora
    ascoltando, il tocco finisce l'ascolto. Un `#progetto` o una `@persona` che stanno solo in un altro spazio ci portano la task.
  - Quello che si è lasciato fuori, spostato o modificato resta così anche se si dice altro: di una task modificata si rifà
    solo ciò che si è toccato (`SpokenEdit`), e il resto si corregge ancora a voce.
  - La × in alto torna a scrivere e non aggiunge niente; se si era detto qualcosa, un messaggio con Undo lo riporta.
  - **Lo spazio lo capisce l'AI**: da come si chiamano gli spazi, dai progetti che hanno e da chi c'è (`RamblerProtocol`), anche
    se non lo si nomina. In uno spazio condiviso va solo quello che parla di ciò che si condivide o di chi c'è; nel dubbio, dove
    andrebbe una task scritta. Se si è scelto uno spazio nel riquadro prima di parlare, vanno tutte lì. Le istruzioni proprie di uno
    spazio, o di un progetto, non ci sono ancora.
  - **Due progetti con lo stesso nome in due spazi** li distingue lo spazio: quello capito, poi quello della persona, poi quello
    che si sta guardando. Se non lo dice niente, la task va in quello che vede solo l'utente, e lo spazio sulla scheda la
    porta nell'altro, sempre nel progetto con quel nome.
  - Le trova l'AI scelta nel Profilo (`ReadSpokenTasks`); spenta, o se non risponde, ci pensano le regole: una task per frase o dopo
    un "poi", nello spazio che dicono "#" e "@", e la pagina lo dice. Quello che l'AI aveva già capito resta. Con l'AI in cloud
    vanno a quel servizio, con la propria chiave, le parole dette e i nomi di spazi, progetti e persone; il riconoscimento
    vocale resta quello di Android.
  - C'è dove si creano task, cioè nella loro pagina e nella Timeline; nelle note no. Sulla riga in basso non c'è: la riga
    arriva fino al bordo.
- **Gli spazi stanno in basso**, dietro il tondo accanto alla riga, che dice in quale si è. Tenendolo premuto escono in
  colonna: il dito sale su uno e lo lascia, e si è là, anche da uno spazio a un altro. Un tocco li lascia aperti, due
  tocchi veloci tornano a tutti gli spazi. Sopra la riga non ci sono, neanche con il cursore dentro. Mentre si scrive il
  tondo cambia solo se lo spazio lo dicono le parole (`#progetto`, `@persona`) o lo si sceglie lì; dove andrà la task è scritto sopra la riga.
- **Uno spazio è una vista, non una pagina**: resta tutto fermo, e la lista ha solo le sue task. Back torna a tutte.
- **A sinistra della lista** (il dito verso destra) c'è la Timeline, con la stessa riga in basso, che non si muove passando
  dall'una all'altra. Quello che si sceglie vale in tutte e due: nella Timeline le task degli altri spazi, o degli altri
  progetti, restano alla loro ora ma sbiadite, perché quel tempo non è libero. Le righe parlano come nella lista: casella
  nella forma dello spazio, `#progetto`, ore nel formato del telefono.
- **A destra** (il dito verso sinistra) ci sono le note, a schede su due colonne (di più dove c'è posto), l'ultima scritta
  per prima. Una scheda ha come si chiama la nota, i suoi primi blocchi e, in fondo, la forma dello spazio con il
  `#progetto` (o il nome dello spazio) e il giorno, corto: *Today*, *Tue*, *18 Dec*. Si chiama con il nome che le è stato
  dato o, senza, con la sua prima riga; se comincia con una lista, la lista basta. In alto c'è *Notes*, o lo spazio scelto, senza le iniziali (stanno sulle task).
  Lì la riga in basso cerca soltanto, nel testo intero delle note, e quello che trova è a righe, con le parole evidenziate;
  lo spazio e il progetto scelti sono gli stessi. Il + ne apre una vuota a
  tutto schermo, e se resta vuota non si tiene. Quello che si cerca si cerca anche fra le task (e al contrario): un bottone
  porta all'altra pagina. Ciò che porta a una nota ha gli angoli squadrati.
  Sotto il titolo ci sono i progetti, scritti nel colore del loro spazio, per vedere solo le note di uno, e il bottone dei filtri.
- **Archivio e modelli, per ora, non ci sono**: niente pagine, e niente *Archive* nel menu di una nota. Le note già
  archiviate e i modelli già salvati restano come sono (telefono, backup, sync): non stanno fra le altre note, ma cercando
  le loro parole si trovano, dopo le altre, e una nota archiviata ha *Take out of the archive* nel suo menu.
- **Una nota** è il suo testo, da scrivere dove si legge: niente titolo sopra (il nome serve solo negli elenchi) e niente
  *Edit* e *Preview*. In alto lo spazio e il progetto in cui sta, il contatore delle task aperte, il lucchetto e un menu corto.
  Una nota sta in un solo progetto, o in nessuno, come una task: un tocco lì sopra cambia l'uno o l'altro. In un altro
  spazio va senza progetto e con le sue task collegate (e le loro sottotask), perché un collegamento vale dentro uno spazio,
  anche su Pallino Cloud; *Undo* rimette tutto com'era. Una nota che prima della 0.32 era in più progetti sta nel primo: gli
  altri suoi tag restano salvati finché non se ne sceglie uno. Mentre si
  scrive, sopra la tastiera c'è la barra; `/` è solo per chi ha una tastiera vera. *Order the lists* apre una lista per volta
  da riordinare, spuntare o ripulire. Che cosa si può scrivere è in [MARKDOWN.md](MARKDOWN.md).
  Il lucchetto disattiva la scrittura lasciando intatti impaginazione e scorrimento. Le caselle restano spuntabili.
- **Task collegate**. Il contatore apre tutte le task della nota, anche quelle completate. Da lì se ne può aggiungere
  una, spuntarla, modificarla o scollegarla. *Make task* lascia le righe selezionate nel testo. Le vecchie task
  incorporate restano leggibili e funzionanti. Dalla lista delle task, *Open note* riapre la nota collegata.
- **Dalle iniziali** si apre la pagina di chi la usa: le task in numeri, quanto è fatto in ogni
  spazio, gli spazi e le persone, il Profilo, *Connections* (le chiavi API, per altri programmi) e *About*, con la
  versione. Non ci si arriva con il dito.
- **Focus è un modo, non una pagina**: tirando giù a lungo la lista, con una vibrazione, resta solo quello che non può
  aspettare (urgente, scaduto o di oggi), con la revisione di oggi; × o Back ne escono.
- **`#` richiama un progetto**, e solo quello. Il progetto resta quello di prima (nello spazio, sincronizzato, con le sue
  note): cambia solo come si chiama. Il primo `#` di una task è il suo progetto, creato se manca; un altro resta scritto nel
  titolo. Due progetti con lo stesso nome in due spazi sono uno solo. `&` continua a funzionare. In uno spazio con già 10
  progetti la task si salva senza, e lo si dice.
- **I tag di prima** non si vedono e non si scrivono più, ma restano sulle task: il web li usa.
- **Fuori dalla loro pagina le note non si vedono**: le altre parlano solo di task.
- **Dove va una task**: nello spazio scelto sulla riga; se no in quello della persona (`@luca`), in quello che si guarda, in
  quello del progetto; se no in uno solo tuo. Da sola non finisce mai in uno spazio condiviso.
- **Una task aperta** è la stessa riga, da correggere come la si è scritta, con sotto giorno, persona e priorità a un tocco.
  Lo spazio si cambia da Details: spostare una task non è una cosa da fare per sbaglio.
  Il resto è in *Details*.
- **Le altre pagine sono fatte allo stesso modo**: il nome in alto su una pagina piatta, gli stessi pulsanti tondi
  (`PageTop`, `TopButton`), ogni spazio con la sua forma e il suo colore. La ruota a dodici denti è magenta e il
  pentagono è ottanio. Se due spazi arrivano con lo stesso colore, l’app li distingue localmente, anche dopo un
  riordino. Quando si esauriscono le otto palette, genera i colori aggiuntivi senza modificare i dati condivisi.

## Che cosa non cambia

Database, backup, file `.pallino` e protocollo di sync sono quelli di Pallino: una task fatta qui è una task normale anche
per il web e per le versioni di prima. Il parser condiviso (`:core`) non è toccato: il pool ne rilegge il risultato in
`logic/pool/PoolLine.kt`. Come è divisa la lista è una preferenza in più (`taskGrouping`), e i filtri tenuti per le task
un'altra (`savedTaskFilters`): le altre versioni le ignorano.

## Che cosa manca

- `#` sul web e nel parser condiviso; le guide dentro l'app dicono ancora `&progetto`.
- Sul web le note hanno ancora tabelle, formule e diagrammi: qui il loro testo resta com'è scritto.
- L'archivio e i modelli: se tornano, le loro pagine sono da rifare. Le note archiviate e i modelli ci sono ancora
  (`Note.archived`, `NoteType.Template`).
- Tidy, l'AI che riordina una task: tolto con Add, da rifare per la riga in basso (vedi [BACKLOG.md](BACKLOG.md)).
- Le statistiche dicono quello che c'è adesso. Per "fatte questa settimana" una task dovrebbe salvare quando è stata
  fatta: è un campo nuovo, anche per il sync.
- I webhook, accanto alle chiavi API in *Connections*: prima servono sul server.

## Dove sta il codice

`logic/pool/`: che cosa vuol dire una riga (`PoolLine`), che cosa c'è e dove va (`Pool`), come si divide (`PoolSection`), i
numeri (`PoolStats`). `ui/pool/`: la lista (`PoolScreen`), la riga (`PoolLineBar`), il
riquadro del + (`NewTaskSheet`), la voce (`Rambler`, con `RamblerPage`, `RamblerCard` e `RamblerCardSheet`), gli spazi in basso (`SpaceSwitch`), la pagina dietro le iniziali (`PoolProfilePage`), quello che la Timeline riceve dalla lista (`PoolBeside`), le
note a destra (`PoolNotesPage`, con le schede di `PoolNoteCard` e il suo `PoolNotesViewModel`), le icone delle pagine (`PageMarks`) e la testa delle
altre (`PageTitle`). `ui/notes/NotePage.kt`: una nota. `ui/focus/FocusMode.kt`: Focus. `ui/App.kt` apre il pool per primo.

Le pagine di prima (Home, Tasks, Search, Add, l'elenco delle note a schede) non sono più nel codice: sono nella storia di
git, fino alla 0.30. Restano `logic/pool/LeftOnAdd.kt` e `data/capture/`, che fanno una nota della bozza lasciata su Add.
