# Test

Che cosa prova ogni test, dove sta, e come si scrivono quelli che mancano. Il contratto che provano è in
[API.md](API.md); l'ordine in cui scriverli in [IMPLEMENTING.md](IMPLEMENTING.md).

## Eseguirli

```sh
go vet ./...
TEST_DATABASE_URL='postgres://utente:password@localhost:5432/database?sslmode=disable' go test -race -count=1 ./...
```

- Senza `TEST_DATABASE_URL` i test di `internal/httpapi` si saltano: **non** è un esito valido per consegnare una
  fase. Serve un PostgreSQL vero (16 o successivo); ogni test crea uno schema temporaneo e lo elimina.
- Stato a oggi: 202 test passano (156 in `internal/httpapi`, 18 in `internal/cloud`, 5 in `internal/mail`, 4 in `internal/blob`, 3 in
  `internal/recovery`, 3 in `internal/webapp`, 13 fra `auth`, `config`, `push` e `version`) e nessuno è saltato: le cinque fasi, le chiavi API,
  il server MCP, l'icona dei progetti, quella di ciascuno per uno space e la password dimenticata sono scritti. Senza `TEST_DATABASE_URL` si saltano 142 dei
  156 di `internal/httpapi`: restano quelli che non aprono il database.
- La CI esegue anche staticcheck (`go run honnef.co/go/tools/cmd/staticcheck@2026.2.2 ./...`).
- `TestNewDir` prova una directory che non si può scrivere solo se i test non girano come root: i permessi non
  fermano root.

## Tre livelli

| Dove | Che cosa prova | Database |
| --- | --- | --- |
| `internal/cloud/*_test.go` | Le regole pure: chi vince un conflitto, che cosa rende un record non valido, la tabella dei permessi, il cursore di pagina. **Ogni caso di una regola sta qui**, in una tabella | no |
| `internal/blob/*_test.go` | La directory delle immagini: scrittura atomica, verifiche, concorrenza | no |
| `internal/mail/*_test.go`, `internal/recovery/*_test.go` | L'invio contro un server SMTP finto, sul loopback; il messaggio, i tentativi e la coda, con il tempo di `synctest` | no |
| `internal/httpapi/*_test.go` | Il contratto, da fuori: richieste HTTP vere contro un server vero su PostgreSQL vero. Provano che la regola applicata è quella giusta, e ciò che esiste solo con il database: autorizzazione, transazioni, revisioni, avvisi | sì |

Non ci sono test di `internal/postgres` da solo, né store finti: un comportamento che non si vede dall'HTTP non è
parte del contratto. Un errore nato da un server finto rimasto indietro (V1 in `proposals/content-sync.md`) è il
motivo.

## Come è fatto un test dello scheletro

Ogni comportamento da scrivere ha già la sua funzione, saltata, con sopra la descrizione da cui scriverne il corpo:

```go
// A text that arrives too late is kept too, and its author is told where.
//
// The owner and the member both hold T1. The owner writes T2 at 10:00 from T1. The member, who has not seen T2,
// sends T3 written at 09:00, from T1.
//   - The member's outcome is "settled"; its note carries `text` = T2 …
//   - That version is T3, reason "lost", author the member, text_updated_at 09:00.
func TestTextThatLosesBecomesAVersion(t *testing.T) { phase(t, 3) }
```

- La prima riga è la regola. Poi **che cosa c'è**, **che cosa si fa**, e un trattino per ogni cosa che **deve essere
  vera**: ogni trattino diventa almeno un'asserzione.
- Chi scrive una fase toglie `phase(t, N)` e scrive il corpo. Un test non si toglie e non si allenta per farlo
  passare: se la descrizione è sbagliata si corregge insieme ad API.md, e lo si dice nel commit.
- Con la fase 5 nessun test è più saltato, e l'aiuto `phase` è stato tolto. Un comportamento nuovo nasce allo stesso
  modo: prima la descrizione e il corpo del test, poi il codice.
- Un test non controlla mai un dettaglio che il contratto non promette (il valore di una revisione, l'ordine dei
  membri oltre quello dichiarato, il testo di un `message`).

### Strumenti dei test (`internal/httpapi`)

I test decodificano le risposte nei **propri** tipi, mai nei DTO del server: leggono il contratto come un client.

| Strumento | File | Che cosa fa |
| --- | --- | --- |
| `newFixture(t)` | `spaces_test.go` | Server con le opzioni di default su uno schema nuovo |
| `newFixtureWith(t, func(*httpapi.Options))` | `shared_wire_test.go` | Server con altri limiti (per raggiungerli con pochi record) o con un posto per le immagini |
| `f.account(username)` | `spaces_test.go` | Registra un account e fa il login |
| `f.space(token, name)` | `spaces_test.go` | Crea uno space |
| `f.shared("owner", "member", …)` | `shared_wire_test.go` | Uno space del primo account in cui sono entrati tutti gli altri; restituisce i token |
| `f.invite(owner, space)`, `f.join(token, secret, name)` | `shared_wire_test.go` | Crea un invito e ne restituisce il segreto; lo accetta |
| `f.membershipOf(token, space)` | `shared_wire_test.go` | La propria membership: ciò che portano `updated_by` e `who` |
| `f.round(token, roundWire{…})` | `shared_wire_test.go` | Un `POST /v1/sync` che deve rispondere `200` |
| `f.pull(token, since)` | `shared_wire_test.go` | Un giro intero, pagina dopo pagina; fallisce se una pagina non rispetta le regole del giro |
| `aNote(space, title, body)`, `aTask(space, title)` | `shared_wire_test.go` | Un record nuovo, fatto un minuto fa |
| `ref(id)`, `object(map)`, `sameJSON(a, b)` | `shared_wire_test.go` | Un collegamento presente; un `data`; uguaglianza come JSON |
| `past(d)`, `newUUID()` | `sync_test.go` | Un istante passato, con la precisione di PostgreSQL; un UUID |
| `f.call(method, path, body, token, status)` | `spaces_test.go` | Una richiesta che deve rispondere con quello stato |
| `applyMigrations(t, store, names…)` | `spaces_test.go` | Un database fermo a una migrazione precedente, per provare la successiva |
| `f.store.DB` | | Per ciò che solo il database può preparare: un invito scaduto, un `text_accepted_at` vecchio, un'immagine vecchia |

Il tempo non si aspetta mai: ciò che dipende dal tempo (scadenza di un invito, finestra delle versioni, età di
un'immagine) si prepara spostando la colonna nel database.

## I test dello scheletro, per fase

### Fase 1 — protocollo (12, scritti)

| Test | Che cosa prova |
| --- | --- |
| `cloud.TestDecide` | La regola dei conflitti, una riga per caso |
| `cloud.TestPage` | Il cursore di pagina va e torna; ciò che non è un cursore è rifiutato |
| `TestRevisionsAreOneCounterForTheServer` | Un contatore per tutto il server; la testa di un account è l'ultima revisione che lo riguarda |
| `TestRoundPagesWithUntilAndPage` | `until` fisso, `page` da rimandare, cursore che avanza solo a giro concluso |
| `TestRoundSkipsNothingChangedMeanwhile` | Una riga cambiata durante il giro arriva nel giro o nel successivo, mai saltata |
| `TestRoundTakesWritesOnAnyPage` | Le scritture accompagnano qualsiasi pagina; gli esiti non dipendono dalla pagina |
| `TestRoundRefusesAPageItDidNotIssue` | Un `page` non emesso dal server è `400` |
| `TestDeletionsCarryTheirKind` | `kind` nelle eliminazioni, assente vale `project`; la risposta dice lo space. Lo stesso ID con due tipi si prova quando `kinds` ne ha due (fase 3) |
| `TestFirstRoundSendsNoDeletions` | Con `since = 0` non arrivano eliminazioni |
| `TestCapabilitiesAnnounceSyncAndLimits` | `/v1/capabilities` annuncia protocollo, tipi e limiti |
| `TestRoundLimits` | 4 MiB di body, 200 scritture, scadenza di 60 secondi |
| `TestMigrationToSharedRevisionsKeepsCursors` | La `009` non fa ripartire nessun dispositivo e non perde tombstone |

### Fase 2 — condivisione (19, scritti)

| Test | Che cosa prova |
| --- | --- |
| `TestInvitationIsMadePreviewedAndAcceptedOnce` | Il percorso intero di un invito, e che vale una volta |
| `TestInvitationSecretIsNotStored` | Il server conserva l'impronta, mai il segreto |
| `TestInvitationRefusals` | Chi non può fare che cosa con gli inviti; scaduto, revocato, già membro |
| `TestSharingLimits` | Inviti in attesa e membri per space |
| `TestMembersAreListedForMembers` | L'elenco dei membri, e solo per i membri |
| `TestMemberName` | Chi può cambiare quale nome |
| `TestMemberLeaves` | Uscire: lo space sparisce per chi esce, con `left`, e resta per gli altri |
| `TestOwnerRemovesAMember` | Rimuovere: lo stesso, con `removed` |
| `TestOwnerStaysAndMembersDontRemoveOthers` | L'owner non esce e non si rimuove; i membri non si rimuovono fra loro |
| `TestRejoiningBringsTheSpaceBack` | Chi rientra riceve di nuovo tutto lo space |
| `TestMemberCannotChangeOrDeleteTheSpace` | Un membro modifica il contenuto, non lo space; nella sync è ignorato, non `rejected` |
| `TestOwnerDeletesASharedSpace` | Lo space eliminato sparisce per tutti, con il suo contenuto |
| `TestDeletingAnAccountTellsTheOthers` | Eliminare un account avvisa chi resta |
| `TestJoiningBringsTheWholeSpace` | Chi entra riceve tutto, anche le righe più vecchie del suo cursore; nessun altro le riceve di nuovo |
| `TestMembersSeeEachOthersProjects` | Ciò che un membro scrive lo ricevono tutti; un estraneo non riceve e non può nulla |
| `TestSameNameProjectsOfTwoMembersJoin` | L'unione dei progetti omonimi vale fra membri |
| `TestSnapshotNamesOwnerAndMembers` | L'istantanea dice owner e membri |
| `TestEventsReachEveryMember` | SSE raggiunge ogni membro, e nessun altro |
| `TestSpaceRoutesKnowSharedSpaces` | Le route di prima della condivisione vedono gli space condivisi |

### Fase 3 — note e versioni (29, scritti)

Due descrizioni sono state lette così: in `TestTextThatLosesBecomesAVersion` (e negli altri che ne partono) T1 lo
scrive il membro, perché la finestra di `TestWritingOnKeepsNoVersions` nasconderebbe T1 se l'owner scrivesse sia T1
sia T2; in `TestVersionsAreListedAndRead` l'elenco senza corpi si prova con tre versioni da 300 KB invece di 50 da
1 MiB. In `TestACreationNeverMovesANote` la copia con base 0 e un istante più vecchio va nello space in cui la nota è.

| Test | Che cosa prova |
| --- | --- |
| `cloud.TestNoteFault` | Che cosa rende una nota non valida, e in che ordine |
| `cloud.TestTextHash` | L'impronta del testo distingue titolo e corpo |
| `TestNoteGoesUpAndComesDown` | Una nota sale da un dispositivo e scende a un altro |
| `TestNoteDataIsKeptAsItIs` | `data` torna uguale: liste, bookmark, template e campi sconosciuti |
| `TestSendingANoteAgainChangesNothing` | Un nuovo invio uguale non costa una revisione |
| `TestNoteHeaderAndTextAreDecidedApart` | Intestazione e testo si decidono separatamente |
| `TestNoteHeaderLatestChangeWins` | La regola dei conflitti sull'intestazione |
| `TestNoteTextTravelsOnlyWhenNew` | Il testo viaggia solo quando è nuovo per chi riceve |
| `TestNoteNeedsItsTextToExist` | `text_required` |
| `TestAnInvalidNoteDoesNotStopTheOthers` | `invalid` per record, `400` per gli errori di protocollo |
| `TestNoteIDOfSomebodyElseIsTaken` | `id_taken` non dice nulla di ciò che non si può vedere |
| `TestACreationNeverMovesANote` | Una creazione non sposta mai una nota |
| `TestNoteMovingBetweenSpaces` | Chi non può seguire una nota la perde, e solo lui; al ritorno ne riceve il testo |
| `TestNoteDeletion` | Eliminare, perdere contro una scrittura più recente, tombstone |
| `TestNoteLeavesAProjectThatIsNotThere` | Il collegamento al progetto si svuota, con nuova revisione e stesso `updated_at` |
| `TestProjectMovingTakesItsNotes` | Un progetto che cambia space porta le sue note |
| `TestDeletedSpaceTakesItsNotes` | Lo space eliminato porta via le note, tranne ciò che la stessa richiesta sposta |
| `TestNotesBelongToTheSpace` | Ogni membro legge e scrive le note; `updated_by` |
| `TestPagesAreCutByBytes` | Le pagine si chiudono anche per byte, e avanzano sempre |
| `TestRoundSendsProjectsBeforeNotes` | Il giro manda il progetto prima della nota |
| `TestReplacedTextBecomesAVersion` | Un testo sostituito diventa una versione |
| `TestTextThatLosesBecomesAVersion` | Un testo che perde diventa una versione, e l'esito lo dice |
| `TestLaterTextWinsAndTheEarlierIsKept` | Senza base comune vince il più recente, e l'altro resta |
| `TestWritingOnKeepsNoVersions` | Chi continua a scrivere non accumula versioni |
| `TestSameTextIsKeptOnce` | Lo stesso testo non si conserva due volte |
| `TestVersionsAreCapped` | Le ultime 50 |
| `TestVersionsAreListedAndRead` | Elenco senza corpi, lettura con il corpo, autore uscito |
| `TestRestoringAVersion` | Ripristinare una versione |
| `TestVersionsAreForWhoSeesTheNote` | Le versioni sono di chi può vedere la nota |

### Fase 4 — task (11, scritti)

`TestDeletedSpaceTakesItsTasks` manda lo spostamento del padre con una modifica che perde: prova anche che ciò che la
richiesta sposta esce dallo space eliminato così com'è. `TestTaskFollowsTheRulesOfARecord` prova `invalid` `data`
anche per un `\u0000`, che PostgreSQL non conserva.

| Test | Che cosa prova |
| --- | --- |
| `cloud.TestTaskFault` | Che cosa rende una task non valida |
| `TestTaskGoesUpAndComesDown` | Una task sale e scende con il suo `data` |
| `TestLatestChangeOfATaskWinsWhole` | Vince l'ultima modifica del record intero: il punto debole noto, scritto |
| `TestTaskFollowsTheRulesOfARecord` | Le regole che una task condivide con una nota |
| `TestTaskLinksNeedTheirTarget` | Un collegamento senza bersaglio è salvato vuoto |
| `TestTaskStaysWhenWhatItPointsAtGoes` | Ciò a cui una task punta sparisce, e la task resta |
| `TestThreeLevelsOfTasksBecomeTwo` | Due livelli, nello stesso modo qualunque sia l'ordine |
| `TestTaskLinksDontCrossSpaces` | I collegamenti non attraversano gli space |
| `TestRoundSendsParentsFirst` | Il giro manda i genitori prima dei figli |
| `TestDeletedSpaceTakesItsTasks` | Lo space eliminato porta via le task |
| `TestTasksBelongToTheSpace` | Le task sono dello space; `who` non viene mai letto |

### Fase 5 — immagini (13, scritti)

`TestUnusedImagesAreRemoved` prova anche che le impronte di uno space eliminato tornano da `UnusedBlobs` subito, così
che i loro file se ne vadano (`released_blobs`, IMPLEMENTING.md). Le immagini dei test hanno i primi byte del loro
tipo: PNG, JPEG e GIF le codifica la libreria standard, la WebP è un 1x1 scritto a mano.

| Test | Che cosa prova |
| --- | --- |
| `cloud.TestBlobNamesAndTypes` | Nomi dei file e riconoscimento del tipo |
| `blob.TestDirSavesAndGivesBack` | Salvare, aprire, eliminare |
| `blob.TestDirRefusesAndLeavesNothing` | Un rifiuto non lascia nulla sul disco |
| `blob.TestDirConcurrentPut` | Lo stesso file da più parti insieme |
| `blob.TestNewDir` | La directory viene preparata e ripulita |
| `TestImageGoesUpAndComesDown` | Caricare e scaricare, con le intestazioni promesse |
| `TestImageIsChecked` | Impronta, tipo, dimensione |
| `TestImageBelongsToTheSpace` | Un file sul disco non dà accesso |
| `TestSpaceHasRoomForItsImages` | La quota dello space |
| `TestNoteSaysWhichImagesAreMissing` | `missing_blobs` |
| `TestNoteMovingTakesItsImages` | Una nota che cambia space porta le sue immagini |
| `TestUnusedImagesAreRemoved` | La pulizia toglie solo ciò che nessuno usa |
| `TestServerWithoutImages` | Un server senza posto per le immagini lo dice |

### Chiavi API (22, scritti)

Scritti dopo le cinque fasi, con le regole e il codice nella stessa consegna. Le regole pure di `content.go` sono
portate dall'app (`Recurrence.kt`, `DataEditor.completeOccurrence`, `fitTask`): i loro casi sono quelli dell'app, e un
cambiamento lì va riportato qui.

| Test | Che cosa prova |
| --- | --- |
| `cloud.TestGrantsFault` | Che cosa rende inutilizzabili i permessi di una chiave; l'ordine canonico delle azioni |
| `cloud.TestKeyAccess` | Space non raggiunto `404`, azione mancante `403`, il ruolo decide comunque |
| `cloud.TestRecurrenceNext` | La prossima data di una ricorrenza, come nell'app: giorni saltati, ancora sul 31, febbraio, giorni feriali |
| `cloud.TestHabitCompleted` | Un'abitudine conta i completamenti; la serie continua solo dall'occorrenza precedente, in tempo |
| `cloud.TestCompleteTask` | Completare: una task semplice è fatta; una ricorrente torna alla data successiva con l'abitudine, i promemoria relativi e le sottotask |
| `cloud.TestChangeTask` | Una modifica scrive solo i campi che nomina, nel formato dell'app; avviata e spostata dopo torna da fare; l'ancora segue il giorno |
| `cloud.TestTaskChangeNeedsAndFault` | Quale azione chiede ogni campo; quali valori l'app non conserva |
| `cloud.TestNoteData` | `data` di una nota letto con tolleranza e cambiato campo per campo; un template non si fissa |
| `TestKeyIsMadeShownOnceAndRevoked` | Creata con la password, mostrata una volta, conservata come impronta, elencata senza segreto, revocata |
| `TestKeyIsNotASession` | Una chiave non apre le route di una sessione, né una sessione quelle di una chiave |
| `TestKeyRefusals` | Nome, permessi, scadenza, space altrui, troppe chiavi |
| `TestKeyChanges` | Rinominare senza password; cambiare i permessi con la password; chiavi altrui |
| `TestKeyReachesOnlyItsGrants` | Solo gli space concessi, e in ciascuno solo ciò che è concesso; una chiave che solo crea |
| `TestKeyActionsAreChecked` | Ogni campo chiede la sua azione, e un rifiuto non cambia nulla |
| `TestKeyWritesReachThePhones` | Ciò che una chiave scrive arriva ai telefoni dell'account e agli altri membri, con `data` di DATA.md |
| `TestKeyChangesOnlyWhatItNames` | I campi che il server non conosce restano; l'ora nel formato dell'app; `revision` superata è `409` |
| `TestKeyCompletesARecurringTask` | Una ricorrente completata torna alla data successiva, con l'abitudine e le sottotask; `today` |
| `TestKeyKeepsTheTextItReplaces` | Il testo che una chiave sostituisce resta come versione, anche entro i 10 minuti |
| `TestKeyGrantGoesWithTheMembership` | Il permesso se ne va con la membership, e rientrare non lo riporta |
| `TestKeyExpires` | Una chiave scaduta è `401` ed è elencata come scaduta |
| `TestKeyLinksStayInTheirSpace` | Collegamenti nello stesso space e su due livelli; progetti creati, omonimi, rinominati, eliminati |
| `TestKeyListsFilterAndPage` | Filtri, ordine e pagine degli elenchi; parametri sconosciuti o sbagliati |

### Server MCP (6, scritti)

| Test | Che cosa prova |
| --- | --- |
| `TestToolsAreTheRoutesOfAKey` | Ogni route di una chiave ha un tool, con gli argomenti che sono i campi del suo DTO, tutti e soli |
| `TestMCPWithInitialize` | `initialize` e la versione scelta, notifiche, elenco dei tool, errori del protocollo |
| `TestMCPWithoutInitialize` | La versione `2026-07-28`: `server/discover`, intestazioni uguali al body, versioni e metodi che non ci sono |
| `TestMCPAsksForAKey` | Senza chiave valida `401`, dalla pagina di un altro sito `403`, body non JSON `415`, troppo grande `413` |
| `TestMCPNotesAndProjects` | Note e progetti attraverso i tool; i segni dell'app arrivano com'erano; una `revision` superata |
| `TestMCPTasksAndRefusals` | Una ricorrente completata nel giorno di chi chiama; azioni non concesse e argomenti sbagliati, detti al modello |

### Icona dei progetti (7, scritti)

L'icona che l'app dà ai progetti da 0.25, con la migrazione `016`. `TestCapabilitiesAnnounceSyncAndLimits` vuole in
più `sync.project_icons`.

| Test | Che cosa prova |
| --- | --- |
| `cloud.TestProjectIcons` | Quali chiavi sono un'icona (le stesse del controllo della `016`); `null` è uguale solo a `null` |
| `TestProjectIconTravels` | L'icona arriva agli altri membri; la stessa non è una modifica, un'altra da sola sì; `""` è nessuna, non `null` |
| `TestProjectWithoutIconKeepsIt` | Un client che non manda l'icona (o manda `null`) rinomina senza toglierla; un progetto suo ha `null` |
| `TestProjectIconFollowsTheConflictRule` | Una scrittura che perde perde anche l'icona: nessuna fusione con il nome |
| `TestProjectIconInvalid` | Un'icona che non è una chiave è `invalid` con `reason` `icon`, da sola |
| `TestKeyProjectIcons` | Una chiave crea con l'icona, cambia solo l'icona o solo il nome, la vede negli elenchi; un'icona sbagliata è `400` |
| `TestMigrationToProjectIconsKeepsProjects` | Dalla `015` i progetti restano, con icona `null`; `Ready` vuole la colonna |

### Icona e colore di ciascuno (9, scritti)

Il `look` di un membro, con la migrazione `017`, in `space_looks_test.go`. `cloud.TestCan` ha la riga di `ActLook`, e
`TestCapabilitiesAnnounceSyncAndLimits` vuole in più `sync.space_looks`.

| Test | Che cosa prova |
| --- | --- |
| `cloud.TestLookValid` | Le otto palette, 0 compresa, e un istante: il resto non è un `look` |
| `TestMemberLookIsTheirsAlone` | Chi sceglie lo vede in ogni risposta; owner, altri membri e anteprima dell'invito no; lo space non cambia versione |
| `TestOldClientNeitherMakesNorLosesALook` | La copia intera di un client di prima non diventa una scelta e non la toglie; la riceve come `palette` |
| `TestLatestLookWins` | Vince l'istante del `look`, non quello dello space; un istante futuro conta come adesso; la stessa palette non muove la testa |
| `TestOwnersPaletteAndTheLooks` | Il `look` dell'owner è ignorato; un colore nuovo dell'owner arriva a chi non ha scelto e non a chi ha scelto |
| `TestLookWakesOnlyItsAccount` | Avanza la testa e si sveglia lo stream del solo account che ha scelto |
| `TestLookGoesWithTheMembership` | Chi esce o è rimosso e rientra riparte dalla palette dello space |
| `TestLookValidation` | Palette o istante mancanti o sbagliati: `400`, e non si scrive nulla |
| `TestMigrationToSpaceLooksKeepsMembers` | Dalla `016` space e membri restano, senza `look`; `Ready` vuole la colonna; il server di prima scrive ancora |

### Password dimenticata (13, scritti)

Il link per email, con la migrazione `018`. In `internal/httpapi/recovery_test.go` il server ha `recovery.Links` vero e, al
posto del server SMTP, una casella che tiene i messaggi (`outbox`): il segreto si legge dal messaggio, come fa chi lo
riceve.

| Test | Che cosa prova |
| --- | --- |
| `TestForgottenPassword` | Chiedere con email o username, scegliere la password, sessioni finite, link che vale una volta, password rifiutata che non lo consuma |
| `TestForgottenPasswordTellsNothing` | La stessa risposta per chi non ha un account, e nessun messaggio; body sbagliati; un segreto che nessuno ha ricevuto |
| `TestPasswordLinksEnd` | Al massimo tre link per account; scaduto dopo un'ora e tolto dalla pulizia; annullato da un cambio di password; nel database solo il digest |
| `TestForgottenPasswordWithoutMail` | Senza SMTP `503 disabled` e `password_reset` falso |
| `recovery.TestMessage` | Il messaggio nomina l'account per username e porta il link in testo e HTML; la pagina è intera, con l'icona |
| `recovery.TestTriesAgain` | Tre tentativi, con le attese; nei log né indirizzo né link |
| `recovery.TestQueueHasAnEnd` | Una coda piena rifiuta, e non blocca chi chiede |
| `mail.TestSendOverTLS` | STARTTLS e TLS dal primo byte, credenziali, intestazioni e le due parti del messaggio |
| `mail.TestSendRefusesClear` | Senza STARTTLS offerto non parte nulla; una password con `off` è un errore |
| `mail.TestSendChecksTheCertificate` | Un certificato che non è del server ferma l'invio |
| `mail.TestSendInClear` | `off`, per Mailpit |
| `mail.TestSendGivesUp` | Un server che non risponde non trattiene l'invio |
| `config.TestMail` | Le variabili, i loro default e gli errori |

### Documento OpenAPI (5, scritti)

`documented`, in `documented_test.go`, sta nel client di ogni fixture: ogni risposta che un test riceve deve avere la
route, lo stato e lo schema che il documento le dà, e ogni body che il server ha accettato lo schema della richiesta.
Una route, uno stato o un campo nuovi che il documento non ha fanno quindi fallire il test che li prova.

| Test | Che cosa prova |
| --- | --- |
| `TestOpenAPIHasEveryRoute` | Le route del documento sono quelle del codice, tutte e sole |
| `TestOpenAPIHasTheFieldsOfTheDTOs` | Ogni schema ha i campi del suo DTO, per nome e tipo; obbligatori e nulli come li scrive il server |
| `TestOpenAPIRefs` | Ogni `$ref` esiste, e niente di `components` è inutilizzato |
| `TestOpenAPIIsServed` | `GET /v1/api` dà il documento a chiunque, con la versione del server |
| `TestDocumentedFindsWhatIsWrong` | Il confronto con gli schemi vede ciò che non va |

## Test esistenti che cambiano

Il protocollo nuovo cambia poche cose che i test di oggi osservano. Vanno aggiornati **nella fase che le cambia**,
dicendolo nel commit; il resto deve continuare a passare senza modifiche.

| Fase | Test | Che cosa cambia |
| --- | --- | --- |
| 1 | `TestContentPaginationAndAcknowledgementOutsidePage` | Legge due pagine con `next_since` che avanza: deve seguire `page`, con `next_since` fermo finché `more` è vero |
| 1 | `TestConcurrentNamesAndSpaceTransfer`, e ogni asserzione che legge `deleted` con `since = 0` | Con `since = 0` non arrivano più eliminazioni: leggere da un cursore precedente all'eliminazione |
| 1 | I test che confrontano le revisioni di due account | Le revisioni non ripartono da 1 per ogni account: confrontare l'ordine, non i valori |
| 1 | `TestProjectMovedOntoAnUnknownTwinJoinsIt` | Legge la tombstone del progetto unito: dal cursore del dispositivo che lo aveva, non da 0 |
| 1 | `TestDeleteAccount`, `TestAccountLifecycle` | La `009` rinomina `space_tombstones.owner_id` in `user_id` e aggiunge `sync_counter` |
| 2 | `TestDeleteAccount` | L'elenco delle tabelle che non devono conservare nulla dell'account si allunga a ogni fase: dalla 2, `space_invitations` (un invito fatto e uno accettato) |
| 2 | `TestSpaceLifecycle` | Dove dà per scontato che ogni membership modifichi i metadati: ora solo l'owner |
| 2 | I test che inviano di nuovo un progetto di uno space eliminato | L'ID è noto solo da una tombstone di uno space sparito: `foreign_id`, e un nuovo ID |
| 2 | `TestMigrationRemovesSharing` | La `010` ricrea `space_invitations`, nuova e vuota: si controlla che `pairings` non ci sia e che degli inviti di prima non resti nulla |
| 2 | `TestAccountLifecycle` | L'elenco delle tabelle guadagna `space_invitations` |
| 3 | `TestDeleteAccount`, `TestAccountLifecycle` | Le tabelle guadagnano `notes` e `note_versions`; una nota scritta in uno space altrui resta, senza autore |
| 4 | `TestDeleteAccount`, `TestAccountLifecycle` | Le tabelle guadagnano `tasks`; una task scritta in uno space altrui resta, senza autore |
| 4 | `TestAnInvalidNoteDoesNotStopTheOthers` | Un `data` con `\u0000` o un surrogato spaiato è `invalid` `data`, non un `500` dell'intera richiesta |
| 5 | `TestDeleteAccount` | Il server dei test ha un posto per le immagini; nessuna riga di `blobs` resta con l'account come autore; l'immagine caricata in uno space altrui resta, quella del suo space torna da `UnusedBlobs` |
| 5 | `TestAccountLifecycle` | Le tabelle guadagnano `blobs` e `released_blobs` |
| 2 | `newFixture` | Il server dei test ha `PublicURL`, come quello di `newFixtureWith`: i link d'invito iniziano da lì |
| chiavi | `TestDeleteAccount` | L'account ha una chiave con due permessi; dopo l'eliminazione non ne resta nulla, e la chiave è `401` |
| chiavi | `TestAccountLifecycle` | Le tabelle guadagnano `api_keys` e `api_key_grants` |
| chiavi | `TestCapabilitiesAnnounceSyncAndLimits` | Le capacità annunciano `agent`: chiavi per account, pagina, azioni per tipo |
| OpenAPI | `newFixture`, `newFixtureWith` | Il client del server passa da `documented` |
| password | `TestDeleteAccount` | L'account ha un link per una nuova password; dopo l'eliminazione non ne resta nulla |
| password | `TestAccountLifecycle` | Le tabelle guadagnano `password_resets` |
| chiavi | `cloud.TestDefaultLimits` | `AccountKeys` 20 e `KeyPage` 200 |

## Verifiche oltre i test automatici

Fuori dal perimetro di questo repository, da fare quando l'app parla il protocollo 2:

- **Convergenza**: due client simulati che applicano operazioni casuali e sincronizzano in ordine casuale finiscono
  con gli stessi dati, senza testi persi (al più versioni).
- **Fixture di contratto** (`testdata/sync/`): coppie richiesta/risposta registrate dal server vero, lette dai test
  dell'app e del web.
- **Dispositivo**: `scripts/smoke.py` esteso a note e task; due account su due telefoni nello stesso space; una nota
  da 500 KB; 10.000 task al primo collegamento; modalità aereo durante un giro a più pagine.
