# Sincronizzazione di note, task e allegati: proposta architetturale

Stato: proposta, 13 novembre 2026. Nulla di quanto descritto dalla sezione 3 in poi è implementato.

Aggiornamento del 14 novembre 2026, ramo `content-sync`: V1, V2 e V3 sono corretti sul server (migrazione `008`,
`epoch` e `409 reset_required`, esito `invalid` per i progetti, `rejected` in `/v1/sync`, `migrate rotate-epochs`),
insieme ai due punti minori del server. L'app non li usa ancora: deve mandare `epoch`, ripartire da zero su
`reset_required` e non rimandare un record `invalid` finché non cambia. La condivisione degli space, che questo
documento lasciava fuori, entra nel progetto: il piano è in [shared-content.md](shared-content.md), che sostituisce
le sezioni 4.2, 6 e 7 e le fasi dalla 1 in poi.

Aggiornamento del 16 novembre 2026: le decisioni della sezione 11 sono prese (elenco in
[IMPLEMENTING.md](../IMPLEMENTING.md)). La 3 è cambiata: sul testo vince l'ultima modifica e il server conserva le
versioni, senza copia in conflitto né `text_conflict`. Il contratto è [API.md](../API.md); questo documento resta come
verifica di ciò che esisteva e motivazione delle scelte.

Questo documento prepara l'estensione della sincronizzazione da space e progetti (fatti) a note, task, immagini
delle note, luoghi e persone, fra **un account e il suo server**: l'app Android oggi, la PWA (`pallino-web`) subito
dopo. Parte da una verifica di quello che esiste, perché il progetto delle note poggia sul motore dei progetti.

Fuori ambito, per scelta: collegare un'app a un secondo server, collegare due server fra loro, la condivisione degli
space ([proposta a parte](shared-spaces.md)) e la cifratura end-to-end. Dove una scelta di oggi le renderebbe più
difficili domani, è detto.

Riferimenti: [contratto API](../API.md), [architettura del backend](../architecture.md), `docs/SYNC.md` e
`docs/MVVM.md` in pallino, `docs/WEB.md` in pallino-web.

## 1. Verifica di quello che esiste

Verificato su `pallino-cloud` `dev` (`aa45254`, uguale a `feature/incremental-sync`) e `pallino` `dev` (`43979dc`).
Il ramo `main` di pallino-cloud contiene solo il commit iniziale: tutto il lavoro è su `dev`.

| Controllo | Esito |
| --- | --- |
| `gofmt -l`, `go mod verify`, `go vet ./...` | puliti |
| `go test -race -count=1 ./...` con PostgreSQL 18 reale | passati (i test di integrazione di `internal/httpapi` girano, non sono saltati) |
| `go build ./cmd/...` | riuscita |
| `:app:testPlayDebugUnitTest` dell'app | 844 test, 0 falliti |
| Server avviato in un container, chiamate dirette a `/v1/sync` e `/v1/spaces/sync` | i due problemi V1 e V2 qui sotto, riprodotti |

Non rifatti: lint Android, build FOSS, prova sull'emulatore, consegna FCM reale (restano quelli di
`docs/SYNC-VERIFICATION.md`).

Il disegno di fondo regge e va tenuto: revisione per account, cursore distinto dall'head, esiti per ogni scrittura
indipendenti dalla pagina, `base_revision` per le modifiche causali con ultima modifica vincente come ripiego,
tombstone, avvisi SSE/FCM senza contenuti, bookkeeping locale scritto nella stessa transazione dei dati. I problemi
trovati sono ai bordi.

### Da correggere prima di aggiungere contenuti

**V1. `/v1/sync` non restituisce mai `spaces.rejected` (difetto, riprodotto).** `syncContent` scarta il risultato
delle due chiamate a `syncSpaces` e scrive `Rejected = []` (`internal/postgres/content.go:127`, `:257`, `:316`). Con lo
stesso ID di space, `/v1/spaces/sync` risponde `"rejected":["…"]`, `/v1/sync` risponde `"rejected":[]` e il progetto
in quello space riceve `invalid_space`.

- Chi lo incontra: un telefono i cui space sono stati sincronizzati con un account e che poi accede a un altro
  account sullo stesso server. `remoteIdsFor` manda ogni space con il proprio ID quando può (`SpaceMerge.kt:40`), e
  quell'ID sul server appartiene al primo account.
- Effetto, letto nel codice del client e non provato sul dispositivo: il passo `Forget` (nuovo ID) non parte mai,
  perché l'app in produzione usa solo `/v1/sync` (`PallinoApp.kt:65`). Lo space resta da inviare per sempre; se
  contiene progetti, `apply` torna `false` (`RoomContentSyncStore.kt:91`) e ogni sync finisce in `Failed`.
- Perché i test non lo vedono: il server finto dell'app (`SpaceServer.kt`) imita `/v1/spaces/sync`, non `/v1/sync`.
- Correzione: unire i `rejected` delle due chiamate nella risposta; un test Go su `/v1/sync` con due account e un
  test dell'app con il motore dei contenuti.

**V2. Nessun recupero quando il client è più avanti del server (lacuna, riprodotta).** `since` o `base_revision`
oltre l'head producono `400 invalid_input` (`content.go:106`, `:110`, `:115`). Succede dopo il ripristino del database
da un backup: ogni telefono che ha sincronizzato dopo quel backup riceve 400 a ogni giro, senza via d'uscita. Peggio,
quando l'head supera di nuovo il cursore del telefono i numeri di revisione vengono riusati per modifiche diverse e il
telefono le salta in silenzio. È il «protocollo di reset» che i documenti rimandano; con le note diventa necessario
(sezione 4.7).

**V3. Un record non valido fa fallire tutta la richiesta.** Un nome fuori dai limiti produce 400 per l'intero giro
(`content.go:109-118`); l'app lo sa e accorcia i nomi degli space per questo (`withRoomForANumber`). Con titoli, testi
e valori liberi di note e task, un solo record bloccherebbe la sincronizzazione di tutto il resto: serve un esito per
record (sezione 5.3).

### Limiti di oggi che le note toccano

- **Dimensioni e tempi.** Corpo massimo 1 MiB (`spaces.go:124`), contesto di 10 s su ogni richiesta (`api.go:93`),
  `ReadTimeout` 10 s e `WriteTimeout` 15 s (`cmd/api/main.go:57`), pagine da 500 record senza tetto in byte. I test di
  prestazione dell'app usano note da 500 KB: due non entrano in una richiesta, e una pagina di 500 note non esce in
  15 s. Nessuna compressione: un corpo gzip torna `400 invalid_json`, le risposte non sono mai compresse.
- **Un solo advisory lock per tutte le scritture di tutti gli account** (`sessions.go:20`). Scelta dichiarata e
  adatta a un'installazione piccola; con richieste da qualche MiB il tempo sotto il lock cresce. Non blocca le note,
  ma va misurato prima dell'hosting a pagamento (voce 15 del backlog).
- **Chiavi primarie globali.** `projects.id` è unico su tutto il server e un ID altrui torna `foreign_id`. Per i
  progetti il client ha una mappa locale→remoto (`project_sync.remote_id`) e può cambiare ID. Per note e task le
  collisioni fra account sono normali, non eccezionali (sezione 4.2).
- **Le task non hanno `updated_at`** in Room; le note sì, dalla versione 8, ed esclude apposta gli spostamenti.
- **`position` non è sincronizzabile così com'è.** Le chiavi d'ordine sono locali e, quando fra due vicine non c'è
  più spazio, vengono riassegnate tutte (`OrderKeys.kt:40`): come campo sincronizzato sarebbe una raffica di N
  modifiche.
- **Applicare con `DataEditor` costa quanto il database, non quanto la pagina.** `editWithSync` carica l'editor, e
  alla prima operazione sulle note legge tutte le righe con tutti i testi (`RoomPersistence.noteRows`). Va bene per
  decine di progetti, non per migliaia di note a ogni avviso SSE.
- **`settleLinks` svuota i collegamenti verso righe assenti** alla fine di ogni transazione
  (`RoomPersistence.kt:281`). Una task applicata prima della sua nota perderebbe il collegamento: l'ordine di arrivo
  conta (sezione 4.4).

### Minori

- Il mittente FCM prende il canale dei cambiamenti dopo il giro di invii (`push/fcm.go:152`): un cambiamento arrivato
  durante gli invii aspetta il tick di 30 s. Letto, non riprodotto.
- Documenti non allineati: `architecture.md` dice «nessuna notifica push in questo rilascio» e poco sotto descrive le
  push; `MVVM.md` in pallino parla di tombstone conservate 90 giorni, il codice non le pota mai.

## 2. Principi che restano

1. **Offline-first.** Il database locale è la copia con cui l'utente lavora; una scrittura locale riuscita non
   significa sincronizzata. Nessuna schermata aspetta la rete.
2. **Niente CRDT, niente registro di tutte le operazioni, niente broker.** Stato per record, revisioni, tombstone.
3. **Il server è l'arbitro, non l'interprete.** Ordina le revisioni, decide i conflitti con regole semplici e
   custodisce l'integrità dei collegamenti. Non conosce Markdown, ricorrenze o abitudini.
4. **Niente va perso in silenzio.** Dove l'ultima modifica vincente butterebbe via del testo, si crea una copia; ciò
   che arriva cancellato da un altro dispositivo finisce nel cestino locale.
5. **Avvisi senza contenuti.** SSE e FCM portano solo la revisione; il cursore resta il recupero autorevole.
6. **Un contratto, due client.** Android e web applicano lo stesso algoritmo sullo stesso JSON.

## 3. Che cosa si sincronizza

| Dato | Sync | Identità sul server | Conflitti | Note |
| --- | --- | --- | --- | --- |
| Space | fatto | UUID globale, con mappa locale→remoto | ultima modifica | invariato |
| Progetti | fatto | UUID globale, alias per nome | causale, poi ultima modifica; unione per nome | invariato, più V1 e V3 |
| Note: testata | fase 2 | `(account, id)` | causale, poi ultima modifica | space, progetto, tipo, fissata, archiviata, tag, data di creazione |
| Note: testo | fase 2 | con la nota | causale, altrimenti **copia in conflitto** | titolo e corpo viaggiano insieme |
| Task | fase 3 | `(account, id)` | causale, poi ultima modifica sul record intero | ricorrenza, abitudine e promemoria opachi |
| Immagini delle note | fase 4 | `(account, sha256)` | nessuno: il contenuto è la chiave | file fuori dal flusso JSON |
| Luoghi | fase 5 | nome normalizzato | ultima modifica | le task li citano per nome |
| Persone degli space | fase 5 | dentro lo space | ultima modifica sulla lista | le task le citano per nome |
| Ordine manuale | no (4.6) | | | resta per dispositivo |
| Cestino, preferenze, orari degli space, bozza di Add, chiavi AI | no | | | restano per dispositivo |
| Colonne derivate (`preview`, conteggi to-do, `note_filter_tags`, `note_attachments`, miniature) | no | | | ricalcolate da ogni client |

Template e bookmark sono note con un altro `type` e arrivano con le note.

## 4. Decisioni

Ogni punto dà la scelta raccomandata e l'alternativa scartata. Quelle da confermare prima di scrivere codice sono
riassunte nella sezione 11.

### 4.1 Un solo endpoint e un solo cursore

`POST /v1/sync` resta l'unico scambio: scritture del client, esiti e modifiche remote nella stessa transazione, per
tutti i tipi. Un cursore per tipo o un endpoint per tipo perderebbero la sola garanzia che conta, cioè che il client
veda uno stato coerente fra tipi che si riferiscono a vicenda (una task e la sua nota). `users.revision` resta il
contatore unico; ogni riga e ogni tombstone ha la sua revisione.

### 4.2 Note e task sono identificate da `(account, id)`

Sul server la chiave primaria delle nuove tabelle è `(owner_id, id)`; sul client l'ID remoto **è** l'ID locale e
non serve una colonna `remote_id`.

Perché non la chiave globale dei progetti: gli stessi ID in account diversi sono previsti dall'app. Il restore di un
backup conserva gli ID scritti nel file; l'import conserva quelli delle note quando sono liberi; le note della demo
hanno ID fissi (`demo/pallino-demo.json`); un telefono che cambia account ripresenta gli stessi ID. Con la chiave
globale il secondo utente che importa la demo riceverebbe `foreign_id` su ogni nota, e il client dovrebbe tenere una
mappa locale→remoto per migliaia di righe e tradurre ogni collegamento (task→nota, task→padre) a ogni invio. Con
`(owner_id, id)` `foreign_id` non esiste più per note e task.

Sul filo un ID è un UUID canonico in minuscolo. In locale non è garantito: gli ID sono «whatever an import kept»
(`Ids.kt`), e le task della demo nel file hanno ID `"1"`, `"2"`…, che un restore conserva (sul web anche la demo è
un restore). Un ID debole come identità di sync farebbe fondere record che non c'entrano. Prima del primo invio il
client dà quindi un UUID nuovo, una volta sola, a ogni nota o task il cui ID non lo è, aggiornando i collegamenti;
è la regola che `remoteIdsFor` applica già agli space.

Space e progetti restano come sono: lì la mappa serve davvero (unione per nome, space vuoti che si uniscono). I
riferimenti a space e progetto dentro note e task viaggiano con l'ID **remoto**, tradotto al confine con le due mappe
piccole che esistono già.

Costo futuro: con la condivisione, i contenuti di uno space condiviso apparterranno allo spazio di nomi del suo
owner; spostare una nota da uno space proprio a uno altrui sarà una creazione nell'altro spazio di nomi, dove l'ID
può essere già preso. È l'unico punto in cui servirà cambiare ID, ed è lontano.

### 4.3 Busta tipizzata, contenuto opaco

Il server legge solo quello che gli serve per ordinare, autorizzare e tenere integri i collegamenti: ID, space,
progetto, nota, task padre, istanti, revisioni. Tutto il resto di una task (titolo, date, priorità, ricorrenza,
abitudine, promemoria…) e la testata di una nota viaggiano in un oggetto JSON `data` che il server valida solo per
dimensione e forma, conserva e restituisce identico.

- **Perché.** Il backend è pensato per essere ospitato anche da altri: app e server avranno versioni diverse. Con
  colonne tipizzate ogni nuovo campo dell'app richiede una migrazione del server, e `DisallowUnknownFields` fa
  rifiutare l'intera sincronizzazione a un server più vecchio. Con `data` l'app evolve senza toccare il server.
- **Versioni diverse dei client.** `data` porta `schema` (intero). Un client conserva il `data` ricevuto così com'è
  (colonna `raw` nel bookkeeping) e all'invio vi sovrascrive solo i campi che conosce: quello che non capisce torna
  indietro intatto. I lettori sono tolleranti come quelli dei backup (`HabitCodec.read`, `NoteType.of`).
- **Fonte della forma.** Lo schema di `data` vive in questo repository come documento e come fixture JSON
  (sezione 9), non in struct Go.
- **Alternativa scartata:** colonne per ogni campo. Darebbe validazione e interrogazioni lato server, che oggi nessuna
  funzione usa; se un giorno il backend creerà task (verbali di riunione), leggerà `data` con lo stesso schema.
- **Cifratura futura:** un `data` opaco è già la forma che servirebbe; resterebbero in chiaro solo i collegamenti.

I progetti restano tipizzati: il server ne usa il nome per l'unione.

### 4.4 Il server manda i genitori prima dei figli

Oggi le pagine sono ordinate per revisione. Con più tipi non basta: una task con revisione 5 può riferirsi a una
nota la cui ultima modifica ha revisione 900, tre pagine dopo, e il client la applicherebbe senza la nota.

Scelta: **un giro di pull è ordinato per tipo, poi per revisione**. Ordine: progetti, note, task senza padre,
sottotask, eliminazioni. Gli space arrivano già come istantanea in ogni risposta.

- La richiesta porta `since` (l'ultima revisione applicata per intero) e, dalla seconda pagina, il `page` ricevuto.
- La prima risposta fissa `until`, l'head in quel momento. Ogni pagina contiene lo stato **attuale** delle righe con
  revisione maggiore di `since`, anche oltre `until`.
- A giro concluso (`more = false`) il cursore diventa `until`. Durante il giro il client non salva alcun cursore;
  può salvare `page` per riprendere dopo un'interruzione, altrimenti ricomincia da `since`.
- Nulla va perso: una riga modificata durante il giro ha una revisione oltre `until` e torna al giro successivo; una
  riga già consegnata e poi modificata viene consegnata due volte. Applicare è idempotente (si ignora ciò che non
  supera la `base_revision` locale).
- Resta un solo caso di figlio senza genitore: entrambi creati durante il giro, il genitore dopo che il suo tipo era
  già passato. Regola del client: riferimento sconosciuto e revisione del record oltre `until` → il record si salta,
  arriverà al giro successivo dopo il genitore. Riferimento sconosciuto con revisione entro `until` non può accadere
  (4.5); se accade, il collegamento si svuota e si registra.

Con una sola pagina `next_since` vale `until`, come oggi. Cambia solo il caso a più pagine.

Alternative scartate: scaricare tutte le pagine in una tabella di appoggio e applicarle alla fine (complessità in
ogni client, niente avanzamento visibile al primo collegamento); conservare sul client i riferimenti irrisolti
(regole sottili all'invio, facili da sbagliare).

### 4.5 Il server custodisce i collegamenti

Nella stessa transazione, con una nuova revisione per ogni riga toccata e senza cambiarne `updated_at`:

| Evento | Effetto sul server | Regola dell'app che rispecchia |
| --- | --- | --- |
| Space eliminato | tombstone per i suoi progetti, note e task; ciò che la stessa richiesta sposta altrove non segue la cascata | `deleteSpace`, regola già in uso per i progetti |
| Progetto eliminato | note e task restano nello space con `project_id` vuoto | `deleteProject` |
| Progetto spostato in un altro space | le sue note e task lo seguono | `takeProject` |
| Nota eliminata | `note_id` vuoto sulle sue task | chiave esterna `SET NULL` |
| Task eliminata | `parent_id` vuoto sulle sue sottotask | chiave esterna `SET NULL`, «subtasks stay as they are» |
| Scrittura con riferimento a un bersaglio assente o eliminato | il collegamento è salvato vuoto; l'esito restituisce il record com'è stato salvato | |
| Nota o task con un progetto di un altro space | il collegamento al progetto è salvato vuoto | `fit`: chi cambia space lascia il progetto |
| Sottotask il cui padre ha a sua volta un padre | `parent_id` salvato vuoto | `MAX_TASK_LEVELS` |

Il client che elimina applica già le proprie regole e manda le righe che ne escono cambiate; il server non si fida
perché un altro dispositivo, non in linea, può aver collegato qualcosa a ciò che nel frattempo è sparito. Il client
manda le scritture in ordine di dipendenza (progetti, note, task padre, sottotask), anche fra richieste successive.

### 4.6 Conflitti

**Regola generale (testata delle note, task).** Quella dei progetti: `base_revision` uguale alla revisione corrente
accetta la modifica; altrimenti vince l'istante strettamente successivo, con gli istanti futuri limitati
all'orologio del server; a parità resta il server. Un invio ripetuto con gli stessi dati non avanza la revisione.

**Testo delle note.** Titolo e corpo formano una parte con revisione propria (`text_revision`) e un'impronta
SHA-256.

- Il client manda `text` solo se è cambiato qui, con la sua `base_revision`. Fissare, archiviare o spostare una nota
  da 500 KB non la ricarica, e non entra in conflitto con chi ne sta scrivendo il testo altrove.
- Base uguale a `text_revision` → accettato. Impronta uguale → `settled` (è un invio ripetuto). Altrimenti
  `text_conflict`: il server tiene il suo testo e lo restituisce nell'esito.
- Su `text_conflict` il client, in una transazione, crea una nota nuova con il testo locale (stesso space, progetto
  e tag, titolo con «(conflict copy)»), poi dà all'originale il testo del server. La copia è una nota qualsiasi e si
  sincronizza. Se l'utente ha scritto ancora mentre la risposta viaggiava, non si applica nulla: il giro successivo
  ripete il confronto con il testo più recente.
- Nota eliminata da una parte e modificata dall'altra: decide l'istante, come per ogni record. Se vince
  l'eliminazione, la nota locale va nel cestino con il suo testo.
- Nel pull il testo è incluso solo quando `text_revision` supera `since`.

È la risposta alla voce «da decidere» dei due backlog. Alternativa scartata: fondere i testi sul server (richiede un
antenato comune e porta la logica del Markdown nel backend).

**Task.** Ultima modifica vincente sul record intero. Il punto debole noto resta: un dispositivo completa
un'occorrenza non in linea, un altro modifica il titolo dopo e sincronizza per primo; il completamento, più vecchio
e con base superata, perde, e con lui l'avanzamento dell'abitudine. È raro, visibile e rimediabile a mano. Dividere
la task in gruppi di campi o trattare il completamento come operazione sono evoluzioni possibili, da decidere con
dati d'uso.

**Ordine manuale.** Non si sincronizza in questa fase: ogni dispositivo tiene il suo, e i record nuovi che arrivano
entrano dove l'app mette quelli appena creati. Per sincronizzarlo servirebbe sostituire `position` (intero, con
riassegnazione globale) con una chiave frazionaria testuale che non richiede mai di riscrivere le vicine.

### 4.7 Epoca e reset

Ogni account ha una `sync_epoch` (UUID casuale). Il client la manda a ogni richiesta dopo la prima e la conserva
con il cursore.

- Epoca diversa, oppure `since` o una `base_revision` oltre l'head → `409 reset_required` con la nuova epoca, al
  posto del 400 di oggi (V2).
- Reset sul client: nessun dato locale si tocca. Cursore a zero, `base_revision` a zero su tutte le righe, poi il
  normale primo collegamento (5.5). Le righe locali che il server non ha tornano su: dopo un ripristino del server
  non si può distinguere «eliminata» da «persa con il backup», e ricaricare è l'errore reversibile.
- Dopo il ripristino di un backup l'operatore ruota le epoche con un comando nuovo, da aggiungere a `cmd/migrate` e
  alla procedura di ripristino: il server da solo non può sapere di essere stato riportato indietro.

**Tombstone.** Restano conservate. Due misure le rendono sostenibili senza potarle: con `since = 0` il pull non le
manda (un client senza cursore non ha nulla da eliminare; ciò che ha in locale passa dalla scrittura, che conosce la
tombstone), e una tombstone pesa poche decine di byte. La potatura con soglia (`since` più vecchio della soglia →
reset in cui le righe già sincronizzate e assenti sul server vanno nel cestino) è rimandata alla fase 6 e usa lo
stesso `reset_required`.

### 4.8 Limiti, lotti e trasporto

Proposti, da allineare ai limiti dell'app e annunciati in `GET /v1/capabilities` perché il client li rispetti prima
di inviare:

| Limite | Valore proposto |
| --- | --- |
| Corpo di `/v1/sync` | 4 MiB |
| Scritture per richiesta | 200, e un tetto in byte: il client chiude il lotto prima di superarlo; un record grande viaggia da solo |
| Pagina di pull | 500 record e circa 2 MiB di contenuto, almeno un record |
| Testo di una nota | 1 MiB (UTF-8), titolo 500 caratteri |
| `data` di una task / testata di una nota | 16 KiB / 4 KiB |
| Tempi di `/v1/sync` e degli allegati | scadenze proprie della route (lettura e scrittura a 60 s), non i 10 s comuni |

Un record fuori limite riceve l'esito `invalid` e non ferma gli altri (V3). Compressione gzip di richieste (con
tetto sulla dimensione decompressa) e risposte: utile con il Markdown, non necessaria per partire; fase 6.

Lock: la decodifica e la validazione di forma restano fuori dalla transazione, come oggi. Passare dal lock unico a
uno per account (preso anche da login, refresh, logout e cambio password di quell'account, così una scrittura in
corso continua a non sfuggire a una revoca) è la prima mossa quando le misure lo chiederanno.

## 5. Contratto

### 5.1 Richiesta

I campi di oggi restano; i nuovi sono aggiuntivi. `deleted` guadagna `kind`, che assente vale `project`.

```json
{
  "since": 120,
  "epoch": "6f0c…",
  "page": null,
  "spaces": [], "deleted_spaces": [],
  "projects": [],
  "notes": [{
    "id": "uuid", "space_id": "uuid-remoto", "project_id": null,
    "updated_at": "2026-11-13T10:00:00.000Z", "base_revision": 97,
    "data": {"schema": 1, "type": "note", "pinned": false, "archived": false, "tags": ["idee"],
             "created_at": "2026-10-01T08:00:00Z"},
    "text": {"title": "Tesi", "body": "# Tesi\n…", "updated_at": "2026-11-13T10:00:00.000Z", "base_revision": 97,
             "blobs": [{"file": "<sha256>.webp", "w": 1200, "h": 800, "bytes": 183402}]}
  }],
  "tasks": [{
    "id": "uuid", "space_id": "uuid-remoto", "project_id": null, "note_id": "uuid", "parent_id": null,
    "updated_at": "2026-11-13T10:01:00.000Z", "base_revision": 0,
    "data": {"schema": 1, "title": "Scrivere il capitolo 2", "desc": "", "due": "2026-11-14", "time": "5:00 PM",
             "deadline": null, "deadlineTime": "", "prio": 2, "durationMinutes": 90, "tags": [], "who": "me",
             "location": "", "done": false, "started": false, "reminders": ["before 30"],
             "recurrence": null, "habit": {"total": 0, "streak": 0, "best": 0}, "source": ""}
  }],
  "deleted": [{"kind": "task", "id": "uuid", "deleted_at": "2026-11-13T10:02:00Z", "base_revision": 88}]
}
```

`text` è assente quando il testo non è cambiato. I nomi dentro `data` seguono quelli del backup (`Backup.taskJson`,
`noteJson`), con le date in ISO-8601 al posto dei giorni dall'epoca: un solo vocabolario per file e rete.

### 5.2 Risposta

```json
{
  "epoch": "6f0c…", "revision": 131, "until": 128, "more": true, "page": "opaco", "next_since": 120,
  "spaces": {"revision": 131, "spaces": [], "deleted": [], "rejected": []},
  "projects": [],
  "notes": [{"id": "uuid", "space_id": "…", "project_id": null, "updated_at": "…", "revision": 125,
             "data": {}, "text_revision": 101}],
  "tasks": [],
  "deleted": [{"kind": "note", "id": "uuid", "deleted_at": "…", "revision": 127}],
  "outcomes": [{"kind": "note", "id": "uuid", "code": "text_conflict",
                "note": {"id": "uuid", "revision": 125, "text_revision": 119, "text": {"title": "…", "body": "…"}}}]
}
```

- Un record di nota porta `text` solo se `text_revision` supera `since`, o in un esito che lo richiede.
- `page` è opaco per il client; contiene `until`, il tipo in corso e l'ultima revisione consegnata di quel tipo. Non
  è un segreto: seleziona solo righe di chi chiama.
- `next_since` vale `since` finché `more` è vero e `until` alla fine.

### 5.3 Esiti

Ogni scrittura ha un esito, con il record com'è sul server dopo la richiesta.

| Codice | Significato | Che cosa fa il client |
| --- | --- | --- |
| `settled` | accettata, oppure ha perso contro uno stato più recente | prende il record restituito, se non ha cambiato la riga dopo l'invio |
| `text_conflict` | il testo era cambiato da entrambe le parti | copia in conflitto (4.6) |
| `invalid` | il record supera un limite o non ha la forma attesa; `reason` dice quale | segna la riga come non sincronizzabile e la mostra; non la rimanda finché non cambia |
| `invalid_space` | lo space non è dell'account o non esiste più | come oggi per i progetti |
| `joined`, `name_taken`, `foreign_id` | solo progetti | invariato |

Un esito `settled` può riportare collegamenti svuotati dal server (4.5) e `missing_blobs`, l'elenco delle immagini
citate dal testo che il server non ha (7).

### 5.4 Ordine nella transazione

1. Creazioni e modifiche degli space.
2. Eliminazioni dei progetti (liberano i nomi), poi progetti.
3. Note, poi task senza padre, poi sottotask.
4. Eliminazioni di note e task.
5. Eliminazioni degli space, con la cascata.
6. Lettura della pagina di pull e dell'istantanea degli space dalla stessa transazione.

Le eliminazioni dopo le scritture permettono a ciò che la richiesta sposta di uscire prima dal genitore che sta
sparendo, come già per i progetti di uno space eliminato.

### 5.5 Primo collegamento e unione

Come oggi il pull finisce prima del push. Si unisce **per ID**, mai per contenuto: due telefoni con le stesse task
create a mano separatamente le avranno doppie, ed è voluto (un'unione per somiglianza sbaglierebbe peggio).

- ID solo locale → sale come nuovo. ID solo remoto → scende.
- ID da entrambe le parti: durante il pull la riga locale mai sincronizzata non viene sovrascritta; al push decide il
  server con la regola generale, e per il testo con l'impronta (uguale: nulla; diverso: copia in conflitto).
- Le righe senza `updated_at` (task di oggi, note anteriori a Room 8) valgono come di età ignota: vince il server,
  come per gli space; il testo resta protetto dalla copia.

### 5.6 Capacità

`GET /v1/capabilities` aggiunge `sync`: versione del protocollo, tipi accettati, limiti, presenza degli allegati.
Il client vecchio ignora le chiavi nuove (`ignoreUnknownKeys`); il client nuovo contro un server vecchio manda solo
ciò che il server annuncia e continua a sincronizzare space e progetti.

## 6. Schema del server

Bozza per `008`; i dettagli si fissano scrivendo i test.

```sql
ALTER TABLE users ADD COLUMN sync_epoch uuid NOT NULL DEFAULT gen_random_uuid();
ALTER TABLE content_tombstones DROP CONSTRAINT content_tombstones_kind_check;
ALTER TABLE content_tombstones ADD CONSTRAINT content_tombstones_kind_check CHECK (kind IN ('project','note','task'));
-- la chiave delle tombstone diventa (owner_id, kind, id): note e task non sono uniche fra account

CREATE TABLE notes (
 owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 id uuid NOT NULL,
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 project_id uuid,
 updated_at timestamptz NOT NULL,
 revision bigint NOT NULL CHECK (revision > 0),      -- posizione nel flusso: testata o testo, l'ultima
 data jsonb NOT NULL,
 title text NOT NULL,
 body text NOT NULL,
 text_updated_at timestamptz NOT NULL,
 text_revision bigint NOT NULL,
 text_hash bytea NOT NULL CHECK (octet_length(text_hash) = 32),
 blobs jsonb NOT NULL DEFAULT '[]',
 PRIMARY KEY (owner_id, id)
);
CREATE INDEX notes_changes ON notes(owner_id, revision);
CREATE INDEX notes_project ON notes(owner_id, project_id) WHERE project_id IS NOT NULL;

CREATE TABLE tasks (
 owner_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 id uuid NOT NULL,
 space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
 project_id uuid, note_id uuid, parent_id uuid,
 updated_at timestamptz NOT NULL,
 revision bigint NOT NULL CHECK (revision > 0),
 data jsonb NOT NULL,
 PRIMARY KEY (owner_id, id)
);
CREATE INDEX tasks_changes ON tasks(owner_id, revision);
CREATE INDEX tasks_note ON tasks(owner_id, note_id) WHERE note_id IS NOT NULL;
CREATE INDEX tasks_parent ON tasks(owner_id, parent_id) WHERE parent_id IS NOT NULL;
CREATE INDEX tasks_project ON tasks(owner_id, project_id) WHERE project_id IS NOT NULL;
```

- I collegamenti non sono chiavi esterne con `SET NULL`: quella regola non darebbe una nuova revisione alle righe
  toccate, e gli altri dispositivi non lo saprebbero. Li mantiene il codice (4.5), nella stessa transazione, con un
  test per ogni riga della tabella.
- `ON DELETE CASCADE` da space e utente resta la rete di sicurezza per l'eliminazione dell'account; l'eliminazione di
  uno space scrive prima le tombstone, come oggi.
- Il corpo sta nella stessa tabella: PostgreSQL sposta da solo i testi lunghi fuori riga, e le letture che non
  nominano `body` non lo pagano. La query di pull lo seleziona solo quando serve.
- `Store.Ready` e l'eliminazione dell'account vanno estesi alle nuove tabelle, con il loro test.

## 7. Immagini delle note

Le immagini sono già file nominati dal loro SHA-256 (`img/<hash>.<ext>`): la forma ideale, perché caricare due volte
è innocuo e il contenuto non cambia mai.

- `PUT /v1/blobs/{sha256}`: corpo binario; il server verifica impronta, dimensione e tipo (webp, png, jpeg, gif) e
  risponde `204` anche se c'era già. `GET` e `HEAD` sullo stesso percorso. Sempre con Bearer, nello spazio di nomi
  dell'account: niente deduplicazione fra account, che rivelerebbe chi possiede un file.
- Limite per file da allineare all'app (riduce a 2048 px di lato; l'import ne accetta fino a 30 MiB) e quota per
  account, che servirà all'hosting a pagamento.
- Conservazione: un'interfaccia `BlobStore` con una prima implementazione su directory (un volume; il container resta
  in sola lettura) e i metadati in PostgreSQL. Un archivio compatibile S3 dietro la stessa interfaccia quando servirà.
  Alternativa scartata per ora: `bytea` nel database, più semplice da salvare ma letto per intero in memoria.
- Il testo di una nota dichiara le sue immagini in `text.blobs` con dimensioni in pixel e byte: il server non legge il
  Markdown, e chi riceve può riservare lo spazio prima di scaricare, come fa già `attachments`.
- Ordine: il client carica le immagini prima della nota che le cita, quando può. Se manca qualcosa il server accetta
  la nota e risponde `missing_blobs`; chi riceve una nota con un'immagine assente mostra il segnaposto e riprova.
  Caricamenti e scaricamenti hanno un worker proprio, fuori dal giro di sync.
- Pulizia: un file non citato da nessuna nota viva da più dei giorni del cestino, con margine, viene rimosso. Una nota
  ripristinata dal cestino dopo quel termine ricarica le sue immagini, se il dispositivo le ha ancora.

Fra la fase 2 e la fase 4 un secondo dispositivo vede il segnaposto al posto delle immagini.

## 8. Client

### 8.1 Android

**Room 12.** `tasks.updated_at` (testo ISO, nullo per le task di prima), un UUID nuovo per le note e le task il cui
ID non lo è (4.2) e due tabelle di bookkeeping sul modello di `project_sync`, senza `remote_id`:

| Tabella | Colonne |
| --- | --- |
| `note_sync` | `note_id`, `base_revision`, `updated_at`, `text_base_revision`, `text_updated_at`, `deleted_at`, `pending`, `text_pending`, `raw`, `error` |
| `task_sync` | `task_id`, `base_revision`, `updated_at`, `deleted_at`, `pending`, `raw`, `error` |

La riga di bookkeeping sopravvive alla riga dei dati (è la tombstone locale). `raw` è l'ultimo `data` ricevuto (4.3);
`error` l'ultimo `invalid`.

**Segnare le modifiche.** Nello stesso punto e nella stessa transazione in cui oggi si segnano space e progetti:
`RoomPersistence.saveNotes` e `saveTasks` hanno già il confronto riga per riga. Tre attenzioni:

- `RoomStore.updateNote`, il percorso mirato che non passa dall'editor, deve segnare anch'esso.
- Uno spostamento nella lista e il ricalcolo delle colonne derivate non segnano nulla.
- *Erase all data* e il restore svuotano il bookkeeping invece di mandare eliminazioni, come per gli space; il cambio
  di account lo azzera in `forAccount`.

Un test per ogni percorso di scrittura (editor, import, restore, cestino, importatore legacy) che verifichi il segno.

**Applicare.** Il costo deve dipendere dalla pagina, non dal database: un percorso a righe sui DAO, con le regole
condivise (`data/NoteRules.kt`, `noteDerived`), che non carichi l'editor intero. Le eliminazioni possono continuare a
passare da `DataEditor` per avere le voci di cestino, perché sono rare. Ordine dentro una transazione: space vivi,
progetti, note, task padre, sottotask, eliminazioni degli space (una sola voce di cestino con ciò che contengono,
chiudendo la voce del backlog sulle voci multiple), poi le eliminazioni singole rimaste, infine cursore e
bookkeeping. Le scritture dell'applicazione non devono segnare nulla come da inviare.

**Motore.** `CloudContentSyncRepository` resta uno, con il suo `Mutex` e il controllo dell'account: prepara un lotto
in ordine di dipendenza entro i limiti, invia, applica esiti e pagina in una transazione, ripete finché ci sono
pagine o righe da inviare. La protezione delle modifiche in viaggio confronta gli istanti segnati all'invio, non i
modelli interi.

**Quando.** I trigger di `KeepInSync` restano. Una differenza: due secondi dopo una modifica vanno bene per un nome,
non per un testo che si sta scrivendo. Il testo di una nota parte quando si lascia l'editor o l'app va in secondo
piano, e comunque dopo una pausa lunga; WorkManager copre il resto.

### 8.2 Web

Stesso contratto e stesso algoritmo sul SQLite in OPFS, con SSE nella scheda leader (fase 3 di `docs/WEB.md`).
`pallino-web` ha oggi lo schema Room 7; gli servono le stesse tabelle di bookkeeping. Il confronto dell'impronta del
testo e la costruzione di `data` devono dare gli stessi byte dei due client: è il motivo delle fixture qui sotto.

## 9. Verifica

- **Server:** un test di integrazione su PostgreSQL per ogni regola delle sezioni 4.5, 4.6 e 4.7, e per la
  paginazione con scritture concorrenti durante un giro.
- **Fixture di contratto** in questo repository (`testdata/sync/`): coppie richiesta/risposta registrate dal server
  vero, lette dai test Go, dal server finto dell'app e dai test del web. V1 è nato da un server finto rimasto
  indietro rispetto a quello vero.
- **Motore dell'app contro il server vero:** pochi test del motore Kotlin che parlano con un pallino-cloud avviato
  dalla CI, saltati senza `TEST_CLOUD_URL`, come i test Go senza `TEST_DATABASE_URL`.
- **Convergenza:** due client simulati che applicano operazioni casuali e sincronizzano in ordine casuale devono
  finire con gli stessi dati, senza testi persi (al più copie in conflitto).
- **Dispositivo:** le prove di `docs/SYNC.md` estese a note e task (`scripts/device.py`, `second_device.py`,
  `scripts/smoke.py`), più: nota da 500 KB, 10.000 task al primo collegamento, modalità aereo durante un giro a più
  pagine.

## 10. Fasi

Ogni fase è consegnabile da sola e lascia app e server compatibili con la precedente.

0. **Correzioni.** V1 (`rejected`), V3 (esito `invalid` per record, a partire dai progetti), documenti allineati.
1. **Protocollo.** Epoca e `reset_required` (V2), giro ordinato con `until` e `page`, `kind` nelle eliminazioni,
   `capabilities.sync`, limiti e scadenze per route, fixture di contratto. Nessun contenuto nuovo: space e progetti
   girano sul protocollo nuovo.
2. **Note.** Tabella, regole di integrità, testo con copia in conflitto; Room 12, segni, percorso a righe.
3. **Task.** Tabella e collegamenti; `task_sync`; promemoria che seguono da soli (`watchReminders`).
4. **Immagini.** `BlobStore`, route, worker, pulizia, quota.
5. **Luoghi e persone.** Luoghi come lista per account con chiave il nome normalizzato; persone come lista dentro il
   record dello space.
6. **Scala.** Potatura delle tombstone, gzip, lock per account: quando le misure lo chiedono.

Il web può entrare dopo la fase 1 per space e progetti, e seguire le altre.

## 11. Da confermare

| # | Decisione | Raccomandazione |
| --- | --- | --- |
| 1 | Contenuto opaco (`data`) o colonne tipizzate sul server | opaco (4.3) |
| 2 | Chiave `(account, id)` per note e task | sì (4.2) |
| 3 | Testo cambiato da due parti | copia in conflitto, mai ultima modifica vincente (4.6) |
| 4 | Task: record intero o gruppi di campi | record intero in questa fase (4.6) |
| 5 | Ordine manuale | non sincronizzato in questa fase (4.6) |
| 6 | Dove stanno le immagini | directory dietro `BlobStore`, S3 dopo (7) |
| 7 | Valori dei limiti | quelli di 4.8, dopo averli confrontati con l'app |
| 8 | Ordine delle fasi 2–4 | note, task, immagini, come nei backlog |
