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
   - **App web**: Pallino Web (`web/`) sincronizza spazi, progetti, note e task con le regole dell'app Android, e il server la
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
   - Il server manda email via SMTP (`SMTP_HOST`) e chi ha dimenticato la password la recupera con un link (API.md,
     «Password dimenticata»; DEPLOY.md, «Email»): implementato e provato.
   - Restano la verifica dell'indirizzo alla registrazione e il cambio email verificato. Prima del deploy pubblico.
6. **Protezione accessi distribuita.** Prima di esporre più repliche configurare limiti all'edge e proxy fidati. Il
   limite attuale è per processo e IP remoto. Prima del deploy pubblico.
7. **Persone e ordine degli space** nel record dello space (`/v1/spaces/sync`); **luoghi** come lista per account.
   Poco critici: l'app ricrea le persone dalle task.
8. **Oltre la prima condivisione.** Gli space condivisi con membri con account sono al punto 2. Restano: il
   flusso con codice di confronto e approvazione dell'owner, i membri senza account e il loro recupero
   ([proposals/shared-spaces.md](proposals/shared-spaces.md), codice nel commit `a3bc9b7`), un ruolo di sola
   lettura e il trasferimento della proprietà degli space.

9. **Server MCP e chiavi API.** `POST /mcp` c'è (API.md, «Server MCP»), con una chiave nell'intestazione. Manca
   **OAuth**, che serve ai client a cui si può dare solo un URL (claude.ai senza «Request headers»): registrazione del
   client, pagina di consenso con la scelta di space e permessi, token con rinnovo e revoca. Da decidere anche:
   - la gestione delle chiavi nell'app e nel web (elenco, permessi per space, revoca);
   - come cambiare un pezzo di una nota: `POST /v1/agent/notes/{note}/edits` con
     `{"edits": [{"old", "new"}], "revision"}`, ogni `old` presente una volta sola, tutte o nessuna; `409` se il testo è
     cambiato. Senza, l'AI rimanda la nota intera per una cella di tabella, e ogni volta ne nasce una versione intera;
   - se una chiave debba poter leggere le versioni delle note, e leggere e aggiungere le immagini (servono per «creami
     una nota da queste slide»);
   - se completare una ricorrente debba mostrarla fatta fino alla data successiva, con un risveglio lato server,
     invece di riportarla subito alla prossima occorrenza come fa l'app: chiederebbe al server il fuso dell'utente;
   - se tenere traccia, nelle versioni o in `updated_by`, di quale chiave ha scritto.

10. **Script Lua.** Automazioni che un account salva sul server e che il server sveglia quando qualcosa cambia, a un
    orario o a mano, per leggere e scrivere progetti, note e task con i permessi e le regole delle chiavi API. Proposta,
    con contratti Go, fasi e decisioni da prendere, in [proposals/scripts.md](proposals/scripts.md).

11. **Link pubblico a una nota, in sola lettura** (chiesto il 22 dicembre 2026). Chi ha il link vede la nota come
    pagina, senza account; il link si accende, si spegne e può scadere. Proposta, da confermare:
    - **Tabella `note_links`**: nota, chi l'ha creato, impronta SHA-256 del segreto, `enabled`, `expires_at` o null,
      `created_at`. Al massimo un link per nota. Sparisce con la nota.
    - **Con la sessione**: `GET`, `PUT` (`{"enabled", "expires_at"}`) e `DELETE` su `/v1/notes/{note}/link`;
      `POST …/link/renew` dà un segreto nuovo, e quello di prima smette di valere. Può farlo chi può modificare la nota;
      tutti i membri dello space vedono che il link c'è. Le chiavi API no.
    - **Senza account**: `GET /v1/public/note` e `GET /v1/public/note/images/{sha256}`, con il segreto in un header.
      Rispondono titolo, testo, ora della modifica e le sole immagini che il testo mostra; mai lo space, i membri,
      l'autore, i tag o le versioni. Link spento, scaduto, sbagliato o nota eliminata: sempre lo stesso `404`. Limite di
      richieste per IP, `Cache-Control: no-store`.
    - **La pagina** è `PUBLIC_URL/s#<segreto>`, disegnata da Pallino Web con gli stessi moduli dell'app: un secondo
      interprete Markdown in Go darebbe pagine diverse, e un HTML fatto dal server sarebbe un posto in più dove far
      entrare script. Il segreto sta dopo il `#`, come per gli inviti, quindi non finisce nei log. `X-Robots-Tag: noindex`
      e `Referrer-Policy: no-referrer`.
    - **Che cosa vede chi apre**: la nota com'è in quel momento, non una copia. Le task (`[[ts:…]]`) sono to-do con il
      titolo scritto nella nota.
    - `/v1/capabilities` lo annuncia (`note_links`): un client lo offre solo se c'è. Prima il server, poi la web app.
    - **Da decidere**: se il segreto si possa rileggere dopo averlo creato. Con la sola impronta no, e per ricopiare il
      link serve rinnovarlo; tenerlo leggibile è più comodo, ma chi legge il database legge anche le note. Proposta: solo
      l'impronta, e chi crea il link se lo tiene sul suo dispositivo.
    - Dopo: password sul link, link a un progetto intero, commenti.

## Account

12. **Recupero dell'account.** Con l'email c'è (punto 5). Resta il caso di chi non ha più accesso alla casella.
13. **Passkey / WebAuthn.** Il prossimo passo sugli accessi (deciso il 26 dicembre 2026), accanto alla password, che resta con
    il suo recupero. L'accesso con Google è stato valutato e scartato.
    - Registrazione della passkey dopo un'autenticazione recente; accesso con user verification obbligatoria.
    - Challenge persistenti, a scadenza e monouso; credenziali pubbliche, revoca, gestione di più dispositivi.
    - Valutare e approvare la libreria al momento dell'implementazione.
    - Per Android: dominio HTTPS, RP ID, origin delle firme effettive e Digital Asset Links.
    - Le tabelle dedicate verranno introdotte solo allora.
14. **App Android**: login con username (l'API lo supporta) e più account o server sullo stesso telefono.

## Operatività e pulizia

15. **Pulizia del codice.** Quando le vecchie sessioni saranno scadute (24 ore dalle ultime emesse prima di `002`),
    rimuovere il percorso legacy `user_sessions` insieme a `CreateUser`, `UpdateProfile` e `CreateSession`.
16. **Modello dati.** Calcolare le scadenze dei token con l'orologio del database; un limite configurabile di space
    per account con registrazione aperta.
17. **Compose con Podman.**
    - `podman-compose up --wait` resta in attesa del container `migrate`, che termina subito.
    - `up --build` non ricrea i container già avviati.
    - Documentare o adattare il `compose.yaml`.
18. **Scala e operatività.** Misurare la contesa del lock transazionale comune prima di introdurre lock per
    space/sessione, metriche dedicate o un broker.
