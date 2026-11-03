# Backlog

- **Space condivisi (rinviati).** Inviti tramite link/QR con confronto del codice
  e approvazione dell'owner, membri con account o autonomi, recupero, gestione e
  uscita dei membri. Già implementati e poi rimossi: la proposta completa, le
  questioni aperte e i passi per reintrodurli sono in
  [proposals/shared-spaces.md](proposals/shared-spaces.md); il codice è nel commit
  `a3bc9b7`. Il modello attuale a membership owner è già predisposto.
- **Passkey / WebAuthn (priorità futura).** Registrazione della passkey dopo
  autenticazione recente, accesso con user verification obbligatoria, challenge
  persistenti a scadenza e monouso, credenziali pubbliche, revoca e gestione di più
  dispositivi. Valutare e approvare la libreria al momento dell'implementazione.
  Per Android configurare dominio HTTPS, RP ID, origin delle firme effettive e
  Digital Asset Links. Le tabelle dedicate verranno introdotte solo allora.
- **Email.** Integrazione mail server, verifica dell'indirizzo, cambio email
  verificato e reset password con token casuali conservati come digest,
  monouso e a scadenza. Risposte uniformi per evitare enumerazione account.
- **Deploy dev.** Definire host, dominio, TLS, credenziali/segreti e modalità di
  distribuzione; aggiungere il deploy alla pipeline quando disponibili.
- **Protezione accessi distribuita.** Prima di esporre più repliche configurare
  limiti all'edge e proxy fidati. Il limite attuale è per processo e IP remoto.
- **App Android.** L'integrazione usa refresh serializzati per sessione,
  `POST /v1/spaces/sync` e SSE con credenziali nel Keystore. Restano il login
  con username e più account o server sullo stesso telefono.
- **Contenuti degli space.** Definire API e sincronizzazione offline di note,
  task, progetti e meeting, sul modello di `POST /v1/spaces/sync` (ultima
  modifica vincente, tracce delle eliminazioni); mantenere il comportamento
  offline esistente. Ordine degli space e persone restano locali per ora.
- **Scala e operatività.** Misurare contesa del lock transazionale comune prima
  di introdurre lock per space/sessione, metriche dedicate o un broker.
- **Gestione account.** Recupero dell'account. Il trasferimento della proprietà
  degli space arriverà con la condivisione.
- **Modello dati.** Calcolare le scadenze dei token con l'orologio del database.
  Definire le regole `ON DELETE` per la futura cancellazione account e un limite
  configurabile di space per account con registrazione aperta.
- **Pulizia del codice.** Quando le vecchie sessioni saranno scadute, rimuovere il
  percorso legacy `user_sessions` insieme a `CreateUser`, `UpdateProfile` e
  `CreateSession`.
