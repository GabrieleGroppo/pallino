# API v1: account, sessioni, space e sincronizzazione

JSON, `Content-Type: application/json` sui body; limite 16 KiB. Autenticazione
`Authorization: Bearer <access_token>`. Nessuna credenziale in query string.
Gli errori sono `{"error":{"code":"...","message":"..."}}`.

## Account e rinnovo

- `POST /v1/auth/register`: `email`, `first_name`, `last_name`, `password`,
  `username` opzionale per compatibilità. `201` restituisce il profilo.
- `POST /v1/auth/login`: `username` **oppure** `email`, più `password`.
  Non inviare entrambi. `200` restituisce i token e `user`.
- `GET /v1/users/me`: profilo dell'account.
- `PATCH /v1/users/me`: `username`, `first_name`, `last_name`, tutti opzionali;
  i campi omessi restano invariati. Username duplicato: `409 username_exists`.
- `POST /v1/users/me/password`: `current_password`, `new_password`; `204`,
  revoca tutte le sessioni dell'account.
- `POST /v1/users/me/delete`: `{"password":"..."}`; `204`. Elimina l'account e tutto ciò che il server conserva per
  lui: space (con le loro membership), tracce delle eliminazioni, sessioni e refresh, quindi tutti i dispositivi
  escono e gli stream SSE si chiudono al controllo successivo. Password sbagliata: `401 invalid_credentials`, distinto
  da `401 unauthorized` (sessione finita); nulla viene toccato. Email e username tornano disponibili. È un POST
  perché il body di un DELETE non ha semantica definita. Il client conserva i propri dati locali.
- `POST /v1/auth/logout`: `204`, revoca la sessione corrente, incluso il refresh.
- `POST /v1/auth/refresh`: `{"refresh_token":"..."}`, senza access token.

Username canonici in minuscolo, 3–40 caratteri `[a-z0-9_]`, univoci sul server.
Registrazione e modifica normalizzano spazi esterni e maiuscole. Vecchi utenti e
registrazioni senza username ricevono `u_` seguito da 32 caratteri UUID, modificabile.
Email, nome e cognome rimangono richiesti alla registrazione degli account.

Login e refresh restituiscono:

```json
{
  "access_token": "...",
  "refresh_token": "...",
  "token_type": "Bearer",
  "expires_at": "2026-11-03T12:15:00Z",
  "refresh_expires_at": "2027-02-01T12:00:00Z"
}
```

Il login aggiunge `user`, con ID, username, email, nomi e date. Gli access token
scadono dopo 15 minuti. Ogni refresh ruota entrambi i token e riparte da 90 giorni
per il rinnovo. Non è sufficiente mantenere aperto SSE per rinnovare la sessione.

Il client deve serializzare i refresh **per sessione** e salvare atomicamente
la nuova coppia. Riutilizzare un refresh consumato revoca quella sessione.
I token consumati da oltre 90 giorni vengono eliminati: riusarli produce `401`
senza revocare la sessione.
Se perde definitivamente la risposta, deve accedere nuovamente.
Le vecchie sessioni pre-migrazione mantengono la scadenza originaria e non
acquisiscono un refresh token: serve un nuovo login.

## Space

| Metodo e percorso | Body / comportamento |
| --- | --- |
| `GET /v1/spaces` | Array completo degli space dell'account |
| `POST /v1/spaces` | `name`, `palette` (0–7), `prompt`; `201` |
| `GET /v1/spaces/{space}` | Space dell'account; altrimenti `404` |
| `PATCH /v1/spaces/{space}` | `name`, `palette`, `prompt`, `version` attesa; `200` |
| `DELETE /v1/spaces/{space}` | Solo owner; `204`, lascia una traccia dell'eliminazione |
| `POST /v1/spaces/sync` | Stato del client; restituisce lo stato unito (sotto) |

Ogni space appartiene all'account che lo crea, che ne è l'unico owner. Gli space
di altri account non compaiono nell'elenco e rispondono `404`, come quelli
inesistenti. La condivisione è rinviata: la proposta è in
[space condivisi](proposals/shared-spaces.md).

PATCH dello space sostituisce tutti i metadati; omettere `prompt` lo svuota.
La risposta space contiene `id`, `name`, `palette`, `prompt`, `version`, `role`,
`membership_id`, `updated_at` (ultima modifica di nome, palette o prompt). In questa iterazione `role` vale sempre `owner`: i client
dovrebbero già basarsi sul ruolo, che resterà valido con la condivisione. La
versione parte da 1 e aumenta a ogni modifica; una versione superata produce `409`.
Nome: 1–100 caratteri, senza a capo, spazi esterni rimossi. Prompt: massimo 10.000
caratteri. Nessun limite server sul numero di space. UUID non validi nel percorso
producono `400`.

## Sincronizzazione

`POST /v1/spaces/sync` unisce gli space di un client a quelli dell'account. Vince
l'ultima modifica, space per space, anche per le eliminazioni. Il body arriva fino a 1 MiB:

```json
{
  "spaces": [{"id": "uuid", "name": "Personal", "palette": 1, "prompt": "", "updated_at": "2026-11-03T15:00:00.123Z"}],
  "deleted": [{"id": "uuid", "deleted_at": "2026-11-03T15:01:00Z"}]
}
```

- `spaces` contiene gli space del client con l'istante della loro ultima modifica (massimo 100). `deleted` contiene
  le eliminazioni fatte sul client (massimo 1000). Ogni UUID compare una sola volta fra le due liste. I campi
  seguono le regole di creazione. Un formato non valido produce `400` e non applica nulla.
- Uno space che il server non ha mai visto viene **creato** con l'ID del client: quello che esiste solo sul
  client non viene mai scartato. Uno space dell'account viene sostituito solo se il client lo ha modificato
  **dopo** il server. A parità di istante resta quello del server. La versione aumenta come con PATCH.
- Un'eliminazione cancella lo space se non è più vecchia dell'ultima modifica sul server, e lascia una traccia
  (`deleted_at`). Una copia modificata dopo la traccia ricrea lo space con lo stesso ID; una copia più vecchia
  non lo riporta. Anche `DELETE /v1/spaces/{space}` lascia la traccia.
- Gli istanti successivi all'orologio del database contano come adesso: un dispositivo con l'orologio avanti
  non vince ogni modifica successiva.
- Gli ID di space o tracce di un altro account non vengono toccati e tornano in `rejected`: il client deve
  usare un nuovo ID.

La risposta `200` è lo stato unito: `spaces` (tutti gli space dell'account, con `updated_at`), `deleted` (le
tracce dell'account) e `rejected`. Il client applica sul proprio stato ciò che è più recente. Un sync che non
cambia nulla non genera eventi. Le tracce vengono conservate: la loro potatura richiederà prima un protocollo di reset.

## SSE e riallineamento

`GET /v1/events`, con Bearer nell'header. Risposta `text/event-stream`:

```text
event: changed
data: {"revision": 42}

```

Un evento iniziale richiede di rileggere lo snapshot. Gli eventi successivi
segnalano variazioni degli space dell'account, anche se fatte da un altro
dispositivo; i commenti heartbeat non sono eventi.

Gli eventi sono avvisi senza storico: avvio e riconnessione rileggono sempre
`GET /v1/spaces` (oppure eseguono un sync). Non usare `Last-Event-ID` come protocollo incrementale.
Il listener PostgreSQL distribuisce segnali tra istanze; un controllo ogni 25
secondi copre notifiche perse e listener disconnessi. Gli snapshot autorizzati
impediscono di esporre eventi di space di altri account. La revoca della sessione
(logout, cambio password, riuso di un refresh) chiude lo stream al più tardi al
successivo controllo; la scadenza dell'access token chiude la connessione.

Massimo 128 stream per processo; scritture con deadline di 10 secondi e nessuna
coda per client. Configurare il reverse proxy per SSE senza buffering. Per Neon
usare `DIRECT_DATABASE_URL` non pooled per il listener, non una connessione per
ogni stream.

Un `401` può significare token scaduto: provare il refresh una sola volta in modo
serializzato. Se fallisce, richiedere il login senza eliminare dati locali. Un
errore di rete non dimostra una revoca.

## Limiti e operatività

Il refresh consente 20 richieste/minuto per IP. Le route con Bearer (space ed
eventi) condividono 300 richieste/minuto per IP, così un client può rileggere lo
snapshot dopo ogni evento anche dietro un NAT condiviso. Registrazione, login e
cambio password hanno il proprio limite descritto nel README. Tutti i limiti sono
per processo. `429` include `Retry-After: 60`. Dietro proxy configurare anche
limiti all'edge.

Le scritture sugli space e le revoche sono serializzate da un advisory lock
transazionale nel database; le letture non lo acquisiscono. È una scelta iniziale
per self-hosting, da misurare prima di aumentare il carico. Non effettuare chiamate
di rete sotto questo lock. La pulizia oraria elimina le sessioni scadute e i
refresh consumati da oltre 90 giorni. Non registrare token o body privati nei log.


## Sincronizzazione incrementale dei progetti

`POST /v1/sync`, Bearer, JSON fino a 1 MiB. Massimo 200 progetti/eliminazioni per richiesta.
Il client può includere anche `spaces` e `deleted_spaces`, con i campi e limiti del sync degli space.
La transazione applica creazioni/modifiche degli space, eliminazioni dei progetti, progetti, eliminazioni degli space:
un'eliminazione libera il nome per un progetto della stessa richiesta.
Le cancellazioni a cascata producono tombstone dei progetti. Le tombstone non vengono potate.

Richiesta:

```json
{"since":0,"epoch":"uuid","projects":[{"id":"uuid","space_id":"uuid","name":"Progetto","updated_at":"2026-11-03T12:00:00Z","base_revision":0}],"deleted":[],"spaces":[],"deleted_spaces":[]}
```

`epoch` è facoltativo: il client manda quello dell'ultima risposta, e lo omette finché non ne ha uno.

La risposta contiene:

- `epoch`: la storia a cui appartengono le revisioni dell'account, da conservare insieme al cursore;
- `revision`: revisione attuale dell'account;
- `next_since`: cursore raggiunto dalla pagina, da salvare solo insieme ai dati applicati;
- `more`: altri cambiamenti remoti da scaricare;
- `projects`: record cambiati, ciascuno con `revision`;
- `deleted`: ID, `deleted_at`, `revision` delle eliminazioni;
- `outcomes`: un esito per ogni invio, indipendente dalla pagina;
- `spaces`: snapshot degli space e relative eliminazioni, letto dalla stessa transazione. `rejected` elenca gli
  ID di space, inviati in `spaces` o `deleted_spaces`, che appartengono a un altro account: il client dà loro un
  nuovo ID, come con `POST /v1/spaces/sync`.

Le pagine hanno al massimo 500 cambiamenti, ordinati per revisione. Gli esiti non fanno avanzare il cursore.
`since=0` legge lo stato iniziale; un cursore negativo è rifiutato con `400`.
Il client continua finché ha pagine remote o modifiche locali inviabili, non soltanto finché `more=true`.

### Reset

Un `since` o una `base_revision` oltre la revisione dell'account, oppure un `epoch` diverso da quello
dell'account, producono `409` e nessuna scrittura:

```json
{"error":{"code":"reset_required","message":"reset_required"},"epoch":"uuid"}
```

Succede dopo il ripristino del database da un backup (l'operatore ruota le epoche con `migrate rotate-epochs`).
Il client non tocca i propri dati: azzera il cursore e la `base_revision` di ogni riga, conserva il nuovo
`epoch` e ripete il primo collegamento. Ciò che il server non ha più torna su; ciò che è uguale non produce
nuove revisioni. Un `epoch` che non è un UUID è un errore del client (`400`).

### Esiti

`base_revision` uguale alla revisione corrente accetta una modifica causale anche con l'orologio indietro.
Altrimenti vince il tempo strettamente successivo; a parità resta il server. Un tempo futuro viene limitato
all'orologio server per una modifica causale; se anche la base è superata resta il server, evitando che un retry
con clock avanti sovrascriva una modifica intervenuta dopo il primo invio.
Un retry con gli stessi dati non avanza la revisione e riceve comunque lo stato corrente nell'esito.
Il ripristino conosce la revisione della tombstone. Gli esiti sono `settled`, `joined`, `name_taken`,
`foreign_id`, `invalid_space`, `invalid`; `foreign_id` e `invalid_space` non espongono dati appartenenti ad altri
account.

Un record che da solo non è accettabile riceve l'esito `invalid` e non ferma gli altri: `reason` dice il campo
(`name`: vuoto, oltre 100 caratteri o con a capo; `updated_at` o `deleted_at` mancante; `base_revision`
negativa). L'esito non contiene il record. Il client non lo rimanda finché non cambia. Restano errori dell'intera
richiesta (`400`) quelli di protocollo: ID che non sono UUID o ripetuti, più di 200 scritture, campi degli space
non validi.

Creazioni concorrenti con lo stesso nome normalizzato nello stesso space convergono sul primo progetto
salvato sotto il lock. Un alias stabile conserva la corrispondenza nei retry; l'esito `joined` contiene l'ID
canonico. Rinomine che collidono con un progetto già esistente restituiscono `name_taken` e lo stato corrente.

Un progetto spostato fuori da uno space che la stessa richiesta elimina non segue la cascata. Se nella destinazione
c'è già il suo nome si unisce a quel progetto: esito `joined`, tombstone del suo ID, alias verso il canonico e nuova
revisione del canonico, perché il mittente ignora ciò che è più vecchio della sua base. Se la sua modifica perde
sull'ultima vincente, si sposta comunque con il nome corrente.

Lo snapshot degli space e i progetti hanno una sola revisione coerente. Sul client applicare prima i parent
vivi, poi i progetti e infine le eliminazioni degli space, dopo aver scaricato tutte le pagine necessarie.

## Push opzionali

`GET /v1/capabilities` restituisce `{"push_project_id":"..."}`; stringa vuota se FCM non è configurato.
`PUT /v1/devices/me`, autenticato, registra `{"token":"..."}` per la sessione corrente; `204`.
`DELETE /v1/devices/me` rimuove le registrazioni della sessione; `204`.
Il logout e l'eliminazione della sessione eliminano le registrazioni in cascata. Il token del dispositivo
non va registrato nei log. Il client registra push soltanto se il progetto del server coincide con il proprio.
Gli avvisi contengono solo `changed` e `revision`, sono accorpabili e avviano il normale worker di sync.
La consegna non è una garanzia temporale; avvio, riconnessione e cursore restano il recupero autorevole.
