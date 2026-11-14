# Architettura del backend

Il servizio mantiene HTTP con `net/http`, SQL esplicito con `database/sql` e
`pgx`, password Argon2id. Nessun ORM, framework HTTP o message broker.
Le dipendenze dirette rimangono pgx/v5 e golang.org/x/crypto.

## Account, space e sessioni

`users` conserva account con username univoco canonico, email normalizzata,
nome, cognome e hash password.

Eliminare un account (`POST /v1/users/me/delete`) elimina in cascata tutto ciò che gli appartiene: i suoi space e le
loro membership, le sue membership, le sessioni con i refresh token, le tracce delle eliminazioni (`006`). Ogni nuova
tabella di contenuto riferisce space o utente con `ON DELETE CASCADE`. Con la condivisione andrà deciso il
trasferimento della proprietà; oggi gli space hanno un solo owner.

`spaces` contiene metadati, versione e `updated_at`, l'istante dell'ultima modifica
usato dalla sincronizzazione. `space_tombstones` conserva la traccia
degli space eliminati (ID, owner, istante), così i dispositivi che li hanno ancora
ricevono l'eliminazione invece di ricaricarli. Ogni space ha esattamente una membership
(`space_memberships`) con ruolo `owner`, creata insieme allo space per l'account
che lo crea. Elenco, lettura e autorizzazione passano sempre da questa membership:
la modifica è permessa a qualsiasi membership, l'eliminazione solo al ruolo
`owner`. Oggi esiste solo l'owner; il modello è predisposto per la condivisione
(vedere sotto). Le persone nominali dell'app non diventano account. Ordinamento
e preferenze restano locali.

`auth_sessions` appartiene sempre a un account (`user_id`). Ogni sessione ha un
access token da 15 minuti e refresh da 90 giorni rinnovabili.
`refresh_tokens` conserva i digest dei token correnti e di quelli consumati
negli ultimi 90 giorni, permettendo di rilevare il riutilizzo. Il rinnovo
scorrevole può tenere viva una sessione indefinitamente, quindi la pulizia oraria
elimina i consumati più vecchi.
Rotazione e revoca operano sulla sessione intera, senza influire sulle altre.
`user_sessions` resta per compatibilità con i vecchi token fino a scadenza.

Le password usano Argon2id con salt distinto; parametri e limiti restano quelli
del bootstrap (64 MiB, tre iterazioni, parallelismo uno). I token hanno 256 bit
di entropia; si conservano solo digest SHA-256. Gli username sono etichette, non
prove d'identità.

## Condivisione (rinviata)

Inviti tramite link/QR, confronto di un codice, approvazione dell'owner,
membership autonome senza account e recupero erano implementati e sono stati
rinviati. La [proposta](proposals/shared-spaces.md) descrive modello, contratto
e passi per reintrodurli; il codice è recuperabile dal commit indicato lì.
La migrazione `004_owner_only_spaces.sql` ha rimosso le tabelle `space_invitations`
e `pairings` e le sessioni di membership, lasciando invariati ruolo e vincoli
delle membership: una sola `owner` per space, unicità per account.

## Transazioni, eventi e struttura

Le scritture sugli space e le revoche/rotazioni acquisiscono un advisory lock
transazionale comune. Questo serializza le modifiche agli space con login,
refresh, logout e cambi password, così una scrittura in corso non sfugge a una
revoca. Le letture (elenco e singolo space) non lo prendono: verificano
autorizzazione e dati in un'unica transazione read-only `REPEATABLE READ`. Una
lettura concorrente a una revoca equivale quindi a una lettura servita subito
prima, e i controlli periodici SSE non competono con le scritture. È una scelta iniziale adatta a
installazioni piccole, con un limite di throughput esplicito; prima di scalare
valutare lock per sessione/space mantenendo l'ordine di acquisizione.
Non eseguire hashing costoso o chiamate esterne dentro il lock.

`internal/cloud` definisce modelli e comandi indipendenti da HTTP, senza JSON.
Il contratto HTTP sta nei DTO di `internal/httpapi/dto.go`: gli handler decodificano
le richieste in DTO, li convertono in comandi tipizzati, validano il protocollo e
rispondono convertendo i risultati in DTO. Contratto e modello salvato possono
così cambiare separatamente; `internal/postgres`
verifica autorizzazioni nello stesso confine transazionale dell'operazione.
`internal/auth` mantiene primitive password/token e account.

La sincronizzazione (`spaces.sync`) è una scrittura come le altre: nella stessa
transazione con lock confronta ogni space ricevuto con quello del server e tiene
il più recente (last write wins). Gli istanti del client sono limitati all'orologio
del database. Gli ID già usati da un altro account vengono rifiutati senza toccarli.
La regola resta per space: non ci sono merge di campi né storico.

Ogni modifica a uno space esegue `pg_notify` nella transazione; un sync che non
cambia nulla non notifica.
Il listener usa una connessione pgx diretta e riconnette con backoff; gli avvisi
risvegliano i gestori SSE. Il gestore rilegge lo snapshot autorizzato e confronta
il suo digest: nessun evento per modifiche a space di altri account. Un controllo
periodico copre avvisi persi e revoche di sessione. Gli eventi non sono uno storico
né un protocollo incrementale: il client rilegge sempre lo snapshot all'avvio e
alla riconnessione. Non serve un broker per questo livello di carico.

`cmd/api`, `cmd/migrate` e `cmd/create-user` sono eseguibili separati.
Le migrazioni SQL sono incorporate, applicate in ordine in transazione con lock
e checksum. L'API non modifica lo schema. I test DB usano schemi temporanei
isolati, compresa la verifica di aggiornamento dallo schema precedente.

## Limiti del rilascio

Vedere [contratto API](API.md) per campi, scadenze, codici errore e limiti.
Nessuna condivisione degli space, sincronizzazione di note e task o federazione
in questo rilascio; le push FCM sono opzionali (sezione seguente). La verifica email e il reset
password restano futuri. Prima di più repliche esposte configurare limiti
condivisi all'edge: quelli applicativi sono per processo e IP remoto.


## Progetti, revisioni e push

La migrazione 007 aggiunge progetti, tombstone dei contenuti, alias delle creazioni omonime e dispositivi push.
`POST /v1/sync` sincronizza progetti e, quando presenti nella richiesta, space nella stessa transazione. Il
lock esistente ordina le revisioni; `next_since` distingue il cursore della pagina dall'head dell'account.
Gli esiti delle scritture sono indipendenti dal pull. Eliminare uno space registra prima le cancellazioni dei
progetti; un trasferimento incluso nello stesso giro è applicato prima della cancellazione del parent.

Le tombstone degli space e dei contenuti sono conservate: il reset esiste (sotto), la loro potatura no.

La migrazione 008 dà a ogni account una `sync_epoch`. `POST /v1/sync` la restituisce e, se il client la manda,
la confronta: epoca diversa, cursore o base oltre la revisione dell'account producono `409 reset_required`
invece di un errore senza uscita. Il server non può sapere di essere stato ripristinato da un backup: lo dice
l'operatore con `migrate rotate-epochs`. Un record non valido riceve un esito `invalid` e non ferma la richiesta.
Le notifiche PostgreSQL portano schema, account e revisione; SSE legge soltanto la revisione, con fallback a
25 secondi. Le revoche svegliano anche gli stream locali, oltre a notificare le altre istanze.

`internal/push` è opzionale: con FCM_CREDENTIALS_FILE usa OAuth con service account e FCM HTTP v1. Il mittente
ascolta gli avvisi dopo il commit, accorpa i cambiamenti per circa due secondi e riprova gli invii falliti al
controllo successivo; un cambiamento arrivato durante un giro di invii avvia subito il successivo. Non usa il lock SQL durante le chiamate esterne. Dopo un riavvio può rinviare avvisi:
il client li tratta come suggerimenti idempotenti. Non è una coda durevole delle singole notifiche.
I contenuti non passano da FCM. Senza credenziali il backend resta funzionante e annuncia push disabilitate.
