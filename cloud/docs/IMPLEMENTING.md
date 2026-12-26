# Scrivere ciò che manca

Per chi implementa space condivisi, note, task, versioni e immagini a partire dallo scheletro. Questo documento dice
**in che ordine** e **quando una fase è finita**; che cosa deve fare ogni cosa è scritto altrove:

| Vuoi sapere | Leggi |
| --- | --- |
| Quale file fa che cosa, e dove va una regola nuova | [architecture.md](architecture.md) |
| Che cosa risponde ogni route, campo per campo | [API.md](API.md) |
| Che cosa c'è in `data` di note e task | [DATA.md](DATA.md) |
| Che cosa prova ogni test e come si scrive | [TESTS.md](TESTS.md) |
| Che cosa deve fare una funzione | Il commento sopra la sua firma, nel codice |
| Che cosa deve essere vero | La descrizione sopra il suo test |

**Stato.** Le cinque fasi sono fatte, e nessuna route risponde più `501`. Ciò che segue resta come racconto di
com'era lo scheletro, delle regole con cui è stato scritto e di ciò che ogni fase ha deciso dove lo scheletro taceva:
le regole di lavoro valgono per ogni modifica futura.

## Com'è fatto lo scheletro

- **Tutto compila e i test di oggi passano.** Ciò che esisteva (account, sessioni, space, sincronizzazione dei
  progetti, SSE, FCM) funziona come prima: è stato solo spostato in file che portano il nome di ciò che fanno.
- **Le route nuove esistono** e rispondono `501 not_implemented`. `POST /v1/sync` parla il protocollo 2 per space e
  progetti (fase 1); i DTO di note e task sono in `dto_sync.go`, non ancora usati.
- **I metodi nuovi dello store** restituiscono `cloud.ErrNotImplemented`; le funzioni pure non scritte di
  `internal/cloud` fanno `panic`: nessuno le chiama finché chi le chiama è uno stub.
- **Ogni firma ha sopra la sua specifica**: i passi, nell'ordine, e che cosa restituisce in ogni caso.
- **Ogni comportamento ha il suo test**, saltato con `phase(t, N)`, con la descrizione da cui scriverne il corpo.
- **Le migrazioni delle fasi** sono bozze in `migrations/draft/`, non incorporate nel binario. Sono state applicate
  su PostgreSQL 16 dopo le `001`–`008`, con righe di prova. La `009` è già in `migrations/`.

Sono già scritti, perché sono tabelle e non algoritmi: `cloud.Can` (i permessi), `cloud.DefaultLimits`, i codici
d'esito, e `refusals` in `httpapi/respond.go` (come ogni rifiuto diventa stato e codice HTTP).

## Regole di lavoro

1. **Una fase alla volta, nell'ordine.** Ogni fase è consegnabile da sola e lascia il server funzionante.
2. **Test prima.** Per ogni funzione: togli `phase(t, N)` dai suoi test, scrivi i corpi dalle descrizioni, guardali
   fallire, poi scrivi il codice. Prima le regole pure di `internal/cloud`, che non hanno bisogno del database.
3. **Un test non si toglie e non si allenta.** Se una descrizione o API.md sono sbagliati o si contraddicono,
   fermati: correggi documento, commento e test insieme, e dillo nel commit. Non scegliere in silenzio.
4. **Il contratto è API.md.** Un campo, un codice o uno stato che non c'è lì non esiste; se serve, entra prima lì.
5. **Rispetta i tre livelli** (architecture.md, sezione 2): niente SQL in `httpapi`, niente JSON in `cloud`,
   niente `postgres` importato da `httpapi`. Una regola che si decide senza database è una funzione di `cloud`.
6. **Un ruolo non si confronta mai con una stringa**: si chiede a `cloud.Can`.
7. **Ogni scrittura passa da `Store.write`**, ogni lettura da `Store.read` (`postgres/tx.go`): autorizzazione
   dentro la transazione, avviso dopo il commit. Niente file, rete o hashing sotto il lock.
8. **Migrazioni.** Sposta la bozza della fase in `migrations/` quando il codice che la richiede è pronto; una volta
   applicata da qualche parte è congelata (checksum), e una correzione è una migrazione nuova. Estendi
   `Store.Ready` con una colonna di ogni tabella nuova, e `TestDeleteAccount` con le tabelle nuove.
9. **Nessuna dipendenza nuova** oltre `pgx/v5` e `golang.org/x/crypto`.
10. **Ogni fase finisce con**: `gofmt -l .` vuoto, `go vet ./...` pulito,
    `go test -race -count=1 ./...` con `TEST_DATABASE_URL` su PostgreSQL vero, nessun test della fase ancora saltato,
    nessuna route della fase che risponde `501`, API.md e architecture.md con la colonna «Stato» aggiornata.
11. I commenti del codice sono in inglese, i documenti in italiano, come il resto del repository.

## Decisioni prese

Confermate il 16 novembre 2026. Chiudono le cinque decisioni aperte di
[proposals/shared-content.md](proposals/shared-content.md) e quelle di
[proposals/content-sync.md](proposals/content-sync.md); dove una proposta dice altro, vale questo elenco.

| Tema | Decisione |
| --- | --- |
| Contenuto sul server | Busta tipizzata, `data` opaco. I progetti restano tipizzati |
| Conflitti sul testo | Vince l'ultima modifica; il server conserva le versioni. Nessuna copia in conflitto, nessun `text_conflict` |
| Inviti | Link monouso che un account registrato accetta direttamente. Niente codice di confronto, niente ospiti |
| Ruoli | `owner` e `member`: il membro modifica il contenuto, non lo space |
| ID di note e task | Unici su tutto il server, con `id_taken` e nuovo UUID sul client |
| `who` nelle task | La membership dell'assegnatario; `"me"` non viaggia. Il server non lo legge |
| Membro rimosso o uscito | Il server manda lo space sparito con il motivo; che cosa fare dei dati locali lo decide il client |
| In questa consegna | Space condivisi, progetti, note (con liste, bookmark, template), task, versioni, immagini, SSE ai membri |
| Rimandati | Luoghi, persone senza account, ordine manuale, potatura delle tombstone, gzip, lock per space, FCM per i membri oltre a ciò che già funziona |

## Le fasi

### Fase 1 — protocollo

**Fatta.** Nessun contenuto nuovo: space e progetti girano sul protocollo 2. Rispetto a quanto scritto qui sotto:

- i limiti arrivano allo store in `cloud.SyncRequest.Limits` (la dimensione della pagina dipende da `Options.Limits`);
- le scadenze di `cmd/api` restano 10 e 15 secondi: `httpapi/api.go` sposta quelle della sola richiesta a
  `/v1/sync` oltre i suoi 60 secondi, così le altre route non diventano più lente da chiudere;
- un'eliminazione si vede anche da chi era membro dello space quando è stato eliminato: senza, le tombstone del
  contenuto di uno space eliminato non arriverebbero a nessuno (API.md, «Che cosa vede un account»);
- `space_id` di un'eliminazione è `null` per le tombstone di prima della `009`, che non conoscono lo space.

- **Migrazione**: `009_shared_revisions.sql`. Tocca tabelle esistenti: `spaces.go`, `sync_projects.go` e `sync.go`
  cambiano nomi di colonna (`owner_id` → `user_id`, `created_by`, `space_id` sulle tombstone) nella stessa consegna.
- **`internal/cloud`**: `Decide`; `Page.String`, `ParsePage`.
- **`internal/postgres`**: `write`, `read` in `tx.go`, e `Execute` che passa da lì; `writing.next`, `touchSpace`,
  `touchUser` in `revisions.go`, con `nextRevision` per account che sparisce; `Store.Sync` in `sync.go` al posto di
  `syncContent`, con le scritture dei progetti staccate in `sync_projects.go` e passate per `Decide`; `pullPage` e
  `spacesSnapshot` in `pull.go` per la tappa dei progetti e le eliminazioni; le tombstone con `space_id`.
- **`internal/httpapi`**: `sync.go` decodifica `roundRequest`, risponde `roundResponse`, chiama `Store.Sync`; il
  limite del body diventa `Limits.BodyBytes`; i tipi vecchi di `dto_sync.go` spariscono e `dto_round.go` vi
  confluisce; `capabilities.go` risponde `capabilitiesDTO`; `api.go` dà a `/v1/sync` una scadenza di 60 secondi;
  `Options.Limits` a zero vale `cloud.DefaultLimits`.
- **`cmd/api`**: `ReadTimeout` e `WriteTimeout` compatibili con i 60 secondi di `/v1/sync`.
- **Test**: i 12 della fase 1; quelli esistenti che cambiano sono in TESTS.md.
- **Capacità**: `sync.protocol = 2`, `kinds = ["project"]`, `sharing`, `versions`, `blobs` falsi.
- **Finita quando** tutti i test di oggi passano sul protocollo nuovo, con le sole modifiche elencate in TESTS.md.

### Fase 2 — condivisione

**Fatta.** Con i soli progetti è già provabile da due account. Rispetto a quanto scritto qui sotto:

- `CreateInvitation` e `AcceptInvitation` ricevono i limiti (`Options.Limits`) come argomento, come `Sync` li riceve
  in `SyncRequest.Limits`;
- `cloud.Can` ha un'azione in più, `ActRenameOthers`: rinominare un altro membro, che la tabella di API.md dà al
  solo owner e che senza di essa avrebbe chiesto di confrontare un ruolo con una stringa;
- la `010` aggiunge `space_tombstones.owned`: uno space eliminato lo riporta in vita con una copia più recente solo
  chi ne era l'owner; per gli ex membri il suo ID torna in `rejected`;
- l'eliminazione di uno space da cui si è usciti o si è stati rimossi è ignorata, non `rejected`;
- un progetto unito a un omonimo risponde `joined` a ogni nuovo invio, non solo al primo (API.md: «stabile nei nuovi
  invii»).

- **Migrazione**: `010_sharing.sql`.
- **`internal/config`, `cmd/api`**: `PUBLIC_URL` (origine http o https, senza percorso; default
  `http://localhost:8080`), passato in `Options.PublicURL`. Un test in `config_test.go` per i valori rifiutati.
- **`internal/postgres`**: tutto `members.go`; in `spaces.go` i ruoli attraverso `cloud.Can` (modifica dei metadati
  ed eliminazione solo owner, anche in `syncSpaces`, dove la scrittura di un membro è ignorata e non `rejected`),
  una tombstone per membro con il motivo in `deleteSpace`, `spaceKindOf` per membership; `spacesSnapshot` con owner
  e membri; `leaveAll` chiamata da `DeleteUser` in `accounts.go`; ogni scrittura in uno space passa da `touchSpace`.
- **`internal/httpapi`**: tutto `members.go`; `spaceDTO` con `owner` e `members`, `tombstoneDTO` con `reason`.
- **SSE**: `events.go` non cambia; i membri vengono raggiunti perché `touchSpace` muove la loro testa e `write`
  avvisa ogni account toccato. Lo prova `TestEventsReachEveryMember`.
- **Test**: i 19 della fase 2.
- **Capacità**: `sharing = true`.

### Fase 3 — note e versioni

**Fatta.** Rispetto a quanto scritto qui sotto:

- un ID è di chi scrive solo se lo conosce da tombstone di space di cui è membro **ora** (`tombstoneHeld`), anche per
  i progetti: un ID noto solo dalla tombstone di uno space eliminato è `id_taken` / `foreign_id` (API.md, «ID e
  space»). Il pull continua a consegnare quelle tombstone (`tombstoneSeen`);
- `ValidBlobFile` è scritta ora, perché `NoteFault` ne ha bisogno; `SniffBlobType`, `missingBlobs` e `copyBlobRefs`
  restano alla fase 5, con la tabella `blobs`: fino ad allora gli esiti non portano `missing_blobs`;
- `endProject` non svuota da sé `project_id`: tocca lo space, e `settleLinks`, che guarda gli space toccati dalla
  richiesta, lo svuota con una revisione;
- `endSpaceContent` prende l'istante e la revisione della cancellazione invece di `syncState`, perché la chiama anche
  `DELETE /v1/spaces/{space}`; `keepVersion` riceve la nota e lascia a chi chiama la finestra dei 10 minuti;
- `RestoreNoteVersion` riceve i limiti come argomento, come gli altri metodi dello store che ne hanno bisogno.

- **Migrazione**: `011_notes.sql`.
- **`internal/cloud`**: `NoteFault`, `TextHash`.
- **`internal/postgres`**: tutto `sync_notes.go` e `notes.go`; in `integrity.go` `moveProject`, `endNote`,
  `leaveTrace`, `endSpaceContent` e `settleLinks` per le note; `endProject` svuota `project_id` delle note; la tappa
  delle note in `pull.go`, con il taglio per byte e il testo che viaggia solo quando è nuovo; i passi 3, 5, 7 e 8
  di `Store.Sync`.
- **`internal/httpapi`**: `notes` e le eliminazioni con `kind: "note"` in `sync.go`; tutto `notes.go`.
- **Test**: i 29 della fase 3.
- **Capacità**: `kinds` guadagna `"note"`; `versions = true`.

### Fase 4 — task

**Fatta.** Rispetto a quanto scritto qui sotto:

- `endNote` ed `endTask` non esistono: come `endProject` nella fase 3, l'eliminazione di una nota o di una task tocca
  il suo space, e `settleLinks`, sullo stato finale della richiesta, svuota `note_id` e `parent_id` di ciò che vi
  puntava. Se li svuotassero subito, una task eliminata nella stessa richiesta della sua nota verrebbe prima riparata
  con una revisione nuova, e la sua eliminazione, fatta dalla revisione di prima, avrebbe una base superata
  (`TestTaskStaysWhenWhatItPointsAtGoes`);
- `taskAt` prende `strict` come `noteAt`: per una scrittura contano solo le tombstone degli space di cui si è membri
  ora;
- una task spostata fuori da uno space che la stessa richiesta elimina ne esce anche se la sua modifica perde, così
  com'è sul server, come note e progetti (`TestDeletedSpaceTakesItsTasks` lo prova);
- un `data` che è JSON valido ma che PostgreSQL non sa conservare in `jsonb` (un `\u0000`, un surrogato spaiato, un
  numero oltre `numeric`) è `invalid` con `reason` `data`, per le task e anche per le note: prima una nota così
  faceva fallire con `500` l'intera richiesta, a ogni nuovo invio. Lo dice `pg_input_is_valid`, che chiede
  PostgreSQL 16 o successivo, come i test;
- nel giro una task sta nella tappa di ciò che è ora (con o senza padre), e il suo `data` conta per `PageBytes`.

- **Migrazione**: `012_tasks.sql`.
- **`internal/cloud`**: `TaskFault`.
- **`internal/postgres`**: tutto `sync_tasks.go`; in `integrity.go` `endTask` e le righe delle task in
  `moveProject`, `endNote`, `endSpaceContent`, `settleLinks`; le tappe delle task e delle sottotask in `pull.go`; il
  passo 4 di `Store.Sync`.
- **`internal/httpapi`**: `tasks` e le eliminazioni con `kind: "task"` in `sync.go`.
- **Test**: gli 11 della fase 4.
- **Capacità**: `kinds` guadagna `"task"`.

### Fase 5 — immagini

**Fatta.** Rispetto a quanto scritto qui sotto:

- `BlobRoom` e `AddBlob` ricevono i limiti come argomento, come gli altri metodi dello store che ne hanno bisogno;
- la `013` ha una tabella in più, `released_blobs`: le impronte la cui ultima riga può essere sparita senza che la
  pulizia la veda. Senza, i file di uno space eliminato (le sue righe vanno con lui, per cascata), e quindi degli space
  di un account eliminato, e quelli di un caricamento a cui `AddBlob` rifiuta la riga, non li troverebbe nessuno:
  `UnusedBlobs` vede solo le righe che elimina lei. `deleteSpace` e un `AddBlob` rifiutato vi mettono le impronte;
  `UnusedBlobs` restituisce quelle che nessuno space tiene, e le toglie. Un account eliminato perde così anche le sue
  immagini, alla pulizia successiva;
- `UnusedBlobs` prende il lock comune: una nota che dichiara un'immagine è scritta prima (e l'immagine è usata) o dopo
  (e la trova mancante, e lo dice nell'esito);
- `copyBlobRefs` riceve lo stato della richiesta e copia solo dallo space che ogni nota ha lasciato (`st.moved` lo
  ricorda), mai da un altro che ha lo stesso file. Gira dopo il passo 5 e prima delle eliminazioni degli space: una
  nota spostata fuori da uno space che la stessa richiesta elimina porta con sé le sue immagini. Copia le immagini del
  testo della nota, non quelle delle sue versioni;
- `missing_blobs` è in ogni esito che porta una nota, anche quando il client non ha mandato il testo (uno
  spostamento), calcolato sul testo del server dopo le copie;
- un body più corto del suo `Content-Length` è `400 invalid_input`; `Dir.Put` con un'impronta che non è tale è
  `cloud.ErrInvalid`, prima di toccare il disco;
- in `TestNewDir` la directory che non si può scrivere si prova solo se i test non girano come root, che i permessi
  non fermano;
- un caricamento della stessa impronta che arriva fra `BlobHeld` e la cancellazione del file lo perde (il `GET`
  risponde `404` e lo registra): la finestra è quella di un `unlink`, per un file che nessuno space teneva;
- nel Compose `BLOB_DIR` è il volume `blob_data`, attivo per default; impostato vuoto nel `.env`, il server non tiene
  immagini.

- **Migrazione**: `013_blobs.sql`.
- **`internal/cloud`**: `ValidBlobFile`, `SniffBlobType`.
- **`internal/blob`**: tutto `dir.go`.
- **`internal/config`, `cmd/api`**: `BLOB_DIR`; `blob.NewDir` passato in `Options.Blobs`; nella pulizia oraria,
  `Store.UnusedBlobs(45 giorni)`, poi per ogni impronta restituita `Store.BlobHeld` e, se nessuno la tiene,
  `Blobs.Delete`. Un volume per la directory in `compose.yaml` e `Dockerfile`: il resto del container resta in sola
  lettura.
- **`internal/postgres`**: tutto `blobs.go`; `missingBlobs` e `copyBlobRefs`.
- **`internal/httpapi`**: tutto `blobs.go`, con scadenza e limite del body propri.
- **Test**: i 13 della fase 5.
- **Capacità**: `blobs = true` quando `BLOB_DIR` è impostato.

## Dopo

Restano nel [backlog](BACKLOG.md): luoghi e persone senza account, ordine manuale con chiavi frazionarie, potatura
delle tombstone con soglia e reset, gzip, lock per space, trasferimento della proprietà, sola lettura, ospiti senza
account, fixture di contratto registrate dal server vero, deploy dev.

L'app segue fase per fase. Che cosa chiede ai client è in API.md, e in breve: `epoch` e ripartenza su
`reset_required`; il giro con `page`; applicare in modo idempotente; nuovo ID su `id_taken`; `text_required`;
prendere il testo del server quando un esito lo porta; `who` come membership; ruoli e «esci» al posto di
«elimina»; inviti con link e QR; uno space sparito con il motivo non è un'eliminazione da rimandare.
