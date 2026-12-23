# Il pool (prototipo)

Una Pallino con meno da imparare: **una lista e una riga**. Vive solo su questo branch, da provare accanto all'app vera;
niente di quanto segue è deciso. Prova insieme i punti 1, 2, 3, 6 e 7 di *Finding things faster* in
[BACKLOG.md](BACKLOG.md).

## Com'è

- **Una pagina sola**, senza titolo: in alto gli spazi e gli hashtag, sotto le task.
- **La lista** ha le task di tutti gli spazi, per tempo: Overdue, Today, Tomorrow, This week, Next week, i mesi, No date;
  Done è in fondo, chiuso. Ogni riga ha la casella nella forma e nel colore del suo spazio. Uno swipe a sinistra fa quello
  scelto nel Profilo; se la lista è lunga, il bordo destro si trascina da oggi ai mesi dopo.
- **La riga in basso** scrive, trova e apre:
  - `Buy candles tomorrow at 18 !! #dinner` è una task, e sopra la riga si legge che cosa sarà e dove andrà;
  - intanto la lista mostra quello che c'è già di simile: task, hashtag e spazi;
  - `#dinner` da solo mostra le sue task; un elenco incollato diventa una task per riga; il microfono fa lo stesso a voce;
  - i chip sopra la riga (giorni, persone, hashtag) aggiungono quello che non si sa come scrivere. Nessun simbolo è
    obbligatorio: le date si scrivono anche `5 gennaio`, `January 5th`, `at 18`.
- **Uno spazio è una pagina sua**: entra da destra, nel suo colore, con chi c'è dentro; Back torna a tutto.
- **Un hashtag è un filtro**: si accende e si spegne con un tocco, sulla lista o nella pagina di uno spazio. Finché è
  acceso, quello che si scrive va sotto di lui.
- **A sinistra della lista** (il dito verso destra, o il tondo con le iniziali) c'è Pallino con il suo umore, le task in
  numeri, quanto è fatto in ogni spazio, e le altre pagine: Timeline, Focus, spazi e persone, Notes, Profilo. In basso
  hanno la riga al posto della barra.
- **`#` richiama un progetto.** Il progetto resta quello di prima (nello spazio, sincronizzato, con le sue note): cambia
  solo come si chiama. Il primo `#` di una task è il suo progetto, creato se manca; gli altri sono tag. Due progetti con lo
  stesso nome in due spazi sono un hashtag solo. `&` continua a funzionare. In uno spazio con già 10 progetti, un `#`
  nuovo resta un tag.
- **Le note** per ora stanno fuori: ci sono tutte, in Notes, e si sincronizzano come prima, ma la lista, i filtri e la
  ricerca della riga parlano solo di task.
- **Dove va una task**: nello spazio scelto sulla riga; se no in quello scritto (`#university`), in quello della persona
  (`@luca`), in quello dell'hashtag; se no in uno solo tuo. Da sola non finisce mai in uno spazio condiviso.
- **Una task aperta** è la stessa riga, da correggere come la si è scritta, con sotto giorno, persona e priorità a un tocco.
  Lo spazio si cambia da Details: spostare una task non è una cosa da fare per sbaglio.
  Il resto è in *Details*, la pagina di prima.

## Che cosa non cambia

Database, backup, file `.pallino` e protocollo di sync sono quelli di Pallino: una task fatta qui è una task normale anche
per il web e per l'app vera. Il parser condiviso (`:core`) non è toccato: il pool ne rilegge il risultato in
`logic/pool/PoolLine.kt`.

## Prima di un eventuale merge

- `applicationId` in `app/build.gradle.kts` e `app_name` in `strings.xml`: qui sono `….pool` e *Pallino pool*, per
  installarla accanto a Pallino. Le notifiche push di Firebase sono registrate per l'altro id. Anche `PACKAGE` in
  `benchmark/` è quello di Pallino.
- Le pagine Home, Tasks, Search e il task in Add ci sono ancora ma non ci si arriva più (Tasks solo da una nota, per le
  sue task): da togliere, o da rimettere.
- `#` sul web e nel parser condiviso; le guide dentro l'app dicono ancora `&progetto`.
- Decidere se le note restano.
- Le statistiche dicono quello che c'è adesso. Per "fatte questa settimana" una task dovrebbe salvare quando è stata
  fatta: è un campo nuovo, anche per il sync.

## Dove sta il codice

`logic/pool/`: che cosa vuol dire una riga (`PoolLine`), che cosa c'è e dove va (`Pool`), i numeri (`PoolStats`). `ui/pool/`: la
lista (`PoolScreen`) e la pagina accanto (`PoolSidePage`).
`ui/App.kt` la apre per prima.
