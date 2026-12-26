# Pallino Cloud nell'app: piano

Stato: piano del 17 novembre 2026, approvato lo stesso giorno con le decisioni della sezione 8. Fatte tutte le fasi,
dalla 0 alla 5 (sezione 5, «Fatta» sotto ciascuna), provate contro pallino-cloud `dev` (`defba79`), che dal 17
novembre ha anche task e immagini. Ciò che resta è elencato sotto ciascuna fase.

Fonti: pallino-cloud `dev` (`46778d3`, 17 novembre 2026), che contiene `content-sync` e lo scheletro di
`ccr-d03d9617-hbge8x`: `docs/API.md` (il contratto), `docs/DATA.md` (il contenuto di note e task),
`docs/IMPLEMENTING.md` (fasi e decisioni prese), `docs/proposals/content-sync.md` e `shared-content.md`
(motivazioni). Questo documento dice che cosa l'app deve fare, in che ordine, e come farlo senza appesantirla; non
ripete il contratto.

**Aggiornamento del 17 novembre.** Il server ha scritto le fasi 1, 2 e 3: `POST /v1/sync` parla il protocollo 2 per
space, progetti e note; inviti, membri e versioni rispondono. Restano le task (fase 4) e le immagini (fase 5). Su
PostgreSQL 16 `gofmt`, `go vet` e `go test -race` passano. L'app di oggi è stata provata contro questo server: la
sezione 4bis dice che cosa reggeva, che cosa no e che cosa è stato corretto.

## 1. Che cosa c'è di nuovo sul server

| Novità | Sul server | Che cosa chiede all'app | Fase |
| --- | --- | --- | --- |
| `epoch` e `409 reset_required` | **fatto** | mandare `epoch`, ripartire da zero senza toccare i dati | 0 |
| Esito `invalid` per record (con `reason`) | **fatto** | non rimandare il record finché non cambia, e mostrarlo | 0 |
| `spaces.rejected` anche in `/v1/sync` | **fatto** | nulla: l'app lo gestisce già (`SpaceSyncStep.Forget`) | — |
| Protocollo 2: giro a tappe con `until` e `page`, `kind` nelle eliminazioni, un contatore di revisioni per il server | **fatto** (fase 1) | motore a giri, cursore salvato solo a giro concluso, applicazione idempotente. `page` e `kind`: fatto (4bis) | 1 |
| `capabilities.sync`: protocollo 2, `kinds` `project` e `note`, limiti, `sharing` e `versions` veri, `blobs` falso | **fatto** (fase 1) | leggere e rispettare prima di inviare; nascondere ciò che il server non ha | 0–1 |
| Space condivisi: inviti a link, membri, ruoli `owner`/`member`, space spariti con `reason` | **fatto** (fase 2) | inviti con link e QR, membri, «esci» al posto di «elimina», niente eliminazioni rimandate | 2 |
| Note (liste, bookmark e template compresi): busta, `data` opaco, testo con revisione propria | **fatto** (fase 3) | bookkeeping, UUID, testo inviato solo se cambiato, `id_taken`, `text_required` | 3 |
| Versioni del testo: vince l'ultima modifica, il server conserva ciò che perde | **fatto** (fase 3) | elenco e ripristino a richiesta; nessuna copia in conflitto | 3 |
| Task: un record intero, `who` come membership | **fatto** (fase 4) | bookkeeping, `tasks.updated_at`, traduzione di `me`: fatto | 4 |
| Immagini nello space, nominate dal loro SHA-256 | **fatto** (fase 5) | caricare prima della nota, scaricare a richiesta, segnaposto: fatto | 5 |

Fino a `defba79` task e immagini erano uno scheletro (`501 not_implemented`, `tasks` rifiutato con `400` finché
`sync.kinds` non nomina `task`): l'app manda task solo se `kinds` nomina `task`, e muove immagini solo con
`sync.blobs`, quindi resta compatibile anche con un server di prima. Senza `BLOB_DIR` il server ha `blobs` falso.

Scelte del server fatte scrivendo le fasi, che l'app deve conoscere (IMPLEMENTING.md, sotto ogni fase):

- uno space eliminato lo riporta in vita con una copia più recente solo chi ne era l'owner; per un ex membro il suo
  ID torna in `rejected`;
- un membro che manda una modifica o l'eliminazione di uno space non suo è ignorato, senza `rejected`;
- un'eliminazione arriva anche a chi era membro dello space quando è stato eliminato (le tombstone del contenuto);
  `space_id` di un'eliminazione è `null` per quelle di prima della migrazione `009`;
- un ID noto solo dalla tombstone di uno space di cui non si è più membri è di un altro: `id_taken` (note) o
  `foreign_id` (progetti);
- un progetto unito a un omonimo risponde `joined` a ogni nuovo invio.

Rimandati dal server, quindi anche qui: luoghi, persone senza account, ordine manuale, potatura delle tombstone, gzip.

## 2. Come non appesantire l'app

Sono vincoli, non auspici: ogni fase si chiude solo se li rispetta (sezione 7).

1. **Il telefono è la copia con cui si lavora.** Ogni schermata legge e scrive Room; nessuna aspetta la rete, e una
   scrittura riuscita non significa sincronizzata. Il sync è sempre fuori dal thread principale, uno alla volta.
2. **Prima si chiede, poi si scarica.** Un controllo costa una richiesta piccola e nessuna scrittura
   (`ContentSyncRepository.check`); solo un sync dovuto scarica, e solo ciò che è dopo il cursore. Il testo di una
   nota viaggia solo quando è cambiato; le versioni si chiedono quando qualcuno le apre; le immagini quando una nota
   le mostra.
3. **Il costo dipende dalla pagina, non dal database.** Oggi applicare una risposta carica l'editor intero
   (`RoomStore.editWithSync`), e alla prima domanda sulle note legge tutti i testi: va bene per decine di progetti,
   non per migliaia di note. Note e task si applicano con un percorso a righe sui DAO.
4. **Chi non ha novità non scrive.** Una risposta che non porta nulla non apre transazioni di scrittura: Room non
   invalida nulla, nessun `Flow` riemette, nessuna schermata ricompone, i promemoria non vengono ricalcolati.
5. **Il server dice che cosa sa fare.** L'app manda solo i tipi in `capabilities.sync.kinds` e rispetta i limiti
   prima di inviare; contro un server più vecchio continua a sincronizzare space e progetti.
6. **Un'interfaccia davanti a ogni parte di Pallino Cloud** (sezione 4): i DTO restano in `remote`, Room in `local`,
   il motore e i ViewModel vedono solo contratti e modelli.
7. **Niente dipendenze nuove**: `HttpURLConnection`, kotlinx.serialization, WorkManager, come oggi.

## 3. Fatto con questa consegna: il controllo periodico

`KeepInSync` (`logic/sync`) decide quando; `SyncScheduler` è il contratto, `WorkSyncScheduler` (`background`) lo
realizza con WorkManager.

- **Ogni 30 minuti** (`KeepInSync.PERIOD`) da quando si accede fino a quando si esce, con l'app chiusa e dopo il
  riavvio del telefono. Aspetta una rete e una batteria non scarica; Android sceglie il momento nell'ultimo terzo
  di ogni periodo e in Doze può rimandarlo. Nessuna garanzia al minuto.
- **Resta attivo anche con le push.** Prima una push registrata lo spegneva: una push che non arriva (telefono in
  Doze, token scaduto, FCM non configurato sul server) lasciava il telefono fermo fino alla riapertura. Ora il
  controllo periodico è la base, e SSE e push sono solo più veloci: è ciò che dice API.md («nulla in questo contratto
  dipende dagli avvisi»).
- **Che cosa fa** (`KeepInSync.once`, lo stesso per il controllo periodico, per una push e per l'app che torna in
  primo piano):
  1. se qui c'è qualcosa da inviare, o il telefono non è mai stato allineato a questo account, il sync è dovuto:
     nessuna domanda al server;
  2. altrimenti chiede all'account la sua revisione con `POST /v1/sync` e il solo `since` (`SyncApi.head`): il
     server non unisce nulla e, se la revisione è quella del cursore, non restituisce nulla;
  3. revisione uguale al cursore: fine. Una richiesta, due letture di `meta`, nessuna scrittura;
  4. revisione diversa: il sync normale, che scarica ciò che è dopo il cursore.
- Un controllo che non riesce a chiedere (niente rete) accoda il lavoro una tantum, che WorkManager riprova con
  attesa crescente al ritorno della rete.
- **Aprire l'app costa meno**: prima ogni ritorno in primo piano faceva un sync intero, cioè diverse transazioni e
  la lettura degli space con il loro contenuto; ora fa il controllo.
- Gli altri momenti restano: circa 2 secondi dopo una modifica locale (e subito in coda a WorkManager), all'accesso,
  a ogni evento SSE con una revisione più avanti mentre l'app è sullo schermo.

Limite noto: `POST /v1/sync` è una scrittura per il server (prende il lock comune) anche quando chiede soltanto; e
quando la revisione è diversa la risposta alla domanda porta già la prima pagina, che oggi si scarta (poche centinaia
di byte con i soli progetti). Due rimedi nella sezione 8, punto 1.

## 4. Interfacce davanti a Pallino Cloud

### Fatto con questa consegna

Prima il motore riceveva sei classi concrete e il coordinatore faceva un cast. Ora ogni parte è conosciuta per la sua
interfaccia, e le implementazioni si creano una volta sola in `PallinoApp`.

| Contratto | Implementazione | Chi lo usa |
| --- | --- | --- |
| `CloudSession` (`data/account/remote`): chi è connesso, chiamate con un token valido | `VaultCloudSession` | motore, eventi, registrazione push |
| `MutableCloudSession`: inizio e fine della sessione | `VaultCloudSession` | `CloudAccountRepository` |
| `CloudApi`: route dell'account | `HttpCloudApi` | sessione, `CloudAccountRepository` |
| `SpacesApi`, `SpaceEvents` (`data/spaces/remote`) | `HttpSpacesApi`, `SseSpaceEvents` | motori |
| `SyncApi` (`data/sync/remote`): `sync` e `head` | `HttpSyncApi` | motore |
| `SpaceSyncStore` (`data/spaces`), `ContentSyncStore` (`data/sync`) | `RoomSpaceSyncStore`, `RoomContentSyncStore` | motori |
| `ContentSyncRepository` (`data/sync`), ora con `check()` | `CloudContentSyncRepository` | `KeepInSync`, senza più cast |
| `SyncScheduler`, ora con `periodic(every)` | `WorkSyncScheduler` | `KeepInSync`, servizio FCM |

Già interfacce: `AccountRepository`, `SpaceSyncRepository`, `PushRegistrar`, `SessionVault`, `HttpTransport`,
`EventStream`.

I modelli di uno scambio (`SyncRequest`, `SyncDelta`, `RemoteProject`…) stanno in `data/sync/SyncExchange.kt` e non
sono più i DTO: lo store Room non importa più tipi di `remote`. I DTO (`SyncDtos.kt`) li conosce solo `HttpSyncApi`.

### Da aggiungere, ciascuno nella sua fase

| Contratto | Implementazione | Fase |
| --- | --- | --- |
| `CapabilitiesRepository` (`data/capabilities`): che cosa sa fare il server, letto una volta per server e sessione e tenuto in memoria | `CloudCapabilitiesRepository` su `CapabilitiesApi` | 0 |
| `DevicesApi` (`data/push/remote`): `PUT`/`DELETE /v1/devices/me`; `FcmPushRegistrar` smette di usare `CloudHttp` e di rileggere le capacità a ogni sync | `HttpDevicesApi` | 0 |
| `SyncApi` del protocollo 2, dietro la stessa interfaccia: il motore riceve giri, non JSON | `HttpSyncApi` che sceglie da `capabilities.sync.protocol` | 1 |
| `SharingRepository` (`data/sharing`): membri, inviti, uscire; `observeMembers(space)` dall'istantanea salvata | `CloudSharingRepository` su `SharingApi`, `RoomMemberStore` | 2 |
| `NoteSyncStore`, `TaskSyncStore` (`data/sync`): bookkeeping e percorso a righe. **Fatto diversamente**: note e task passano da `ContentSyncStore`, nella transazione di progetti e cursore | `RoomContentSyncStore` con `NoteRowsWriter`, `TaskSyncRows` e `TaskRowsWriter` | 3, 4 |
| `NoteVersionRepository` (`data/notes`): elenco, una versione, ripristino | `CloudNoteVersionRepository` su `VersionsApi` | 3 |
| `BlobRepository` (`data/blobs`): stato di un'immagine, richiesta di scaricarla. **Fatto** | `CloudBlobRepository` su `BlobApi` (`HttpBlobApi`), `BlobStore` (`RoomBlobStore`) e i file locali | 5 |
| `BlobScheduler` (`data/blobs`): caricamenti e scaricamenti fuori dal giro. **Fatto** | `WorkBlobScheduler` con `BlobWorker`; `KeepPicturesInStep` (`logic/sync`) gli passa ciò che aspetta | 5 |

Regole: un contratto pubblico solo se lo usa `ui` o `logic`; altrimenti `internal` al modulo dati. Ogni contratto
nuovo ha il suo finto nei test e, per i repository, il test di contratto astratto (`docs/MVVM.md`). `ArchitectureTest`
guadagna un controllo: nessun file fuori da `data/**/remote` importa un `*Dto`.

## 4bis. L'app di oggi contro il server del 17 novembre

`CloudServerSyncTest` (`android/app/src/test/.../data/sync`) porta il motore dell'app, con l'adattatore HTTP vero e Room in
memoria, contro un pallino-cloud avviato a parte: `TEST_CLOUD_URL=http://127.0.0.1:8080` con registrazione aperta.
Senza la variabile i test sono saltati, come quelli Go senza `TEST_DATABASE_URL`. Ogni test crea i suoi account;
un giro intero fa circa 16 accessi, sotto il limite di 20 al minuto per IP del server.

| Scenario | Prima | Ora |
| --- | --- | --- |
| Progetto creato su un telefono, arriva all'altro; il controllo senza novità è una richiesta `{"since":N}` | regge | regge |
| Primo collegamento con più di 500 record (una pagina) | **falliva**: l'app non rimandava `page`, il server ripartiva dalla prima pagina, e dopo 100 richieste il sync finiva in `Failed` | il motore rimanda il `page` con lo stesso `since` finché `more`; senza `page` (protocollo 1) non lo manda, perché quel server rifiuta i campi che non conosce |
| 520 note scritte da un altro client (il web) e una eliminata | reggeva per caso: l'eliminazione di una nota passava come quella di un progetto, senza trovarlo | le eliminazioni con `kind` diverso da `project` sono ignorate; i progetti restano come sono |
| Uno space di un altro account accettato con un invito: space e progetti arrivano | regge | regge |
| Il membro rinomina lo space condiviso | regge: il server lo ignora e il telefono riprende il nome dell'owner | come prima; nella fase 2 il membro non potrà modificarlo |
| Due «Personal», quello del membro con l'ID più basso | **ciclo senza fine**: l'app dava il numero allo space dell'owner, il server ignorava, il telefono rimandava a ogni giro. Con l'app aperta un sync ogni 2 secondi circa, e il controllo periodico non trovava mai «niente di nuovo» | uno space altrui tiene il nome e il numero va a uno proprio (`twinNames`); un nome che solo il telefono usa per uno space altrui non si segna da inviare. `RemoteSpace.owned` viene da `role` |
| L'owner rimuove il membro | il telefono del membro rimanda lo space nella stessa richiesta, il server lo rifiuta (`rejected`) e l'app ne fa una **copia privata** con un ID nuovo, ricreandola sull'account del membro con i progetti | invariato: nessun dato perso, nessun ciclo. È la decisione 2 della sezione 8, presa finora per caso |

## 5. Le fasi dell'app

Ogni fase è consegnabile da sola, lascia l'app compatibile con il server della fase precedente e si chiude con
`scripts/check.sh`, la prova sul Pixel_10 e il suo record in `docs/MVVM.md`.

### Fase 0 — ciò che il server fa già

**Fatta** (`7df1af3`): epoch e reset, esito `invalid` con la riga in Profilo, `CapabilitiesRepository` e
`DevicesApi`, letture di `meta` senza caricare l'editor. Provata con una rotazione vera delle epoche.

Il server è già così dal 14 novembre; l'app di oggi no. Nessuna migrazione Room: bastano due chiavi in `meta`.

- **`epoch`**: `SyncDelta.epoch`, salvato con il cursore (`sync_epoch`) nella stessa transazione, rimandato a ogni
  richiesta e nel controllo.
- **`reset_required`**: `CloudHttp` oggi legge un 409 come `Rejected`; serve un errore proprio
  (`CloudError.ResetRequired(epoch)`). Il motore azzera cursore, `sync_initialized` e la `base_revision` di ogni
  riga di bookkeeping, conserva il nuovo `epoch` e ripete il primo collegamento. I dati non si toccano. Senza questo,
  dopo un ripristino del database del server ogni sync fallisce per sempre.
- **`invalid`**: oggi l'esito non è riconosciuto, il progetto resta da inviare e ogni sync lo rimanda fino al tetto
  di 100 richieste. Va segnato (`project_sync.error`, una colonna: Room 12 se serve la riga, altrimenti `meta`) e
  tolto dai pendenti finché non cambia; in Profilo → Pallino Cloud una riga dice che cosa non è sincronizzabile.
- **`CapabilitiesRepository`** e `DevicesApi` (sezione 4): oggi ogni sync riuscito rifà `GET /v1/capabilities`.
- **Server finto dei test**: `ContentSyncRepositoryTest` e `SpaceServer` rispondono con `epoch`, `rejected`,
  `invalid` come il server vero (il difetto V1 è nato da un finto rimasto indietro).

Finita quando: un test porta il motore attraverso un reset senza perdere dati; un progetto con un nome non valido
non blocca gli altri e non viene rimandato.

### Fase 1 — protocollo 2

**Fatta** (`8091b24`): un sync senza niente da inviare è una richiesta `{"since","epoch"}`; senza novità non tocca
gli store (lo prova `CloudServerSyncTest` contando le chiamate attraverso le interfacce), con novità la risposta è la
prima pagina del giro. Solo gli space cambiati partono. Poi fatti anche `kind` nell'invio delle eliminazioni (`note`
dalla fase 3, `task` dalla 4) e la scadenza di 60 s del client per `/v1/sync` e per le immagini (fase 5: un
`CloudHttp` a parte in `PallinoApp`, `UrlConnectionByteTransport`). Resta `sync_page` per riprendere un giro
interrotto: oggi un giro interrotto ricomincia dalla prima pagina, che è corretto, solo più lento.

Nessun contenuto nuovo: space e progetti sul protocollo nuovo, che il server parla dal 17 novembre. Già fatto: `page`
rimandato durante un giro e le eliminazioni filtrate per `kind` (4bis).

- **Giro a tappe**: `since` fisso per tutto il giro, `page` opaco rimandato finché `more`, cursore = `until` salvato
  solo a giro concluso e solo insieme ai dati. `sync_page` in `meta` permette di riprendere un giro interrotto.
- **Applicare è idempotente**: si ignora ciò che non supera la revisione già nota; un record con un riferimento
  sconosciuto e revisione oltre `until` si salta.
- `kind` nelle eliminazioni; limiti letti dalle capacità (200 scritture, 4 MiB: il lotto si chiude prima di
  superarli, un record grande viaggia da solo); scadenza di 60 secondi per `/v1/sync` (oggi 15).
- **Il controllo diventa la prima richiesta del giro**: quando nulla è da inviare la richiesta porta solo `since` ed
  `epoch`, e se c'è qualcosa la sua pagina si applica invece di essere scartata. Con il protocollo 2 l'istantanea
  degli space non dipende da ciò che si manda, quindi non serve più mandare tutti gli space a ogni giro.
- `HttpSyncApi` sceglie il protocollo da `capabilities.sync.protocol`; senza `sync` resta il protocollo 1.
- Il server finto dei test (`ContentSyncRepositoryTest`, `SpaceServer`) passa al protocollo 2, così i test veloci
  provano ciò che `CloudServerSyncTest` prova contro il server vero.

Finita quando: i test di oggi passano sul protocollo 2 e sul protocollo 1; un giro interrotto a metà (modalità aereo)
riprende senza duplicare né saltare.

### Fase 2 — condivisione

**Fatta** (`a485184`), con queste differenze da quanto scritto sotto: i membri sono una colonna JSON di `space_sync`
(`SpaceMembersCodec`), non una tabella, perché si leggono e scrivono interi; il nome dell'owner nello space diventa
quello del profilo al primo invito (altrimenti gli altri vedono lo username generato); eliminare uno space altrui è
rifiutato anche nel livello dati. Restano fuori:

- **App Link verificato**: da Android 12 il link dell'invito apre l'app solo se il server serve
  `/.well-known/assetlinks.json` con l'impronta della firma dell'app (lavoro del backend, voce «Passkey / Digital
  Asset Links» del suo backlog). Finché manca: Profilo → Join a shared space, incollando il link, oppure «Apri link
  supportati» nelle impostazioni Android di Pallino.
- **QR che apre l'app** (fatto): il QR non porta più `PUBLIC_URL/invite#<segreto>` ma `pallino://invite#<segreto>`
  (`logic/sharing/InvitationLink`), con un intent filter suo: la fotocamera apre Pallino su Join invece del browser, e
  il link si ricompone sul server dell'account di chi lo inquadra. Per ora si dà per scontato che i due account siano
  sullo stesso server; se un giorno potranno essere su server diversi, il QR dovrà portare anche il server.
- **Pagina `/invite` sul server**: il *link* mandato in un messaggio apre ancora il browser su `PUBLIC_URL/invite`
  finché l'App Link non è verificato, e oggi il server non serve quella pagina. Una pagina minima che dica «apri con
  Pallino» (o la PWA) va fatta nel backend o in pallino-web.
- Elenco e revoca degli inviti in attesa, rinomina di sé nello space dopo l'ingresso: le route ci sono, l'interfaccia no.

Con i soli progetti è già provabile da due account.

- **Dati** (Room 12): `space_sync` guadagna `role`, `membership_id`, `owner`; tabella `space_members` (`space_id`,
  `member_id`, `name`, `role`), riscritta dall'istantanea solo quando cambia.
- **Space che spariscono**: `reason` `deleted`, `removed` o `left` non è un'eliminazione da rimandare. Proposta per
  la decisione lasciata al client: space e contenuto nel cestino locale (un'unica voce), da cui si può ripristinare
  come space privato con ID nuovi. Oggi l'app lo ricrea subito come copia privata sull'account (4bis). In ogni caso
  il motore deve smettere di mandare uno space di cui non si è owner: non serve, il server lo ignora, e dopo
  un'uscita è ciò che produce la copia.
- **Ruoli**: un membro vede «Leave space» al posto di «Delete», e non modifica nome, colore e prompt (il server
  ignorerebbe la scrittura senza errore: l'app non deve nemmeno segnarla come pendente).
- **Inviti**: `SharingRepository.invite(space)` → link e QR (il QR è il link; va generato in locale, senza
  dipendenze: da decidere se disegnarlo a mano o rimandarlo); elenco e revoca per l'owner; anteprima e conferma per
  chi accetta. Il link `PUBLIC_URL/invite#<segreto>` si apre con un intent filter sul dominio del server della
  build; per i server propri, incollando il link in Profilo.
- **Membri**: elenco, cambio del proprio nome, rimozione (owner). Tutto a richiesta, quando si apre la pagina.
- **Persone**: per assegnare una task, le persone di uno space sono i suoi membri più i nomi liberi.
- UI: `ui/sharing` (`SpaceMembersViewModel`, `InviteViewModel`), mostrata solo con `capabilities.sync.sharing`.

Finita quando: due account sull'emulatore e su `scripts/second_device.py` condividono uno space, un progetto creato
da uno arriva all'altro, il membro esce e lo space finisce nel suo cestino.

### Fase 3 — note e versioni

**Fatta** (`ebf4f1e`, versioni nel commit dopo), con queste differenze da quanto scritto sotto:

- Room 13, non 12: `note_sync` come descritta, senza `text_updated_at` di quiete a parte; il testo resta fermo 15 s
  dopo l'ultima scrittura (`TEXT_QUIET`) e il worker riprova finché qualcosa aspetta.
- **Applicare è a righe** (`NoteRowsWriter`): legge e scrive solo le note della pagina, con le regole condivise
  (`fitNote`, colonne derivate). Quando nella stessa transazione l'editor ha già letto le note (un progetto spostato di
  space), passa da lui in un solo salvataggio (`DataEditor.takeNotes`), perché non salverebbe sopra ciò che ha letto
  prima. Le eliminazioni passano dall'editor per avere la voce di cestino: sono rare.
- La prima volta che l'app sincronizza le note il cursore riparte da zero (`ContentSyncStore.startKinds`), per
  portare quelle che gli altri telefoni avevano già mandato mentre questo le saltava.
- `saved_version` negli esiti non è ancora mostrato: il testo perso è nella cronologia, che si apre da *History* nel
  menu della nota.
- Immagini: fino alla fase 5 un secondo dispositivo vede il segnaposto.

- **Room** (12 o 13; su `dev` l'app è a Room 11 e le note hanno già `updated_at`): `note_sync` (`note_id`,
  `base_revision`, `updated_at`, `text_base_revision`, `text_base` (Room 18), `text_updated_at`, `deleted_at`, `pending`, `text_pending`,
  `raw`, `error`), senza `remote_id`: l'ID remoto è l'ID locale. La riga sopravvive alla nota: è la tombstone locale.
- **UUID**: prima del primo invio, una volta, ogni nota il cui ID non è un UUID ne riceve uno, con i collegamenti
  aggiornati (le task della demo hanno ID `"1"`, `"2"`…). Stessa operazione su `id_taken`.
- **Segnare**: nella stessa transazione dei dati, in `RoomPersistence.saveNotes` e in `RoomStore.updateNote` (il
  percorso mirato). Spostare una nota nell'elenco e ricalcolare le colonne derivate non segnano nulla. `text_pending`
  solo se titolo o corpo sono cambiati: fissare una nota da 500 KB non la rimanda.
- **Inviare il testo al momento giusto**: non 2 secondi dopo ogni tasto. Il testo parte quando si lascia l'editor,
  quando l'app va in secondo piano, o dopo una pausa lunga; WorkManager copre il resto.
- **Applicare a righe**: `NoteSyncStore.apply(page)` scrive le sole righe della pagina con le regole condivise
  (`data/NoteRules.kt`, colonne derivate), in una transazione per pagina, senza caricare l'editor. Le eliminazioni
  passano ancora da `DataEditor` per avere la voce di cestino: sono rare.
- **`data`**: `raw` conserva ciò che è arrivato; all'invio si sovrascrivono solo i campi noti (DATA.md). Un
  `NoteDataCodec` in `data/sync` con fixture condivise con il server e il web.
- **Esiti**: `settled` (prendere il record se la riga non è cambiata dopo l'invio; se porta `text`, il testo del
  server ha vinto), `text_required` (rimandare con il testo), `id_taken`, `invalid` (come nella fase 0).
- **Versioni**: `NoteVersionRepository`, una pagina «History» nella nota che chiede l'elenco quando si apre, mostra
  una versione e la ripristina. Nulla in Room, nulla nel giro. Quando un esito porta `saved_version`, un avviso dice
  che il testo scritto qui è nella cronologia.
- **Immagini**: fino alla fase 5 un secondo dispositivo vede il segnaposto.

Finita quando: 10.000 note al primo collegamento non bloccano l'interfaccia; una nota da 500 KB fissata non rimanda
il testo; due telefoni che scrivono lo stesso testo ne conservano uno e trovano l'altro nelle versioni.

### Fase 4 — task

**Fatta** (`9780913`), provata contro pallino-cloud `dev` (`defba79`) da `CloudServerSyncTest` e contro il server
finto dei test (`ContentServer`, `TaskSyncTest`), con queste differenze da quanto scritto sotto:

- Room 14: `task_sync` come `note_sync` senza il testo, più `who` (come è stato letto qui il `who` ricevuto);
  `tasks.updated_at`, nullo per le task di prima, che la prima volta partono con l'istante zero (vince il server).
  Segna `RoomPersistence.saveTasks` nella stessa transazione (`TaskSyncMarks`); spostare una task nell'elenco non
  segna nulla, perché l'ordine resta sul telefono.
- Nessun `TaskSyncStore` a parte (come per le note): `ContentSyncStore.prepareTasks`, `tasksPending` e `apply` con le
  task inviate, nella transazione di progetti, note e cursore. Le regole sono in `TaskSyncRows` (`data/sync/local`);
  una pagina si scrive a righe (`TaskRowsWriter`, con `fitTask` condivisa con `DataEditor`), o con l'editor
  (`DataEditor.takeTasks`) quando nella stessa transazione ha già letto le task. Eliminate sull'account: nel cestino,
  una voce per task (`DataEditor.trashTasks`).
- **Ordine di invio**: le task partono solo quando tutte le note pronte sono nella stessa richiesta. Una task che punta
  a una nota o a un padre che l'account non ha ancora ma avrà (`PendingTask.waitsForNote`, `waitsForParent`) parte con
  essi o dopo: mandata prima, il server salverebbe vuoto il collegamento e il suo esito lo svuoterebbe anche qui. Così
  una task estratta da una nota il cui testo riposa ancora aspetta la nota. Le eliminazioni degli space aspettano che
  note e task siano partite. Un esito che svuota un collegamento a qualcosa che l'account non ha (una nota rifiutata)
  lo lascia qui.
- **`who`** (`SpaceWho`): `me` ↔ la propria `membership_id`, il nome di un membro ↔ la sua membership, un nome libero
  resta com'è. Chi esce resta nella colonna `members` come `left`, con l'ultimo nome. Una membership mai vista qui si
  mostra come nessuno e, finché qui nessuno cambia `who`, torna all'account com'era arrivata (anche dopo che il
  membro ha cambiato nome). `me` aspetta di conoscere la membership dello space.
- I membri di uno space condiviso diventano persone dello space (la voce «Persone» della fase 2), per assegnare loro
  le task.
- In arrivo: un record la cui nota o il cui padre non è qui e la cui revisione è oltre `until` si salta (arriva al giro
  dopo); un padre che ha a sua volta un padre si lascia (due livelli). Ricorrenza e abitudine viaggiano come oggetti
  con i campi del backup (`TaskDataCodec`), i giorni in ISO.
- Corretto anche: un esito `invalid_space` di una nota (o di una task) fermava la pagina come se un progetto aspettasse
  il suo space; ora gli esiti dei progetti sono soltanto quelli con `kind` `project`.
- Misure: 1200 task al primo collegamento contro il server vero, 450 contro quello finto (richieste da 200 al
  massimo); 10.000 sul Pixel_10 non provate (nessun emulatore in questa sessione). Una pagina è una transazione, quindi
  i promemoria si ricalcolano una volta per pagina.

- **Room**: `tasks.updated_at` (nullo per le task di prima: età ignota, vince il server), `task_sync` come
  `note_sync` senza la parte del testo.
- **Ordine di invio**: progetti, note, task senza padre, sottotask, anche fra richieste successive.
- **`who`**: in locale resta `me`; all'invio diventa la propria `membership_id` di quello space, alla ricezione
  torna `me`. Una membership sconosciuta si mostra con l'ultimo nome noto.
- **Promemoria**: seguono da soli (`watchReminders` osserva le task), ma una pagina di 500 task deve far
  ricalcolare il prossimo allarme una volta, non 500: una transazione per pagina.
- Ricorrenza e abitudine viaggiano opache, nel vocabolario dei backup; l'ordine manuale resta sul telefono.

Finita quando: 10.000 task al primo collegamento; una task completata offline arriva; un sottotask il cui padre è
stato eliminato altrove resta senza padre.

### Fase 5 — immagini

**Fatta** (`a4700ba`), provata contro pallino-cloud `dev` (`defba79`, con `BLOB_DIR`) e contro i server finti dei test
(`ContentServer`, `BlobServer`, `PictureSyncTest`), con queste differenze da quanto scritto sotto:

- Room 15: `blob_sync`, per immagine e space (le immagini sono dello space): `held` (lo space ce l'ha), `remote`
  (dell'account, non ancora qui, con le dimensioni dichiarate dalla nota) o `refused` (413, 415: non si riprova).
  Un'immagine qui senza riga per lo space della sua nota è da caricare.
- **Caricare**: appena un'immagine aspetta (aggiunta a una nota, o in un `missing_blobs`), `KeepPicturesInStep` la
  passa a `WorkBlobScheduler`, che la carica con rete; di solito prima che il testo della nota abbia finito di
  riposare, quindi prima della nota. `missing_blobs` arriva su qualsiasi esito di nota (anche solo intestazione, o
  spostamento) e rimette in coda quelle immagini per lo space della nota.
- **Dichiarare**: il testo di una nota dichiara sempre le sue immagini in `text.blobs` (fino a `note_blobs`), anche a
  un server senza immagini, che le accetta: senza dichiarazione il server rimuoverebbe dopo 45 giorni le immagini che
  nessuna nota dichiara. Una volta per account, con un server che tiene immagini, i testi mandati prima che l'app le
  dichiarasse ripartono (`ContentSyncStore.declarePictures`).
- **Scaricare a richiesta**: una nota arrivata mostra subito lo spazio dell'immagine con le dimensioni dichiarate (4:3
  se non dichiarate); aprirla chiede le immagini che mancano (`BlobRepository.request`), che arrivano in background e
  compaiono da sole. Una che l'account non ha ancora (404) si richiede alcune volte, sempre più tardi, poi quando la
  nota si riapre. Niente `If-None-Match`: un'immagine si scarica solo quando qui non c'è, e il nome è il suo hash.
- **In anticipo**: Profilo → Pallino Cloud → *Pictures in advance*, solo su rete non a consumo (Wi-Fi), con un
  lavoro a parte; scelta del telefono, in `meta`, non nei backup.
- Senza `capabilities.sync.blobs` niente si carica né si scarica, e le note si sincronizzano come prima.
- Resta: le miniature delle schede di una nota arrivata compaiono solo dopo che l'immagine è stata scaricata.

- **Caricare**: `WorkBlobScheduler`, un worker proprio fuori dal giro, con rete; prima della nota che le cita quando
  può. `missing_blobs` in un esito rimette in coda le immagini mancanti.
- **Scaricare a richiesta**: una nota ricevuta mostra subito il segnaposto con le dimensioni di `text.blobs` (nessun
  salto di impaginazione); l'immagine si scarica quando la nota la mostra, con `If-None-Match` e la cache dei file
  locali. Opzione in Profilo: scaricare in anticipo solo su rete non a consumo.
- Rispetto dei limiti (10 MiB per file, quota dello space) prima di inviare; `413` e `415` segnano l'immagine come
  non caricabile, senza riprovare.
- Solo con `capabilities.sync.blobs`.

Finita quando: una nota con immagini creata su un telefono si vede sull'altro; in modalità aereo il segnaposto
resta e l'immagine arriva al ritorno della rete.

## 6. Il sync, da qui in poi

```text
modifica locale ─▶ Room (riga + segno nella stessa transazione) ─▶ interfaccia aggiornata, subito
                         │
                         ├─ 2 s dopo, con l'app aperta ───────────────┐
                         └─ in coda a WorkManager, se l'app si chiude ┤
accesso ─────────────────────────────────────────────────────────────┤
evento SSE con revisione più avanti (app sullo schermo) ──────────────┼─▶ sync: invia, riceve dal cursore, applica
ogni 30 minuti · app in primo piano · push ─▶ controllo ─ dovuto? ────┘
                                                  └─ no: fine (una richiesta, nessuna scrittura)
```

- Un solo motore (`CloudContentSyncRepository`) e un solo `Mutex`: un controllo che aspetta un sync in corso trova
  poi il cursore aggiornato e non fa nulla.
- Con note e task la finestra di 2 secondi vale per i record piccoli; il testo segue la regola della fase 3.
- L'intervallo è una costante (`KeepInSync.PERIOD`). Un'impostazione in Profilo (30 minuti, 1 ora, mai in
  background) è facile da aggiungere perché passa già da `SyncScheduler.periodic(every)`: da fare solo se richiesta.

## 7. Misure che ogni fase deve rispettare

| Che cosa | Soglia | Come si prova |
| --- | --- | --- |
| Controllo senza novità | 1 richiesta, 0 scritture in Room | test del motore (c'è già per i progetti) |
| Apertura dell'app senza novità | nessuna transazione di scrittura, nessuna ricomposizione dovuta al sync | test del coordinatore; sul dispositivo, `Flow` di Room che non riemettono |
| Applicare una pagina | tempo proporzionale alla pagina con 10.000 note in Room | test di prestazione come quelli del parser |
| Primo collegamento con 10.000 task | interfaccia utilizzabile durante, una ricomposizione per pagina | Pixel_10 |
| Nota da 500 KB fissata o spostata | il testo non viaggia | test del motore |
| Sync in background | nessun lavoro sul thread principale, nessun wake lock oltre WorkManager | StrictMode in debug |

## 8. Decisioni

Prese il 17 novembre 2026.

1. **Nessuna route nuova per la revisione**: il controllo è la prima richiesta del giro (fase 1, fatto). Se le misure
   del lock comune lo chiederanno, `GET /v1/sync/head` senza lock resta la via, da far entrare prima in API.md.
2. **Un membro rimosso, o che esce, perde l'accesso** a task e note dello space. Sul telefono: lo space e ciò che di
   esso è sull'account spariscono senza cestino e nulla torna su. Ciò che esiste solo sul telefono (oggi task e note,
   che l'account non tiene ancora) va nel suo cestino, perché nessun altro ce l'ha: `AGENTS.md` non permette di
   cancellare dati senza una copia recuperabile. Con le fasi 3 e 4 anche note e task saranno sull'account, e
   spariranno senza cestino come i progetti.
3. **QR degli inviti fatto in casa**, senza dipendenze (`logic/sharing/QrCode`, fatto).
4. Intervallo del controllo come impostazione: non ora (sezione 6).
5. **Ramo**: `dev` dell'app è unito in questo ramo (Room 11 → 12).

Prese con le fasi 4 e 5:

6. **`who` di una membership sconosciuta**: si mostra come nessuno e torna all'account com'era finché qui nessuno la
   cambia (`task_sync.who`); chi esce da uno space resta fra i membri salvati come `left`, per il suo ultimo nome.
7. **I membri di uno space condiviso sono persone dello space**, aggiunte dall'istantanea: per assegnare loro task.
8. **Un collegamento a qualcosa che l'account non ha ancora aspetta**: la task parte con la nota o il padre, o dopo.
9. **Le immagini si dichiarano sempre** nel testo (`text.blobs`), anche a un server senza immagini; caricamenti e
   scaricamenti solo con `sync.blobs`.
10. **Scaricare in anticipo** è una scelta del telefono (Profilo), solo su Wi-Fi; altrimenti a richiesta.

## 9. Verifica

- Test: `ContentSyncRepositoryTest` (motore con adattatore HTTP vero e Room in memoria), `ProjectSyncTest` (store),
  `KeepInSyncTest` e `KeepSpacesInSyncTest` (tempo virtuale), `ArchitectureTest`. Fasi 4 e 5: `TaskSyncTest` e
  `PictureSyncTest`, due telefoni contro `ContentServer` e `BlobServer` (server del protocollo 2 nei test, con task e
  immagini), `TaskSyncMarksTest`, `TaskDataCodecTest`, `KeepPicturesInStepTest`, le migrazioni 14 e 15.
- Fixture di contratto di pallino-cloud (`testdata/sync/`) lette dal server finto dell'app, quando esisteranno
  (dopo le fasi 3 e 4 del server).
- `CloudServerSyncTest`: il motore contro un pallino-cloud vero, saltato senza `TEST_CLOUD_URL` (4bis). Da far
  girare in CI accanto ai test Go, con lo stesso PostgreSQL. Il 17 novembre, contro `defba79` con `BLOB_DIR` e
  `TEST_CLOUD_ROTATE_EPOCHS`: 26 su 26, compresi i 4 delle task e quello delle immagini.
- Dispositivo: Pixel_10 con `scripts/device.py` e `scripts/second_device.py`, come in `docs/SYNC.md`.
