# Sincronizzazione incrementale e push

Piano approvato il 3 novembre 2026, implementazione su `feature/incremental-sync` in pallino e pallino-cloud.
Ordine: 1 backend/protocollo, 2 persistenza e merge app, 3 coordinamento/SSE/WorkManager, 4 FCM incluso nella consegna.
Pallino offrirà in futuro hosting a pagamento e manterrà il backend autonomo.

## Contratto

`POST /v1/sync` sincronizza i progetti. Può ricevere anche gli space, mentre `/v1/spaces/sync` resta disponibile.
La transazione applica creazioni/modifiche space, eliminazioni progetti, progetti, eliminazioni space. Questo
permette trasferimenti prima della cascata; un progetto che esce da uno space eliminato nella stessa richiesta non la
segue mai, e se la destinazione ha già il suo nome vi si unisce (`joined`). Spostando uno space in un altro resta il
progetto già nella destinazione. La risposta include lo snapshot degli space della stessa transazione.
Il client applica prima i parent vivi, poi i progetti, infine le eliminazioni dei parent a fine paginazione.

- `revision`: head dell'account; `next_since`: cursore della pagina effettivamente ricevuta; `more`: altre pagine.
- Ogni record e tombstone ha una revisione; ogni invio ha un `outcome` indipendente dalla pagina.
- Massimo 200 scritture per giro e 500 cambiamenti per pagina. Il client continua per pagine e pendenti.
- `base_revision` riconosce modifiche causali; altrimenti ultima modifica vincente, con clamp al clock server.
- Le creazioni omonime convergono tramite nome normalizzato e alias server stabile; le rinomine in collisione
  restituiscono lo stato corrente e `name_taken`.
- Tombstone conservate, anche per gli space: nessuna potatura/reset nella prima versione.
- Nessuna outbox di tutte le mutazioni, CRDT, broker aggiuntivo o framework generico.

## App

Room 6 aggiunge `project_sync`: ID locale/remoto stabile, istanti, revisione di base e pending. Le modifiche sono
marcate nella stessa transazione dei dati. La risposta applica i dati con DataEditor e aggiorna cursore e bookkeeping
nella stessa transazione. Una modifica locale fatta durante la richiesta rimane pendente.
Il primo collegamento termina il pull prima del push e unisce i progetti omonimi preservando i link locali.
Gli space no: uno space è il suo ID. Con lo stesso ID si uniscono da soli; con lo stesso nome e ID diversi restano
separati, uno prende un numero anche sul server e l'utente sceglie se tenerli entrambi o unirli (`docs/MVVM.md`).
L'identità di sync usa server e ID immutabile dell'account, conservato nel session vault; i vecchi vault vengono
riallineati al successivo aggiornamento del profilo/login. Cambio account, erase e restore azzerano lo stato di sync.

Con `sync.project_icons` in `GET /v1/capabilities`, il campo `icon` segue il progetto in `POST /v1/sync`.
Room ricorda il supporto per l'account in `meta` per mettere in coda anche un cambio di sola icona offline.
La chiave vuota toglie l'icona. Un campo assente o `null` lascia la scelta locale. Una chiave valida che l'app
ancora non conosce resta nel progetto e viene mostrata come cartella. In caso di conflitto nome e icona seguono
la stessa revisione. L'attivazione non riavvolge il cursore né rimanda in blocco i progetti già sincronizzati.
Senza questa capacità il client omette il campo, anche con il protocollo 2.

Il motore è `CloudContentSyncRepository`; `ContentSyncRepository` estende il contratto space per conservare i
chiamanti esistenti. `KeepInSync` coordina apertura, login, cambiamenti locali, revisione SSE e ritorno della rete.
`KeepSpacesInSync` resta soltanto un alias di compatibilità. Il motore serializza anche gli accessi dei worker.
SSE porta la revisione; heartbeat server 25 secondi e timeout client 60 secondi.

WorkManager accoda lavoro quando ci sono pendenti. `SyncWorker` usa lo stesso motore con rete connessa e backoff.
Dal 17 novembre 2026 il controllo periodico è ogni 30 minuti (`KeepInSync.PERIOD`) e resta attivo anche con le push
registrate: una push che non arriva non lascia più il telefono fermo. Aspetta rete e batteria non scarica; Android
può rimandarlo. Nessuna garanzia di aggiornamento al secondo.

Il controllo (`KeepInSync.once`, usato anche da una push e dall'app che torna in primo piano) chiede prima
all'account la sua revisione (`ContentSyncRepository.check`, `POST /v1/sync` con il solo `since`): se è quella del
cursore e qui nulla aspetta di essere inviato, finisce lì, con una richiesta e nessuna scrittura. Solo altrimenti
parte il sync. Il motore conosce sessione, API, eventi e store per interfaccia; i DTO restano in `remote`.
Ciò che viene dopo (protocollo 2, condivisione, note, task, immagini) è in `docs/CLOUD-PLAN.md`.

Dal 17 novembre anche le note (fase 3 di `docs/CLOUD-PLAN.md`), con la cronologia dei testi sul server, le task
(fase 4: `task_sync`, Room 14) e le immagini delle note (fase 5: `blob_sync`, Room 15, caricate e scaricate fuori dal
giro da `BlobWorker`).

Dal 24 dicembre due testi della stessa nota, cambiati qui e sull'account a partire dallo stesso, si uniscono
(`mergeNoteWords`, nel core condiviso), su Android e sul web. `note_sync.text_base` (Room 18) tiene titolo e testo da cui
la modifica è partita, finché aspetta di essere inviata. Un testo che cambia una nota già sull'account parte dopo aver
chiesto che cosa c'è di nuovo (una richiesta in più), così il server lo riceve come fatto da chi ha visto il suo. Se il
testo di partenza non è noto (righe di prima della 18, account ripristinato) resta l'ultimo dei due: la revisione di base
non sale per un testo che qui non è stato preso, e il server conserva l'altro nella cronologia.
Lo stesso vale per il resto della nota (spazio, progetto, tag, in evidenza): chi cambia solo il testo non lo segna come
cambiato, così una nota messa in evidenza altrove lo resta, e se è cambiato in due posti vince l'ultimo.

Contro il server di pallino-cloud `dev` del 17 novembre (protocollo 2, space condivisi, note): `CloudServerSyncTest`
con `TEST_CLOUD_URL`. Il motore rimanda il `page` di un giro a più pagine, ignora le eliminazioni che non sono di
progetti, e uno space condiviso da un altro account tiene il suo nome quando qui ce n'è uno uguale.

## Firebase

Il progetto dev è `pallino-dev`; prod sarà separato. Il progetto potrà essere trasferito in una futura Organization.

- `play`: Firebase Messaging, inizializzato solo dopo login e verifica della capacità del server.
- `foss`: nessuna dipendenza Firebase; sincronizzazione via apertura, SSE e WorkManager.
- Build Play con `-PfirebaseConfig=/percorso/google-services.json` oppure `PALLINO_FIREBASE_CONFIG`. Sul proprio
  computer conviene `firebaseConfig=/percorso/assoluto` in `~/.gradle/gradle.properties`, valido anche per Android
  Studio. Il plugin `google-services` non è usato: il file non va in `app/` e i passaggi Gradle della console si saltano.
- Il JSON deve contenere l'app Android con applicationId **it.gabrielegroppo.pallino**, non il namespace Kotlin.
- Senza configurazione il build riesce e usa il recupero periodico; non viene creato un progetto fittizio.
- Il backend annuncia `push_project_id` in `/v1/capabilities`; deve coincidere col progetto del client.
- Il client registra il token in `/v1/devices/me`; le destinazioni appartengono alla sessione e vengono rimosse al logout.
- `onMessageReceived` accoda il normale worker. Payload solo `changed` e `revision`, mai contenuti.
- Le credenziali private del service account stanno soltanto sul backend, configurate con `FCM_CREDENTIALS_FILE`.

Il backend senza Firebase funziona. Push per server autonomi tramite un inoltro centrale ufficiale sono rinviate;
nessuna credenziale del progetto ufficiale va distribuita ai gestori di altri server.

## Verifica e lavoro successivo

Prove sul dispositivo: `scripts/device.py` e `scripts/second_device.py` (un altro telefono sull'account, via API).
`scripts/check.sh`: test Play, lint Play, build FOSS. Build installabile: `:app:assemblePlayDebug`, APK in
`app/build/outputs/apk/play/debug/app-play-debug.apk`. Per FOSS usare `:app:assembleFossDebug`.
Backend: `go vet ./...` e `go test -race -count=1 ./...` con TEST_DATABASE_URL su PostgreSQL reale.
Provare sul solo AVD Pixel_10; distinguere test del mittente con trasporto finto dalla consegna FCM reale.

La consegna sincronizzava space e progetti; note, task, immagini e condivisione sono venuti dopo (CLOUD-PLAN). Pagamenti, potatura/reset e inoltro push per
terzi restano successivi. Prima della pubblicazione configurare Firebase prod e i segreti CI. La consegna FCM reale
è verificata sul progetto dev: esito in `docs/SYNC-VERIFICATION.md` di pallino-cloud.

## Esito delle verifiche locali

453 test Android passati, lint senza errori (15 avvisi), build Play/FOSS riuscite. Su Pixel_10 verificati
creazione dall'app, rinomina via API ricevuta dal menu già aperto e invio di un progetto creato offline al
ritorno della rete, mentre l'app era in background. Nessun crash. Report completo e dati lasciati:
`pallino-cloud/docs/SYNC-VERIFICATION.md`.

La pipeline APK legge opzionalmente PALLINO_FIREBASE_CONFIG_DEV o PALLINO_FIREBASE_CONFIG_PROD dai secret
GitHub, senza stampare il JSON. Le credenziali del service account non appartengono al build Android.

La registrazione Firebase corrente deve riferire **it.gabrielegroppo.pallino**. Se nel progetto esiste già una
registrazione Android com.gabriele.taskapp o com.gabriele.pallino, aggiungere una nuova app Android nello stesso progetto e scaricare
il suo google-services.json; non serve creare un altro progetto Firebase. Il rapporto della prova precedente
si riferisce all'APK con il vecchio identificativo.
