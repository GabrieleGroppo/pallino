# Il pool (prototipo)

Una Pallino con meno da imparare: **una lista e una riga**. Vive solo su questo branch, da provare accanto all'app vera;
niente di quanto segue è deciso. Prova insieme i punti 1, 2, 3, 6 e 7 di *Finding things faster* in
[BACKLOG.md](BACKLOG.md).

## Com'è

- **Una pagina sola**, senza titolo: in alto la data (o lo spazio scelto), che cosa c'è oggi in due parole e le iniziali;
  sotto, le task.
- **La lista** ha le task di tutti gli spazi, divise come si vuole: *Day*, *Project*, *Priority* e, se si condivide uno
  spazio, *Person*. Se ne sceglie una alla volta e resta anche al riavvio. Cambiano solo i titoli: le task ci sono sempre
  tutte, e dentro ogni gruppo vanno per data. Done è in fondo, chiuso.
  - *Day*: Overdue, Today, Tomorrow, This week, Next week, i mesi, No date;
  - *Project*: per primi quelli con più da fare, in fondo le task senza progetto. Il titolo di un progetto mostra solo le
    sue task, per data; il suo nome in alto, con la ×, torna a tutte. Quello che si scrive intanto va sotto di lui.
- Ogni riga ha la casella nella forma e nel colore del suo spazio. Lo swipe su una task è spento, perché il dito
  verso sinistra porta alle note; si riaccende dal Profilo, e allora alle note si va da fuori dalle righe. Se la lista è lunga, il bordo destro si trascina dall'inizio alla fine.
- **La riga in basso** scrive, trova e apre:
  - `Buy candles tomorrow at 18 !! #dinner` è una task, e sopra la riga si legge che cosa sarà e dove andrà;
  - intanto la lista mostra quello che c'è già di simile: task, progetti e spazi;
  - `#dinner` da solo mostra le sue task; un elenco incollato diventa una task per riga; il microfono fa lo stesso a voce;
  - i chip sopra la riga (giorni, persone, progetti) aggiungono quello che non si sa come scrivere. Nessun simbolo è
    obbligatorio: le date si scrivono anche `5 gennaio`, `January 5th`, `at 18`.
- **Gli spazi stanno in basso**, dietro il tondo accanto alla riga, che dice in quale si è. Tenendolo premuto escono in
  colonna: il dito sale su uno e lo lascia, e si è là, anche da uno spazio a un altro. Un tocco li lascia aperti. Con il
  cursore sulla riga sono in fila sopra di lei. Mentre si scrive il tondo dice dove andrà la task, e la sposta.
- **Uno spazio è una vista, non una pagina**: resta tutto fermo, e la lista ha solo le sue task. Back torna a tutte.
- **A sinistra della lista** (il dito verso destra) c'è la Timeline, con la stessa riga in basso, che non si muove passando
  dall'una all'altra. Quello che si sceglie vale in tutte e due: nella Timeline le task degli altri spazi, o degli altri
  progetti, restano alla loro ora ma sbiadite, perché quel tempo non è libero. Le righe parlano come nella lista: casella
  nella forma dello spazio, `#progetto`, ore nel formato del telefono.
- **A destra** (il dito verso sinistra) ci sono le note, fatte come le task: per quando sono state scritte, l'ultima per
  prima, con la forma dello spazio, la prima riga, il `#progetto` e un'occhiata al resto. Lì la riga in basso scrive una nota
  e cerca nel testo intero delle note; lo spazio e il progetto scelti sono gli stessi. Un testo incollato è una nota sola, com'è.
  Archivio e modelli restano nel Profilo, *Open notes*.
- **Dalle iniziali** si apre la pagina di chi la usa: le task in numeri, quanto è fatto in ogni
  spazio, gli spazi e le persone, il Profilo e *About*, con la versione. Non ci si arriva con il dito.
- **Focus è un modo, non una pagina**: tirando giù a lungo la lista, con una vibrazione, resta solo quello che non può
  aspettare (urgente, scaduto o di oggi), con la revisione di oggi; × o Back ne escono.
- **`#` richiama un progetto**, e solo quello. Il progetto resta quello di prima (nello spazio, sincronizzato, con le sue
  note): cambia solo come si chiama. Il primo `#` di una task è il suo progetto, creato se manca; un altro resta scritto nel
  titolo. Due progetti con lo stesso nome in due spazi sono uno solo. `&` continua a funzionare. In uno spazio con già 10
  progetti la task si salva senza, e lo si dice.
- **I tag di prima** non si vedono e non si scrivono più, ma restano sulle task: il web e l'app vera li usano.
- **Fuori dalla loro pagina le note non si vedono**: le altre parlano solo di task.
- **Dove va una task**: nello spazio scelto sulla riga; se no in quello della persona (`@luca`), in quello che si guarda, in
  quello del progetto; se no in uno solo tuo. Da sola non finisce mai in uno spazio condiviso.
- **Una task aperta** è la stessa riga, da correggere come la si è scritta, con sotto giorno, persona e priorità a un tocco.
  Lo spazio si cambia da Details: spostare una task non è una cosa da fare per sbaglio.
  Il resto è in *Details*, la pagina di prima.

## Che cosa non cambia

Database, backup, file `.pallino` e protocollo di sync sono quelli di Pallino: una task fatta qui è una task normale anche
per il web e per l'app vera. Il parser condiviso (`:core`) non è toccato: il pool ne rilegge il risultato in
`logic/pool/PoolLine.kt`. Come è divisa la lista è una preferenza in più (`taskGrouping`), che le altre versioni ignorano.

## Prima di un eventuale merge

- `applicationId` in `app/build.gradle.kts` e `app_name` in `strings.xml`: qui sono `….pool` e *Pallino pool*, per
  installarla accanto a Pallino. Le notifiche push di Firebase sono registrate per l'altro id. Anche `PACKAGE` in
  `benchmark/` è quello di Pallino.
- Le pagine Home, Tasks, Search e il task in Add ci sono ancora ma non ci si arriva più (Tasks solo da una nota, per le
  sue task): da togliere, o da rimettere.
- `#` sul web e nel parser condiviso; le guide dentro l'app dicono ancora `&progetto`.
- Decidere se le note restano, e se lo swipe su una task torna (oggi `swipeLeft` parte da *Off*).
- Le statistiche dicono quello che c'è adesso. Per "fatte questa settimana" una task dovrebbe salvare quando è stata
  fatta: è un campo nuovo, anche per il sync.

## Dove sta il codice

`logic/pool/`: che cosa vuol dire una riga (`PoolLine`), che cosa c'è e dove va (`Pool`), come si divide (`PoolSection`), i
numeri (`PoolStats`). `ui/pool/`: la lista (`PoolScreen`), la riga (`PoolLineBar`), gli spazi in basso (`SpaceSwitch`), la
pagina dietro le iniziali (`PoolProfilePage`), quello che la Timeline riceve dalla lista (`PoolBeside`), le
note a destra (`PoolNotesPage`, con il suo `PoolNotesViewModel`). `ui/focus/FocusMode.kt`: Focus. `ui/App.kt` apre il pool per primo.

`LocalPoolLine` dice alle altre pagine che il pool c'è: lì hanno il nome al posto del percorso e non parlano di note né di tag.
