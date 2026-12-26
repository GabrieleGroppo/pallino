# Verifica sync incrementale — 3 novembre 2026

Branch feature/incremental-sync in pallino-cloud e pallino.

- Backend: go test -race -count=1 ./... con PostgreSQL locale, schemi temporanei isolati; passati.
- go vet ./...; passato.
- Android: 453 test unitari/Robolectric passati; lint Play senza errori (15 avvisi); APK Play e FOSS compilati.
- Emulatore: AVD Pixel_10, emulator-5554, servizi Google presenti. Build Play debug 0.14-beta, versionCode 18.
- Installazione aggiornata sopra la build precedente, senza cancellare il database.
- Backend di sviluppo ricreato con migrazione 007 applicata.

## Prova sul dispositivo

Login al backend http://10.0.2.2:8080 con account locale di test sync-c51be536@example.test.
Creata nell'app la task “Verify sync” con progetto “Device check”: il progetto è arrivato al server.
Rinominato tramite API in “Server check”: il menu progetti già aperto si è aggiornato tramite SSE.
Disabilitati Wi-Fi e rete mobile sull'emulatore, creata “Offline sync” con progetto “Offline check” e
messa l'app in background. JobScheduler mostrava il SyncWorker in attesa di CONNECTIVITY. Al ripristino della
rete, il progetto è arrivato al server senza riaprire l'app. Il buffer crash era vuoto.

## Dati lasciati

Sul Pixel_10: account di test connesso, due task locali (“Verify sync”, “Offline sync”), progetti
“Server check” e “Offline check”. Conservati gli space preesistenti Personal, Live office e
Rotaract after renewal. Sul server l'account di test ha i tre space e i due progetti; task e note non sono
ancora sincronizzate. La rete dell'emulatore è stata ripristinata. Nessun telefono fisico usato.

## Consegna FCM reale — 4 novembre 2026

Progetto Firebase `pallino-dev`, backend locale con `FCM_CREDENTIALS_FILE`, build Play debug 0.14-beta (18) con
package `it.gabrielegroppo.pallino`, AVD Pixel_10 con servizi Google e nessun account Google sul dispositivo.

Dopo il login l'app ha inizializzato Firebase e il token è arrivato in `push_devices`. Con il processo chiuso da
`am kill` (non `force-stop`), un progetto creato via API da un'altra sessione ha fatto avviare il processo dopo
2,7 s, per il broadcast `FirebaseInstanceIdReceiver`: `PallinoMessagingService` ha ricevuto l'avviso, è partito
`SyncWorker` e il progetto è comparso nel database Room. L'eliminazione via API è arrivata con una seconda push a
processo già attivo: worker riuscito e progetto rimosso dal telefono. Nessun avviso nel log dell'API.

Ripetuta sull'AVD Pixel_10a, senza altri client sul dispositivo: a freddo di nuovo 2,7 s, con worker riuscito. In
Doze forzato (`deviceidle force-idle`, schermo spento, processo chiuso) l'avviso non è arrivato per 93 s ed è
arrivato entro 1 s dal passaggio a `IDLE_MAINTENANCE`, con il progetto nel database del telefono: con priorità
`normal` il ritardo è atteso e l'avviso non va perso. Al logout il token sparisce da `push_devices`.

Non è provato il Doze naturale su un telefono fisico, dove le finestre di manutenzione possono distare ore. Il
mittente è testato anche con trasporto HTTP finto (payload privo di contenuti e gestione UNREGISTERED). Senza
configurazione Firebase il dispositivo usa il fallback WorkManager periodico.
