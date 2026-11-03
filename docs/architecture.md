# Architettura del backend

Il servizio mantiene HTTP con `net/http`, SQL esplicito con `database/sql` e
`pgx`, password Argon2id. Nessun ORM, framework HTTP o message broker.
Le dipendenze dirette rimangono pgx/v5 e golang.org/x/crypto.

## Account, membership e sessioni

`users` conserva account con username univoco canonico, email normalizzata,
nome, cognome e hash password. Una membership (`space_memberships`) appartiene
a uno space e contiene nome e ruolo. Può riferire un account oppure essere
autonoma. Una membership autonoma non crea un utente con email/password fittizie.

`spaces` contiene metadati e versione; l'owner è un account ordinario. Le persone
nominali dell'app non diventano account. Ordinamento e preferenze restano locali.

`auth_sessions` ha esattamente un soggetto: `user_id` oppure `membership_id`.
Ogni sessione ha un access token da 15 minuti e refresh da 90 giorni rinnovabili.
`refresh_tokens` conserva i digest dei token correnti e di quelli consumati
negli ultimi 90 giorni, permettendo di rilevare il riutilizzo. Il rinnovo
scorrevole può tenere viva una sessione indefinitamente, quindi la pulizia oraria
elimina i consumati più vecchi.
Rotazione e revoca operano sulla sessione intera, senza influire sulle altre.
`user_sessions` resta per compatibilità con i vecchi token fino a scadenza.

Le password usano Argon2id con salt distinto; parametri e limiti restano quelli
del bootstrap (64 MiB, tre iterazioni, parallelismo uno). Token e segreti degli
inviti/richieste hanno 256 bit di entropia; si conservano solo digest SHA-256.
Username e nomi dei membri sono etichette, non prove d'identità.

## Abbinamento

`space_invitations` contiene il digest del link, scadenza e, per recupero,
la membership autonoma da ricollegare. `pairings` contiene richieste protette
da un segreto distinto, codice di confronto e stato.

Il codice breve serve al confronto umano. Il link apre una richiesta, non
concede direttamente accesso. L'approvazione dell'owner consuma il link in una
transazione. Una richiesta autenticata collega l'account esistente senza emettere
sue credenziali; una richiesta anonima crea una membership autonoma e permette
un ritiro monouso della sessione. Il recupero può sostituire solo le credenziali
di una membership autonoma, mai quelle di un account.

La rimozione di una membership revoca per cascata le sessioni autonome;
per un account rimuove solo l'appartenenza. I server non conservano credenziali
di server esterni. Il futuro client deve mantenere sessioni per account/server
e per membership autonoma, evitando qualunque inoltro di token fra origini.
Il modello non garantisce anonimato rispetto a correlazioni tramite metadati.

## Transazioni, eventi e struttura

Le scritture di collaborazione e le revoche/rotazioni acquisiscono un advisory
lock transazionale comune. Questo serializza decisioni, claim, recuperi e modifiche
agli space per prevenire corse con le revoche. Le letture (snapshot, membri,
inviti, richieste, anteprima ed esito) non lo prendono: verificano autorizzazione
e dati in un'unica transazione read-only `REPEATABLE READ`. Una lettura concorrente
a una revoca equivale quindi a una lettura servita subito prima, e i controlli
periodici SSE non competono con le scritture. È una scelta iniziale adatta a
installazioni piccole, con un limite di throughput esplicito; prima di scalare
valutare lock per sessione/space mantenendo l'ordine di acquisizione.
Non eseguire hashing costoso o chiamate esterne dentro il lock.

`internal/cloud` definisce modelli e comandi indipendenti da HTTP. Gli handler
costruiscono comandi tipizzati e validano il protocollo; `internal/postgres`
verifica autorizzazioni nello stesso confine transazionale dell'operazione.
`internal/auth` mantiene primitive password/token e account.

Ogni modifica alla collaborazione esegue `pg_notify` nella transazione.
Il listener usa una connessione pgx diretta e riconnette con backoff; gli avvisi
risvegliano i gestori SSE. Il gestore rilegge lo snapshot autorizzato e confronta
il suo digest: nessun evento dati per modifiche a space estranei. Un controllo
periodico copre avvisi persi e revoche di sessione. Gli eventi non sono uno storico
né un protocollo incrementale: il client rilegge sempre lo snapshot all'avvio e
alla riconnessione. Non serve un broker per questo livello di carico.

`cmd/api`, `cmd/migrate` e `cmd/create-user` sono eseguibili separati.
Le migrazioni SQL sono incorporate, applicate in ordine in transazione con lock
e checksum. L'API non modifica lo schema. I test DB usano schemi temporanei
isolati, compresa la verifica di aggiornamento dallo schema precedente.

## Limiti del rilascio

Vedere [contratto API](API.md) per campi, scadenze, codici errore e limiti.
Nessuna sincronizzazione dei contenuti, federazione, backup delle credenziali,
notifica push, UI web di invito o modifica Android in questo rilascio.
La verifica email e il reset password restano futuri; gli abbinamenti non ne
richiedono l'implementazione. Prima di più repliche esposte configurare limiti
condivisi all'edge: quelli applicativi sono per processo e IP remoto.
