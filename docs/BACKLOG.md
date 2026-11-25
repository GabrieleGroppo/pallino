# Backlog

In ordine di priorità, pesando accoppiamento (ciò che riferisce altro viene dopo), criticità e difficoltà. Fatti:
account, sessioni con refresh rotanti, space sincronizzati (`POST /v1/spaces/sync`, ultima modifica vincente,
tracce delle eliminazioni, SSE), eliminazione dell'account (`POST /v1/users/me/delete`, cascata in `006`), DTO al
confine HTTP. Il lato app è nel `docs/BACKLOG.md` di pallino.

## Contenuti e sincronizzazione

1. **Sync incrementale e progetti: implementazione presente.** Cursore distinto dalla revisione dell'account,
   esiti indipendenti dalle pagine, unione dei progetti omonimi, trasferimenti prima delle eliminazioni space,
   tombstone conservate, SSE per account e mittente FCM opzionale. Test PostgreSQL con race detector e consegna
   FCM reale sul progetto dev verificati (`docs/SYNC-VERIFICATION.md`).

2. **Space condivisi, note, task, versioni e immagini: scheletro presente, da implementare.** Contratto in
   [API.md](API.md), responsabilità dei file in [architecture.md](architecture.md), cinque fasi in
   [IMPLEMENTING.md](IMPLEMENTING.md): protocollo, condivisione, note e versioni, task, immagini. Ogni comportamento
   ha già il suo test, saltato, con la descrizione ([TESTS.md](TESTS.md)).
   - Sul testo delle note vince l'ultima modifica e il server conserva le versioni.
   - I contatori dell'abitudine restano il punto debole dell'ultima modifica vincente sulle task.
   - **App web**: pallino-web sincronizza spazi, progetti, note e task con le regole dell'app Android, e il server la
     serve dalla propria origine (`WEB_DIR`, README «App web»), anche sulla macchina della release (DEPLOY.md, «App web»).
     Restano, lato web, il caricamento delle immagini e il QR degli inviti.
3. **Fixture di contratto** (`testdata/sync/`), registrate dal server vero e lette dai test dell'app e del web, e
   prova di convergenza fra due client simulati: dopo le fasi 3 e 4.
4. **Deploy dev.**
   - Host, dominio, TLS (reverse proxy davanti a `127.0.0.1:8080`) e backup dei volumi. Chi porta ogni release
     sull'host c'è: doco-cd guarda `main` e avvia `deploy/compose.yaml`, `migrate` prima della nuova API
     ([DEPLOY.md](DEPLOY.md)).
   - Può procedere in parallelo ai punti 2-3; serve per provare il sync fra telefoni veri (oggi solo l'emulatore
     raggiunge il server di sviluppo).
5. **Email.**
   - Integrazione del mail server, verifica dell'indirizzo, cambio email verificato.
   - Reset della password con token casuali conservati come digest, monouso e a scadenza.
   - Risposte uniformi per evitare l'enumerazione degli account.
   - Prima del deploy pubblico.
6. **Protezione accessi distribuita.** Prima di esporre più repliche configurare limiti all'edge e proxy fidati. Il
   limite attuale è per processo e IP remoto. Prima del deploy pubblico.
7. **Persone e ordine degli space** nel record dello space (`/v1/spaces/sync`); **luoghi** come lista per account.
   Poco critici: l'app ricrea le persone dalle task.
8. **Oltre la prima condivisione.** Gli space condivisi con membri con account sono al punto 2. Restano: il
   flusso con codice di confronto e approvazione dell'owner, i membri senza account e il loro recupero
   ([proposals/shared-spaces.md](proposals/shared-spaces.md), codice nel commit `a3bc9b7`), un ruolo di sola
   lettura e il trasferimento della proprietà degli space.

9. **Server MCP sulle chiavi API.** Le chiavi e le route `/v1/agent/…` ci sono (API.md, «Chiavi API»). Manca il
   server MCP che le espone come tool: `POST /mcp` in questo server (Streamable HTTP senza stato, nessuna
   dipendenza nuova) o un processo a parte che chiama le route con la chiave. Da decidere anche:
   - la gestione delle chiavi nell'app e nel web (elenco, permessi per space, revoca);
   - se una chiave debba poter leggere le versioni delle note e le immagini;
   - se completare una ricorrente debba mostrarla fatta fino alla data successiva, con un risveglio lato server,
     invece di riportarla subito alla prossima occorrenza come fa l'app: chiederebbe al server il fuso dell'utente;
   - se tenere traccia, nelle versioni o in `updated_by`, di quale chiave ha scritto.

10. **Script Lua.** Automazioni che un account salva sul server e che il server sveglia quando qualcosa cambia, a un
    orario o a mano, per leggere e scrivere progetti, note e task con i permessi e le regole delle chiavi API. Proposta,
    con contratti Go, fasi e decisioni da prendere, in [proposals/scripts.md](proposals/scripts.md).

## Account

10. **Recupero dell'account** (dopo l'email).
11. **Passkey / WebAuthn.**
    - Registrazione della passkey dopo un'autenticazione recente; accesso con user verification obbligatoria.
    - Challenge persistenti, a scadenza e monouso; credenziali pubbliche, revoca, gestione di più dispositivi.
    - Valutare e approvare la libreria al momento dell'implementazione.
    - Per Android: dominio HTTPS, RP ID, origin delle firme effettive e Digital Asset Links.
    - Le tabelle dedicate verranno introdotte solo allora.
12. **App Android**: login con username (l'API lo supporta) e più account o server sullo stesso telefono.

## Operatività e pulizia

13. **Pulizia del codice.** Quando le vecchie sessioni saranno scadute (24 ore dalle ultime emesse prima di `002`),
    rimuovere il percorso legacy `user_sessions` insieme a `CreateUser`, `UpdateProfile` e `CreateSession`.
14. **Modello dati.** Calcolare le scadenze dei token con l'orologio del database; un limite configurabile di space
    per account con registrazione aperta.
15. **Compose con Podman.**
    - `podman-compose up --wait` resta in attesa del container `migrate`, che termina subito.
    - `up --build` non ricrea i container già avviati.
    - Documentare o adattare il `compose.yaml`.
16. **Scala e operatività.** Misurare la contesa del lock transazionale comune prima di introdurre lock per
    space/sessione, metriche dedicate o un broker.
