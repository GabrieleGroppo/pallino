# Architettura del backend

Pallino Cloud è il server con cui le app Pallino (Android oggi, web e desktop poi) tengono allineati i dati di un
account fra i suoi dispositivi e, negli space condivisi, fra più account dello stesso server. Ogni app lavora sul
proprio database locale, che è una vista di quello del server per un utente: il server ordina i cambiamenti, decide
i conflitti e custodisce l'integrità dei collegamenti.

Questo documento dice **quale file Go ha quale responsabilità**. Il contratto HTTP è in [API.md](API.md), la forma
dei contenuti in [DATA.md](DATA.md), i test in [TESTS.md](TESTS.md), l'ordine in cui scrivere ciò che manca in
[IMPLEMENTING.md](IMPLEMENTING.md).

**Stato.** Account, sessioni, space e sincronizzazione dei progetti sul protocollo 2 (fase 1: un contatore per il
server, giro ordinato con `until` e `page`), space condivisi (fase 2: inviti, membri, ruoli), note e versioni (fase 3),
task (fase 4) e immagini (fase 5) sono implementati e provati: le cinque fasi di IMPLEMENTING.md sono scritte. Dopo
di esse sono arrivate le chiavi API, per i programmi che agiscono per un account (sezione 12). Nelle
tabelle qui sotto la colonna «Stato» dice `fatto`, con ciò che una fase ha deciso dove lo scheletro taceva.

## 1. Scelte di fondo

- HTTP con `net/http`, SQL esplicito con `database/sql` e `pgx`, password Argon2id. Nessun ORM, framework HTTP,
  broker di messaggi o CRDT. Le dipendenze dirette restano `pgx/v5` e `golang.org/x/crypto`.
- **Il contenuto appartiene allo space.** Progetti, note, task e immagini stanno in uno space; chi ha una membership
  li vede e li modifica. L'autorizzazione è una sola domanda: l'account è membro di questo space?
- **Offline-first.** Una scrittura locale riuscita non significa sincronizzata; una modifica altrui si vede dopo una
  sincronizzazione, non in tempo reale. SSE e FCM sono avvisi senza contenuti: il cursore resta il recupero
  autorevole, e il server funziona con entrambi spenti.
- **Il server è l'arbitro, non l'interprete.** Di note e task la sincronizzazione legge solo la busta (ID, space,
  collegamenti, istanti, revisioni); il resto è un JSON `data` che conserva e restituisce. Non conosce Markdown.
  L'eccezione sono le [chiavi API](#12-chiavi-api): lì il server agisce per l'account come un client, e legge e
  scrive i campi di DATA.md, ricorrenze e abitudini comprese, con le regole dell'app.
- **Vince l'ultima modifica, e niente va perso.** Una sola regola di conflitto per ogni tipo (`cloud.Decide`); il
  testo di una nota che perde o viene sostituito resta come versione.
- **Un contratto, più client.** Android, web e desktop applicano lo stesso algoritmo sullo stesso JSON.

## 2. I tre livelli

```text
cmd/api ─────────────▶ internal/httpapi ──▶ internal/cloud ◀── internal/postgres
 (avvio e cablaggio)    (contratto HTTP)     (dominio)          (PostgreSQL)
        │                      │                                      ▲
        │                      └── interfacce in store.go ────────────┘  implementate da *postgres.Store
        ├──▶ internal/blob   (file delle immagini)
        ├──▶ internal/push   (FCM, facoltativo)
        ├──▶ internal/recovery ──▶ internal/mail   (link di una password dimenticata, facoltativo: SMTP_HOST)
        └──▶ internal/webapp (l'app web, facoltativa: WEB_DIR)
```

| Package | Che cosa sa | Che cosa non sa |
| --- | --- | --- |
| `internal/cloud` | Che cosa sono space, membro, progetto, nota, task; che cosa chiede e risponde una sincronizzazione; le regole che non hanno bisogno del database | JSON, HTTP, SQL |
| `internal/httpapi` | Route, DTO, validazione di protocollo, codici di stato, limiti di frequenza | SQL, regole di conflitto |
| `internal/postgres` | Tabelle, transazioni, lock, autorizzazione nel confine della transazione, revisioni, avvisi | JSON del contratto, HTTP |
| `internal/blob` | Tenere file nominati dal loro SHA-256 | Space, membri, quote |
| `internal/auth` | Password, token, regole di username e profilo | Tutto il resto |
| `internal/push` | Mandare avvisi FCM dopo un commit | Contenuti |
| `internal/recovery` | Il link di chi ha dimenticato la password: farlo, scrivere il messaggio, riprovare | SMTP, HTTP, SQL |
| `internal/mail` | Consegnare un messaggio a un server SMTP | Account, che cosa dice il messaggio |
| `internal/webapp` | Servire la build di Pallino Web (`web/`) e smistare fra app e API | API, account, contenuti |

Regole di dipendenza, che il compilatore fa già rispettare e che vanno mantenute:

- `cloud` non importa nessun altro package del progetto.
- `httpapi` importa `cloud`, `auth`, `blob` (solo l'interfaccia `blob.Store`) e `version`; **non** importa `postgres`: parla
  con lo store attraverso le interfacce di `httpapi/store.go` e `httpapi/api.go`.
- `postgres` importa `cloud` e `auth`; non importa `httpapi`.
- `recovery` importa `auth` e `mail`, e parla con lo store attraverso la propria interfaccia; `httpapi` non lo conosce:
  gli affida le richieste con `PasswordLinks`.
- Solo `cmd/api` conosce tutti e li collega.

Dove va una regola nuova: se si può decidere senza leggere il database (un limite, la forma di un record, chi vince
fra due istanti, chi può fare che cosa dato un ruolo) è una funzione pura di `cloud`, con il suo test unitario; se
richiede di leggere righe sta in `postgres`, nella transazione dell'operazione; se riguarda la forma della richiesta
(JSON, UUID, ripetizioni, numero di record) sta in `httpapi`.

## 3. I file

### `cmd`

| File | Responsabilità | Stato |
| --- | --- | --- |
| `cmd/api/main.go` | Legge la configurazione, apre lo store e la directory delle immagini, avvia listener degli avvisi, mittente FCM, mittente dei link di una password e server HTTP (con l'app web davanti, se c'è `WEB_DIR`); pulizia oraria (sessioni; immagini inutilizzate); spegnimento ordinato | fatto, con `PublicURL` e `BlobDir`. Le scadenze di 60 s non sono qui: le sposta `httpapi/api.go` per le sole route che le hanno |
| `cmd/migrate/main.go` | Applica le migrazioni; `rotate-epochs` dopo il ripristino di un backup | fatto |
| `cmd/create-user/main.go` | Crea un account da riga di comando, con la password da stdin | fatto |

### `internal/config`

| File | Responsabilità | Stato |
| --- | --- | --- |
| `config.go` | Variabili d'ambiente → `Config`, con i loro controlli | fatto |

### `internal/version`

| File | Responsabilità | Stato |
| --- | --- | --- |
| `version.go` | La versione SemVer del server, scritta da `scripts/release.sh`, con il numero di build della CI; la mostrano `/health/live` e il log di avvio | fatto |

### `internal/auth`

| File | Responsabilità | Stato |
| --- | --- | --- |
| `password.go` | Argon2id: hash, verifica, regole della password | fatto |
| `user.go` | `User`, `Account`, token casuali e loro digest (`NewToken`, `TokenHash`), normalizzazione di username e profilo; quanto vale il link di una password e quanti ne ha un account (`ResetLife`, `ResetLinks`) | fatto |

### `internal/cloud` — il dominio

| File | Responsabilità | Stato |
| --- | --- | --- |
| `errors.go` | I rifiuti del dominio (`ErrForbidden`, `ErrGone`, `ErrQuota`…) e `ResetRequired` | fatto |
| `session.go` | `Principal`, `Tokens` | fatto |
| `command.go` | `Command`: il comando generico delle prime route (vedi 4) | fatto |
| `space.go` | `Space` (con owner e membri), `Look` (icona e colore di un membro), `SpaceState`, `Tombstone` con il motivo, `SyncResult` | fatto |
| `member.go` | Ruoli, `Can` (la tabella dei permessi), `Member`, `Invitation`, `InvitationPreview` | fatto |
| `project.go` | `ProjectState`, `Project` | fatto |
| `note.go` | `NoteState`, `NoteText`, `Note`, `StoredText`, `NoteVersion`; `NoteFault`, `TextHash` | fatto |
| `task.go` | `TaskState`, `Task`, `MaxTaskLevels`; `TaskFault` | fatto |
| `blob.go` | `BlobRef`, `BlobInfo`, tipi di immagine accettati; `ValidBlobFile`, `SniffBlobType` | fatto |
| `sync.go` | `SyncRequest`, `SyncDelta`, `SyncOutcome` e i codici d'esito, `Deletion`, `Kind`; le tappe di un giro (`Stages`) e il cursore `Page` | fatto |
| `conflict.go` | `Decide`: l'unica regola di conflitto | fatto |
| `limits.go` | `Limits` e `DefaultLimits`: i numeri annunciati ai client | fatto |
| `apikey.go` | Le azioni di una chiave per tipo (`KeyActions`), `KeyGrant`, `GrantsFault`, `APIKey`; `KeyAccess`: che cosa può una chiave in uno space (`Check`, `Sees`); i filtri degli elenchi | fatto |
| `content.go` | Ciò che le chiavi leggono e scrivono in `data` (DATA.md): `ReadNote`, `ReadTask`, `NoteChange`, `TaskChange` con le azioni che chiedono (`Needs`) e i loro difetti (`Fault`); `ChangeTask`, `CompleteTask`, `FollowParent`, `ReopenTask`; `Recurrence.Next` e `Habit.Completed`, portate dall'app | fatto |

### `internal/httpapi` — il contratto

| File | Responsabilità | Stato |
| --- | --- | --- |
| `api.go` | `Store`, `Options`, `API`; `NewWithOptions` monta le route di ogni area e le intestazioni comuni; `/health` | fatto; `/v1/sync` e le immagini hanno una scadenza propria di 60 s |
| `store.go` | Che cosa ogni area nuova chiede allo store: `SharingStore`, `ContentStore`, `VersionStore`, `BlobIndex` | fatto (interfacce) |
| `respond.go` | Leggere un body JSON entro un limite; scrivere JSON ed errori; `refusals`: come ogni rifiuto del dominio diventa stato e codice | fatto |
| `auth.go` | Bearer token, `authenticated`, forma di UUID e segreti | fatto |
| `limit.go` | Limiti per IP e per route, posti per l'hashing delle password | fatto |
| `account.go` | Registrazione, login, logout, refresh, password dimenticata, profilo, password, eliminazione dell'account | fatto |
| `spaces.go` | REST degli space e `POST /v1/spaces/sync` | fatto |
| `members.go` | Inviti e membri | fatto |
| `sync.go` | `POST /v1/sync`: decodifica, errori di protocollo, una chiamata allo store, risposta | fatto |
| `notes.go` | Versioni del testo di una nota | fatto |
| `blobs.go` | Caricare e scaricare le immagini di uno space, con il proprio limite del body | fatto |
| `events.go` | `GET /v1/events` (SSE) | fatto; raggiunge ogni membro perché `touchSpace` ne muove la testa |
| `capabilities.go` | `GET /v1/capabilities`; `syncKinds`, i tipi accettati da `/v1/sync`; registrazione del dispositivo per le push | fatto; ogni fase accende ciò che porta |
| `dto_account.go`, `dto_space.go` | DTO di account e space | fatto |
| `dto_sync.go` | DTO di `/v1/sync`: progetti, note, task, eliminazioni, esiti, `until` e `page` | fatto |
| `dto_member.go`, `dto_note.go`, `dto_capabilities.go` | DTO di inviti e membri, versioni, capacità | fatto (tipi) |
| `keys.go` | `/v1/keys`: creare (con la password), elencare, cambiare, revocare le chiavi; `apiKey`, la forma `pallino_…` | fatto |
| `agent.go` | `/v1/agent/…`: ciò che una chiave fa con progetti, note e task; parametri degli elenchi | fatto |
| `mcp.go` | `POST /mcp`: il protocollo MCP (versioni, intestazioni, errori) e la chiamata di un tool, cioè del gestore di `agent.go` nello stesso processo | fatto |
| `mcp_tools.go` | I tool: nome, descrizione, argomenti e route di ciascuno; le istruzioni per il modello | fatto |
| `openapi.go`, `openapi.json` | `GET /v1/api`: il contratto come documento OpenAPI 3.0, incorporato nel binario, con la versione del server | fatto |
| `dto_keys.go` | DTO delle chiavi e dei record come li vede una chiave; `optional`, il campo assente, nullo o valorizzato; conversione verso `cloud.NoteChange` e `cloud.TaskChange` | fatto |

### `internal/postgres` — lo stato

| File | Responsabilità | Stato |
| --- | --- | --- |
| `store.go` | `Store`, `Open`, `Ready` (lo schema è quello che il codice si aspetta) | fatto; ogni fase estende `Ready` |
| `tx.go` | Il confine di ogni operazione: `locked` (lock comune), `Execute` per i comandi, `write` e `read` per i metodi tipizzati, avviso dopo il commit | fatto |
| `commands.go` | Smista un `Command` alla funzione della sua area | fatto |
| `revisions.go` | Il contatore delle revisioni e chi viene avvisato: `writing.next`, `touchSpace`, `touchUser` | fatto |
| `accounts.go` | Utenti, password e link per una nuova (`CreatePasswordReset`, `ResetPassword`; `endAccess` toglie sessioni e link), eliminazione dell'account, rotazione delle epoche | fatto; `leaveAll` prima della cascata |
| `sessions.go` | Principal, emissione e rinnovo dei token, pulizia | fatto |
| `spaces.go` | Space: membership del chiamante, elenco, creazione, eliminazione con le tombstone, unione di `spaces.sync`, `setLook` | fatto: ruoli attraverso `cloud.Can`, una tombstone per membro |
| `members.go` | Inviti e membri; `membersOf`; `leaveAll` | fatto |
| `sync.go` | Una sincronizzazione: controlli di reset, ordine nella transazione, esiti riletti, pagina e istantanea | fatto per space e progetti; ogni fase aggiunge il suo tipo |
| `sync_projects.go` | Scritture (nome e icona), eliminazioni, unione per nome e alias dei progetti | fatto |
| `sync_notes.go` | Scritture ed eliminazioni delle note; intestazione e testo decisi a parte; `keepVersion` | fatto |
| `sync_tasks.go` | Scritture ed eliminazioni delle task; `dataFault`: il `data` che `jsonb` non conserva | fatto |
| `integrity.go` | I collegamenti: ciò che segue un progetto, ciò che resta quando un bersaglio sparisce, `settleLinks`, tracce di chi cambia space | fatto |
| `pull.go` | Che cosa vede un account e che cosa è nuovo per lui; il giro ordinato per tappa; l'istantanea degli space | fatto |
| `notes.go` | Leggere e ripristinare le versioni | fatto |
| `blobs.go` | Quale space ha quale immagine; quota; immagini inutilizzate e impronte rilasciate; `missingBlobs`, `copyBlobRefs` | fatto |
| `keys.go` | Le chiavi: `keyAccess` (chiave, permessi e membership letti nella transazione), `keyWrite` e `keyRead` (il confine di `tx.go` con una chiave al posto della sessione), creazione, elenco, modifica e revoca | fatto |
| `agent.go` | Ciò che una chiave fa: letture filtrate e paginate; scritture che passano da `writeProject`, `writeNote`, `writeTask` e dalle eliminazioni della sync, poi da `settleLinks` | fatto |
| `devices.go` | Dispositivi registrati per le push | fatto |
| `events.go` | `LISTEN/NOTIFY` e canali che svegliano SSE e FCM | fatto |
| `migrate.go` | Applica le migrazioni in ordine, in transazione, con checksum | fatto |

### `internal/blob`, `internal/push`, `internal/recovery`, `internal/mail`, `migrations`

| File | Responsabilità | Stato |
| --- | --- | --- |
| `internal/blob/blob.go` | `Store`: salvare, aprire ed eliminare un file per hash | fatto (interfaccia) |
| `internal/blob/dir.go` | `Dir`: l'implementazione su una directory, con scrittura atomica | fatto |
| `internal/push/fcm.go` | Mittente FCM: ascolta gli avvisi dopo il commit e li accorpa | fatto |
| `internal/recovery/recovery.go` | `Links`: la coda delle richieste (`Ask`), un messaggio alla volta (`Run`), tre tentativi; il testo del messaggio | fatto |
| `internal/recovery/message.html` | Il messaggio in HTML, con l'icona presa da `PUBLIC_URL/icons/icon-192.png` (app web) | fatto |
| `internal/mail/smtp.go` | `SMTP`: un messaggio di testo e HTML via SMTP, con STARTTLS o TLS dal primo byte; `off` solo senza password | fatto |
| `internal/webapp/webapp.go` | `New`: la build di Pallino Web (`WEB_DIR`), file com'è e `index.html` per ogni altro percorso, cache e intestazioni, niente file nascosti; `Routes`: `/v1/` e `/health/` all'API, il resto all'app | fatto |
| `migrations/*.sql` | Lo schema, una migrazione per file, incorporate nel binario | fatto fino a `018` |

## 4. Due modi di chiamare lo store

Le prime route (REST degli space, `/v1/spaces/sync`, dispositivi) passano da un solo
metodo, `Store.Execute(ctx, token, cloud.Command)`: un nome di operazione in `Op` e i campi che quell'operazione
legge, con il risultato come `any`. Resta com'è: funziona ed è provato.

Le aree nuove **non** aggiungono campi a `Command`. Ognuna ha un'interfaccia in `httpapi/store.go` con metodi
tipizzati (`AcceptInvitation`, `Sync`, `RestoreNoteVersion`, `AddBlob`…), implementati da `*postgres.Store` nel file
della sua area. Tutti prendono il digest dell'access token e fanno la stessa cosa che fa `Execute`: verificano
sessione e membership **dentro** la transazione dell'operazione. Per non ripetere quei passi, i metodi tipizzati
passano da due funzioni di `postgres/tx.go`:

- `write(ctx, token, fn)`: transazione con il lock comune, principal, lavoro, avviso a ogni account toccato, commit;
- `read(ctx, token, fn)`: transazione di sola lettura `REPEATABLE READ`, senza lock.

Entrambe sono `writeAs` e `readAs` con il principal letto da una sessione; `keyWrite` e `keyRead` (`keys.go`) le
usano con il principal letto da una chiave.

Anche `Execute` passa da lì: un comando di sola lettura (`readOnlyOps`) da `read`, ogni altro da `write`.

## 5. Una richiesta, da capo a fondo

`POST /v1/sync` di un membro che ha modificato una nota:

1. `httpapi/api.go`: intestazioni comuni e scadenza; `limit.go`: limite per IP.
2. `httpapi/sync.go`: token dall'intestazione; body JSON entro `Limits.BodyBytes` in `roundRequest`; errori di
   protocollo (ID che non sono UUID o ripetuti, troppe scritture, `kind` sconosciuto) → `400` per l'intera
   richiesta; conversione in `cloud.SyncRequest`.
3. `postgres/sync.go`, `Store.Sync`, dentro `write` (`tx.go`): lock, principal, epoca e cursore (`reset_required`).
4. Le scritture nell'ordine di `sync.go`; la nota passa da `sync_notes.go`: forma (`cloud.NoteFault`), membership
   dello space, che cosa c'è già per quell'ID, `cloud.Decide` per l'intestazione e per il testo, versione
   (`keepVersion`), una revisione (`revisions.go`) e `touchSpace`: la testa di ogni membro avanza.
5. `integrity.go`, `settleLinks`: i collegamenti rotti dallo stato finale della richiesta vengono svuotati.
6. `pull.go`: la pagina di ciò che è nuovo per chi chiama e l'istantanea dei suoi space, dalla stessa transazione.
7. `tx.go`: un `pg_notify` per ogni account toccato, commit, risveglio degli stream SSE (`events.go`) e del
   mittente FCM (`internal/push`).
8. `httpapi/sync.go`: `cloud.SyncDelta` → `roundResponse`; un rifiuto passa da `respond.go`.

## 6. Account, sessioni e space

`users` conserva account con username univoco canonico, email normalizzata, nome, cognome e hash password.

`auth_sessions` appartiene sempre a un account. Ogni sessione ha un access token da 15 minuti e un refresh da 90
giorni rinnovabili. `refresh_tokens` conserva i digest dei token correnti e di quelli consumati negli ultimi 90
giorni, per rilevare il riutilizzo; la pulizia oraria elimina i consumati più vecchi. Rotazione e revoca operano
sulla sessione intera. Ogni refresh token ricorda il token da cui è nato (`previous`, migrazione 014) e
`auth_sessions.access_used` dice se l'access token della coppia corrente è già stato usato (lo segna il primo
`principal`, una volta per coppia). Un refresh consumato che torna è un nuovo tentativo, e riceve una coppia nuova al
posto di quella mai usata, solo se è il `previous` della coppia corrente e questa non è stata usata; altrimenti è un
riutilizzo e la sessione finisce. `user_sessions` resta per i vecchi token fino a scadenza.

Le password usano Argon2id con salt distinto (64 MiB, tre iterazioni, parallelismo uno). I token hanno 256 bit di
entropia; si conservano solo digest SHA-256. Gli username sono etichette, non prove d'identità.

**Password dimenticata.** Il contratto è in [API.md](API.md#password-dimenticata). `password_resets` (migrazione `018`)
tiene il digest di ogni link ancora valido, con la sua scadenza; le righe scadute se ne vanno con la pulizia oraria.
`POST /v1/auth/password/forgot` mette la richiesta in coda e risponde: cercare l'account, creare il link e parlare con il
server SMTP avvengono dopo, in `internal/recovery`, così né la risposta né il tempo che impiega dicono se l'account
esiste, e nessuna chiamata di rete sta nel lock comune. La coda è in memoria: un riavvio perde ciò che aspetta, e chi
non riceve nulla chiede di nuovo. Nei log non finiscono né indirizzi né link. `ResetPassword` consuma il link, cambia
l'hash e chiude ogni accesso (`endAccess`) in una transazione, con l'hash calcolato prima.

`spaces` contiene metadati, versione e `updated_at`. Ogni space ha una membership `owner`, creata con lo space, e
quante membership `member` si vuole fino al limite. Elenco, lettura e autorizzazione passano sempre
dalla membership di chi chiama (`postgres/spaces.go`, `membership`).

## 7. Condivisione

Il modello è in [API.md](API.md#condivisione); qui le responsabilità.

- **Ruoli.** `cloud.Can(role, action)` è l'intera tabella dei permessi. Nessun altro punto del codice confronta un
  ruolo con una stringa: chi deve sapere se un'azione è permessa chiede a `Can`.
- **Entrare.** Un invito è un link monouso; il server ne conserva solo il digest (`space_invitations`). Accettare
  crea la membership con la revisione di quel momento: è ciò che fa arrivare al nuovo membro tutto lo space.
- **Uscire.** Uno space sparisce per un account alla volta: eliminato dall'owner (una tombstone per ogni membro),
  membro rimosso, membro uscito. `space_tombstones` ha chiave `(space, account)` e un motivo.
- **Chi viene avvisato.** Ogni scrittura in uno space porta `users.revision` di tutti i suoi membri alla nuova
  revisione (`touchSpace`). È ciò che sveglia SSE e FCM, e che fa da testa al cursore.
- **Icona e colore di ciascuno.** La scelta di un membro sta sulla sua membership (`look_palette`, `look_updated_at`,
  migrazione `017`), quella dell'owner è `spaces.palette`. `spaceList`, da cui passa ogni space restituito, mette la
  prima sopra la seconda per chi chiama. `setLook` è l'unica scrittura in uno space che non passa da `touchSpace`: la
  revisione muove la testa del solo account che ha scelto (`touchUser`), perché gli altri non la vedono.
- **Account eliminato.** La cascata del database non scrive tombstone e non avvisa nessuno: `leaveAll` lo fa prima.

## 8. Revisioni e sincronizzazione

- **Un solo contatore per tutto il server** (`sync_counter`, migrazione `009`). Una riga ha una sola revisione, e in uno space
  condiviso la leggono più account: con un contatore per account il cursore di un membro e la revisione della riga
  sarebbero in numerazioni diverse. `users.revision` è la testa dell'account: l'ultima revisione che lo riguarda.
- **Il lock comune ordina le scritture**, e con esse le revisioni. È il limite di throughput dichiarato di questa
  architettura, adatto a installazioni piccole; passare a un lock per space richiederà cursori per space.
- **Epoca.** Ogni account ha una `sync_epoch`; cursore o base oltre la testa, o un'altra epoca, producono
  `409 reset_required`. Dopo il ripristino di un backup l'operatore la ruota con `migrate rotate-epochs`.
- **Che cosa è nuovo per un account** (`pull.go`): una riga di uno space di cui è membro, quando la revisione della
  riga **o** quella della sua membership supera il cursore.
- **Il giro è ordinato per tappa** (progetti, note, task, sottotask, eliminazioni) e poi per revisione, perché un
  client riceva sempre ciò a cui un record si riferisce prima del record.
- **I collegamenti li custodisce il codice**, non le chiavi esterne: una chiave `SET NULL` cambierebbe una riga senza
  darle una revisione, e gli altri dispositivi non lo saprebbero (`integrity.go`).
- **Tombstone.** Restano conservate: nessuna potatura in questa versione. La tombstone di un contenuto sta nello
  space da cui è uscito; `space_id` non è una chiave esterna e la traccia sopravvive allo space. La vede chi è membro
  di quello space, o chi lo era quando è stato eliminato (`tombstoneSeen` in `sync_projects.go`); quelle di prima della
  `009`, senza space, solo l'account che le aveva fatte (`legacy_user_id`).

## 9. Testo delle note e versioni

Il testo (titolo e corpo) è una parte a sé della nota, con revisione e istante propri: fissare una nota non rimanda
il suo testo e non entra in conflitto con chi lo sta scrivendo. Lo decide la stessa `cloud.Decide`; in più, ciò che
viene sostituito o perde resta in `note_versions` (`sync_notes.go`, `keepVersion`), leggibile e ripristinabile
(`notes.go`). Le versioni non viaggiano nella sincronizzazione: si chiedono quando qualcuno le vuole guardare.

## 10. Immagini

Un'immagine è un file nominato dal suo SHA-256: non cambia mai, e caricarlo due volte è innocuo. Il file sta in un
`blob.Store` (una directory, `BLOB_DIR`), una volta sola per tutto il server; la tabella `blobs` dice quale space lo
ha, e nessun client può accorgersi che un file è condiviso fra space. Caricamenti e scaricamenti hanno route proprie,
fuori dal giro di sync. Una nota che cambia space porta le sue immagini con sé copiando le righe dallo space che ha
lasciato, mai da altri (`copyBlobRefs`).

Una pulizia oraria (`cmd/api`) toglie le righe che nessuna nota viva, né una sua versione, cita più da 45 giorni
(`UnusedBlobs`, con il lock comune); poi, per ogni impronta che nessuno space tiene più, chiede di nuovo
(`BlobHeld`) e cancella il file. Le impronte di uno space eliminato e di un caricamento a cui è stata rifiutata la riga
aspettano la pulizia in `released_blobs`: senza, le righe sparite per cascata lascerebbero i loro file sul disco per
sempre, anche quelli di un account eliminato.

## 11. Transazioni, eventi e avvisi

Le scritture e le revoche acquisiscono un advisory lock transazionale comune (`tx.go`, `locked`). Questo serializza
le modifiche con login, refresh, logout e cambi password, così una scrittura in corso non sfugge a una revoca. Le
letture non lo prendono: verificano autorizzazione e dati in un'unica transazione di sola lettura. Non eseguire
hashing costoso, accesso a file o chiamate esterne dentro il lock.

Ogni scrittura che cambia qualcosa esegue `pg_notify` nella transazione, una volta per account toccato; una
sincronizzazione che non cambia nulla non notifica. Il listener usa una connessione pgx diretta e riconnette con
backoff; gli avvisi risvegliano i gestori SSE, che rileggono la revisione dell'account. Un controllo ogni 25 secondi
copre avvisi persi e revoche di sessione. Gli eventi non sono uno storico: il client rilegge sempre con il cursore.

`internal/push` è opzionale: con `FCM_CREDENTIALS_FILE` manda avvisi FCM dopo il commit, accorpati per circa due
secondi, senza contenuti. Senza credenziali il backend resta funzionante e annuncia push disabilitate.

Le migrazioni SQL sono incorporate, applicate in ordine in transazione con lock e checksum. L'API non modifica lo
schema. I test del database usano schemi temporanei isolati.

## 12. Chiavi API

Il contratto è in [API.md](API.md#chiavi-api); qui le responsabilità. Su di esse sta il server MCP.

- **Una chiave è il suo account, ristretto.** `api_keys` (migrazione `015`) ne tiene il digest SHA-256, mai il
  segreto; `api_key_grants` dice, per membership e tipo, le azioni. Il permesso pende dalla **membership**, non dallo
  space: uscire, essere rimossi, vedere lo space eliminato lo tolgono per cascata, e rientrare non lo riporta.
- **Chi può che cosa.** `cloud.KeyAccess`, letto in `keyAccess` dentro la transazione di ogni richiesta, risponde a
  ogni domanda: `Check` (`404` se lo space non è raggiunto, `403` se manca l'azione) e `Sees` (un record che la
  chiave non può leggere è `404`). Il ruolo decide comunque, con `cloud.Can`.
- **Quale azione chiede un campo** lo dicono `cloud.NoteChange.Needs` e `cloud.TaskChange.Needs`: una tabella pura,
  provata senza database.
- **Una scrittura di una chiave è una scrittura della sync.** `postgres/agent.go` costruisce lo stato del record
  com'è sul server con i campi cambiati, `base_revision` la revisione corrente e l'orologio del database come
  istante, e lo passa a `writeNote`, `writeTask`, `writeProject` o alle eliminazioni; poi `settleLinks`. Revisioni,
  tombstone, versioni, collegamenti e avvisi sono quindi quelli di sempre, e i telefoni non distinguono una chiave
  da un altro dispositivo dell'account. Due differenze, volute: il testo sostituito diventa sempre una versione, e un
  collegamento sbagliato è un `400` invece di un collegamento svuotato.
- **`data` letto come lo legge l'app.** È il contenuto del dominio, non il JSON del contratto: per questo sta in
  `cloud`, che non conosce DTO né HTTP. `cloud/content.go` legge con tolleranza, scrive solo i campi nominati e
  porta le regole dell'app per salvare e completare una task (vedi DATA.md). Completare una ricorrente ne chiude
  l'occorrenza e la riporta alla data successiva; il giorno è quello di chi chiama (`today`), perché il server non
  conosce il fuso.
- **Fuori dal lock** solo `last_used_at`, aggiornato al più una volta al minuto dopo la richiesta. La password di
  `POST /v1/keys` si verifica nel gestore, fuori dal lock, e lo store controlla che sia ancora quella.
- **Il server MCP non decide nulla.** Un tool (`mcp_tools.go`) nomina una route di `agentHandlers`, e `mcp.go` ne
  chiama il gestore con la chiave di chi chiama: permessi, regole dei campi e rifiuti restano in un posto solo. Un
  campo nuovo di un DTO senza il suo argomento fa fallire `TestToolsAreTheRoutesOfAKey`. Tool e istruzioni derivano da
  pallino-mcp di Alessandro Gorla (`THIRD_PARTY_NOTICES.md`).

## 13. Limiti di questa versione

- Un solo owner per space, che non cambia: nessun trasferimento di proprietà.
- Membri con account sullo stesso server: nessun ospite senza account, nessuna federazione fra server.
- Nessuna modifica collaborativa in tempo reale e nessuna fusione dei testi: vince l'ultima modifica, con le versioni.
- Una task è un'unità sola: due modifiche concorrenti a campi diversi non si fondono.
- L'ordine manuale di task e note, il cestino, le preferenze, i luoghi e le persone senza account restano per
  dispositivo.
- Nessuna potatura delle tombstone, nessuna compressione, nessuna cifratura end-to-end.
- L'indirizzo email non è verificato: chi si registra con uno sbagliato non recupera la password. Prima di
  più repliche esposte configurare limiti condivisi all'edge: quelli applicativi sono per processo e IP remoto.
