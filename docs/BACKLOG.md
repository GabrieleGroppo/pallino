# Backlog

In ordine di priorità, pesando accoppiamento (ciò che riferisce altro viene dopo), criticità e difficoltà. Fatti:
account, sessioni con refresh rotanti, space sincronizzati (`POST /v1/spaces/sync`, ultima modifica vincente,
tracce delle eliminazioni, SSE), eliminazione dell'account (`POST /v1/users/me/delete`, cascata in `006`), DTO al
confine HTTP. Il lato app è nel `docs/BACKLOG.md` di pallino.

## Contenuti e sincronizzazione

1. **Sincronizzazione incrementale, partendo dai progetti.** Gli space mandano ogni volta lo stato completo (sono
   al massimo 5); note e task richiedono delta.
   - Una `revision` per account che cresce a ogni scrittura; righe e tracce salvano la revisione del loro ultimo
     cambiamento.
   - `POST /v1/sync`:
     - richiesta: `{since, changes:{projects,notes,tasks}, deleted:{…}}`;
     - risposta: `{revision, changes da since, deleted da since, rejected}`.
   - Un solo endpoint e una sola transazione per tutte le collezioni, in ordine di dipendenza (progetti → note →
     task; eliminazioni al contrario), così le chiavi esterne reggono anche per contenuti creati offline insieme.
   - Le regole sono quelle degli space: ultima modifica vincente, clamp all'orologio del DB, ID del client,
     `rejected`.
   - Le tabelle riferiscono space e utente con `ON DELETE CASCADE`.
   - Lotti e paginazione per i volumi.
   - Gli space possono passare all'endpoint generico più avanti.
2. **Note** (dipendono da space e progetto). Da decidere: una copia in conflitto quando lo stesso corpo è cambiato
   su due dispositivi, invece di perderne uno.
3. **Task** (dipendono da space, progetto, nota, task padre). Ricorrenza e abitudine come valori opachi; i contatori
   dell'abitudine sono il punto debole dell'ultima modifica vincente.
4. **Deploy dev.**
   - Host, dominio, TLS, credenziali e segreti, distribuzione nella pipeline.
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
8. **Space condivisi (rinviati).**
   - Inviti tramite link/QR con confronto del codice e approvazione dell'owner, membri con account o autonomi,
     recupero, gestione e uscita dei membri.
   - Già implementati e poi rimossi: proposta, questioni aperte e passi per reintrodurli sono in
     [proposals/shared-spaces.md](proposals/shared-spaces.md); il codice è nel commit `a3bc9b7`.
   - Richiedono contenuti sincronizzati e autorizzazione per space su ogni collezione.
   - Con la condivisione arriva anche il trasferimento della proprietà degli space.

## Account

9. **Recupero dell'account** (dopo l'email).
10. **Passkey / WebAuthn.**
    - Registrazione della passkey dopo un'autenticazione recente; accesso con user verification obbligatoria.
    - Challenge persistenti, a scadenza e monouso; credenziali pubbliche, revoca, gestione di più dispositivi.
    - Valutare e approvare la libreria al momento dell'implementazione.
    - Per Android: dominio HTTPS, RP ID, origin delle firme effettive e Digital Asset Links.
    - Le tabelle dedicate verranno introdotte solo allora.
11. **App Android**: login con username (l'API lo supporta) e più account o server sullo stesso telefono.

## Operatività e pulizia

12. **Pulizia del codice.** Quando le vecchie sessioni saranno scadute (24 ore dalle ultime emesse prima di `002`),
    rimuovere il percorso legacy `user_sessions` insieme a `CreateUser`, `UpdateProfile` e `CreateSession`.
13. **Modello dati.** Calcolare le scadenze dei token con l'orologio del database; un limite configurabile di space
    per account con registrazione aperta.
14. **Compose con Podman.**
    - `podman-compose up --wait` resta in attesa del container `migrate`, che termina subito.
    - `up --build` non ricrea i container già avviati.
    - Documentare o adattare il `compose.yaml`.
15. **Scala e operatività.** Misurare la contesa del lock transazionale comune prima di introdurre lock per
    space/sessione, metriche dedicate o un broker.
