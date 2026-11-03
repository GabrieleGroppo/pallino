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

## Verifica ancora necessaria

Consegna FCM reale: in attesa di configurazione Android e credenziali service account del progetto Firebase dev.
Il mittente è testato con trasporto HTTP finto (payload privo di contenuti e gestione UNREGISTERED); i test DB
coprono la registrazione delle destinazioni e la rimozione al logout. Queste prove non sostituiscono un invio
reale Google → app. Senza configurazione Firebase il dispositivo usa il fallback WorkManager periodico.
