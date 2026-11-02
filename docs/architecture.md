# Ambito del bootstrap

L'app Android `pallino` attualmente conserva nome e cognome nelle impostazioni
Room e non dispone di account remoti. Questo servizio introduce gli account;
non modifica il database locale e non introduce sincronizzazione.

Il dominio iniziale è solo autenticazione e profilo utente:

- `users`: UUID, email univoca normalizzata, nome, cognome, hash password e date.
- `user_sessions`: digest di token casuali, utente, creazione e scadenza.
- `schema_migrations`: versione e checksum delle migrazioni applicate.

Nessuna tabella per note, task, spazi, progetti, meeting o preferenze.

Le password non vengono normalizzate, registrate nei log o restituite dalle API.
I token di sessione vengono conservati solo come digest SHA-256: hanno 256 bit di
entropia e non sono password. L'hash delle password richiede invece una funzione
specifica lenta: Argon2id, salt casuale di 16 byte, hash di 32 byte, memoria di
64 MiB, tre iterazioni e parallelismo uno. Il formato PHC salva algoritmo,
parametri, salt e hash per permettere evoluzioni future. Il confronto è costante
nel tempo. Per utenti inesistenti viene comunque verificato un hash fittizio.

HTTP, configurazione, log, generazione token e test usano la libreria standard Go.
Il codice SQL rimane esplicito; niente ORM o framework HTTP. Le sole dipendenze
dirette sono `github.com/jackc/pgx/v5` e `golang.org/x/crypto`. Si usa l'adattatore
pgx per `database/sql`, con pool limitato. I package indiretti in `go.mod` sono
dipendenze transitive di questi due moduli.

`cmd/api` e `cmd/migrate` sono i due eseguibili. `internal/auth` contiene modelli
e primitive di autenticazione, `internal/httpapi` gli handler e l'interfaccia
minima di persistenza, `internal/postgres` l'implementazione SQL, `internal/config`
la configurazione da ambiente. `migrations` contiene i file SQL incorporati.

Le migrazioni sono incorporate nel binario dedicato, applicate in transazione
con lock PostgreSQL e checksum. Il processo API non modifica lo schema.

Il server email, la verifica dell'indirizzo e il recupero password verranno
implementati successivamente. La registrazione iniziale non dimostra la proprietà
dell'indirizzo email. Nessun endpoint deve dichiarare spedita un'email inesistente.

La registrazione richiede una password. Le passkey sono rinviate al backlog e
non introducono dipendenze, endpoint o tabelle in questa versione.

Il cambio password verifica la password attuale e revoca tutte le sessioni nella
stessa transazione dell'aggiornamento dell'hash. La creazione delle sessioni
blocca la riga utente e ricontrolla l'hash, così un login concorrente con la
vecchia password non può rilasciare sessioni dopo la revoca.

I limiti iniziali sono 20 richieste di autenticazione al minuto per IP e quattro
operazioni password contemporanee per processo. La mappa IP è limitata a 10.000
voci con scadenza. Gli header forwarded non vengono considerati affidabili;
dietro reverse proxy il limite si applica all'IP del proxy. Prima di distribuire
più repliche servono limiti all'edge o una strategia condivisa.

La pipeline `dev` verifica codice e database e costruisce l'immagine. Una
destinazione di deploy e le credenziali verranno configurate quando disponibili.
