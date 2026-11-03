# API v1: account, sessioni e space

JSON, `Content-Type: application/json` sui body; limite 16 KiB. Autenticazione
`Authorization: Bearer <access_token>`. Nessuna credenziale in query string.
Gli errori sono `{"error":{"code":"...","message":"..."}}`.

## Account e rinnovo

- `POST /v1/auth/register`: `email`, `first_name`, `last_name`, `password`,
  `username` opzionale per compatibilità. `201` restituisce il profilo.
- `POST /v1/auth/login`: `username` **oppure** `email`, più `password`.
  Non inviare entrambi. `200` restituisce i token e `user`.
- `GET /v1/users/me`: profilo dell'account; una membership autonoma riceve `403`.
- `PATCH /v1/users/me`: `username`, `first_name`, `last_name`, tutti opzionali;
  i campi omessi restano invariati. Username duplicato: `409 username_exists`.
- `POST /v1/users/me/password`: `current_password`, `new_password`; `204`,
  revoca tutte le sessioni dell'account.
- `POST /v1/auth/logout`: `204`, revoca la sessione corrente, incluso il refresh.
- `POST /v1/auth/refresh`: `{"refresh_token":"..."}`, senza access token.

Username canonici in minuscolo, 3–40 caratteri `[a-z0-9_]`, univoci sul server.
Registrazione e modifica normalizzano spazi esterni e maiuscole. Vecchi utenti e
registrazioni senza username ricevono `u_` seguito da 32 caratteri UUID, modificabile.
Email, nome e cognome rimangono richiesti alla registrazione degli account.
Gli utenti invitati senza account non devono fornirli.

Login, refresh e ritiro di una sessione di membership restituiscono:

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
Se perde definitivamente la risposta, deve accedere o abbinarsi nuovamente.
Le vecchie sessioni pre-migrazione mantengono la scadenza originaria e non
acquisiscono un refresh token: serve un nuovo login.

## Space e membri

| Metodo e percorso | Body / comportamento |
| --- | --- |
| `GET /v1/spaces` | Array completo degli space accessibili |
| `POST /v1/spaces` | Account: `name`, `palette` (0–7), `prompt`; `201` |
| `GET /v1/spaces/{space}` | Space accessibile; altrimenti `404` |
| `PATCH /v1/spaces/{space}` | `name`, `palette`, `prompt`, `version` attesa; `200` |
| `DELETE /v1/spaces/{space}` | Solo owner; `204` |
| `GET /v1/spaces/{space}/members` | Array di membri |
| `PATCH /v1/spaces/{space}/members/{id}` | Solo owner: `name`; `204` |
| `DELETE /v1/spaces/{space}/members/{id}` | Owner o propria uscita; `204` |

PATCH dello space sostituisce tutti i metadati; omettere `prompt` lo svuota.
La risposta space contiene `id`, `name`, `palette`, `prompt`, `version`, `role`,
`membership_id`. La versione aumenta anche per cambi ai membri, così gli stream
possono segnalare che va riletto l'elenco. Una versione superata produce `409`.
Nome: 1–100 caratteri, prompt massimo 10.000. Nessun limite server di cinque space.

Il membro contiene `id`, `name`, `role` e, per account ordinari, `user_id`.
Un token di membership autonoma vede un solo space e non può creare space,
gestire inviti o usare le API account. I membri modificano i metadati condivisi;
solo l'owner gestisce membri e inviti. L'owner non può uscire o essere rimosso
(`404`); trasferimento di proprietà rinviato. Rimuovere un account dallo space
non revoca le sue sessioni account né le altre membership.

## Inviti e abbinamento

| Metodo e percorso | Comportamento |
| --- | --- |
| `POST /v1/spaces/{space}/invitations` | Owner: crea link, `201` |
| `GET /v1/spaces/{space}/invitations` | Owner: ultimi 100 inviti, senza segreti |
| `DELETE /v1/spaces/{space}/invitations/{id}` | Owner: revoca, `204` |
| `POST /v1/pairings/preview` | `invitation_token`; anteprima pubblica |
| `POST /v1/pairings` | `invitation_token`, `request_secret`; crea richiesta |
| `GET /v1/pairings/{id}` | Header `X-Pairing-Secret`; esito |
| `GET /v1/spaces/{space}/pairings` | Owner: richieste pendenti valide |
| `POST /v1/spaces/{space}/pairings/{id}/approve` | Owner: `name`; membership ID |
| `POST /v1/spaces/{space}/pairings/{id}/reject` | Owner: rifiuta, `204` |
| `POST /v1/pairings/{id}/claim` | Header `X-Pairing-Secret`; ritira token |
| `POST /v1/spaces/{space}/members/{id}/recovery` | Owner: crea link di recupero, `201` |

L'invito restituisce `id`, `expires_at`, `active`, `link` e, se presente,
`recovery_membership_id`. Il link è `PUBLIC_URL/invite#<segreto>`, dura 7 giorni
e viene consumato da una sola approvazione. Un QR contiene esattamente quel link.
Questa fase espone le API: la pagina `/invite` e il gestore Android del link
verranno implementati con il client. Il client estrae il fragment e usa preview.

L'anteprima contiene `space_id`, `space_name`, `sender` (username dell'owner),
`expires_at` e `recovery`. Mostrare sempre anche il server al destinatario.

Il client genera un `request_secret` casuale di 256 bit, base64url senza padding
(43 caratteri), e lo conserva prima di creare la richiesta. Il server conserva
solo il digest. Il riutilizzo dello stesso segreto per un'altra richiesta è `409`.
Una richiesta contiene `id`, `name` temporaneo, `code` numerico di 8 cifre,
`status`, `expires_at`; dopo l'approvazione anche `membership_id` e `claim_until`.
Il codice è una stringa: preservare eventuali zeri iniziali. Scadenza di 10 minuti,
comunque entro la scadenza dell'invito.

Il proprietario confronta il codice attraverso un canale riconosciuto con il
destinatario, poi approva la richiesta corretta assegnando il nome nello space.
Il codice da solo non autentica nessuno. Per gli account la lista pendente
include anche `username`. Non esistono email o notifiche per questo flusso.

Se la creazione parte con una sessione account valida, viene aggiunta una
membership all'account: `claim` non rilascia alcuna credenziale (`409`). Se è già
membro, risposta `{"status":"already_member","membership_id":"..."}`, senza
consumare l'invito. L'owner riceve `403`. Un Authorization presente ma invalido
produce `401`, senza diventare una richiesta anonima. Una credenziale di
membership non può essere usata per chiedere accesso ad altri space (`403`).

Senza Authorization nasce una richiesta autonoma. Dopo approvazione, consultare
l'esito con `X-Pairing-Secret`, poi ritirare i token con `claim` una sola volta,
entro 10 minuti. Gli stati sono `pending`, `approved`, `claimed`, `rejected`,
`expired` (quest'ultimo calcolato alla lettura). Un link scaduto, revocato o già
consumato restituisce `410`. Decisioni o ritiri non più validi restituiscono `409`.
Le altre richieste pendenti dello stesso invito sono rifiutate all'approvazione.

Il recupero è consentito solo per membership autonome. Dopo il confronto e la
nuova approvazione, conserva l'ID del membro e revoca tutte le vecchie sessioni
e i precedenti ritiri non ancora eseguiti. Il nome può essere riassegnato
all'approvazione. Fino a quel momento il vecchio dispositivo resta autorizzato.
Nessun recupero di account è disponibile all'owner tramite questo meccanismo.

Una membership autonoma possiede solo le credenziali ritirate. Dopo un logout, un
ritiro non eseguito entro 10 minuti o 90 giorni senza refresh resta nello space
senza accesso, finché l'owner non avvia un recupero o la rimuove. Il client deve
proporre l'uscita dallo space (`DELETE …/members/{id}`), non il logout.

## SSE e riallineamento

`GET /v1/events`, con Bearer nell'header. Risposta `text/event-stream`:

```text
event: changed
data: {}

```

Un evento iniziale richiede di rileggere lo snapshot. Gli eventi successivi
segnalano variazioni degli space accessibili; i commenti heartbeat non sono eventi.
Per aggiornamenti dei membri rileggere anche l'elenco membri. L'app aggrega
snapshot di account e credenziali autonome, ciascuno sul proprio server.

Gli eventi sono avvisi senza storico: avvio e riconnessione rileggono sempre
`GET /v1/spaces`. Non usare `Last-Event-ID` come protocollo incrementale.
Il listener PostgreSQL distribuisce segnali tra istanze; un controllo ogni 5
secondi copre notifiche perse e listener disconnessi. Gli snapshot autorizzati
impediscono di esporre eventi di space estranei. La revoca chiude lo stream,
al più tardi al successivo controllo; la scadenza access token chiude la connessione.

Massimo 128 stream per processo; scritture con deadline di 10 secondi e nessuna
coda per client. Configurare il reverse proxy per SSE senza buffering. Per Neon
usare `DIRECT_DATABASE_URL` non pooled per il listener, non una connessione per
ogni stream.

Un `401` può significare token scaduto: provare il refresh una sola volta in modo
serializzato. Se fallisce, richiedere login o riabbinamento senza eliminare dati
locali. Un errore di rete non dimostra una revoca.

## Limiti e operatività

Le route pubbliche (anteprima, creazione, esito e ritiro delle richieste) e il
refresh consentono 20 richieste/minuto per IP e pattern di route. Le route con
Bearer, eventi compresi, condividono 300 richieste/minuto per IP. Entrambi i
limiti sono per processo. Il polling consigliato è ogni 5 secondi; fermarlo
quando la richiesta raggiunge uno stato terminale. Ogni invito ammette al massimo
10 richieste pendenti valide e 100 totali; ogni space 20 inviti attivi. `429`
include `Retry-After: 60`. Dietro proxy configurare anche limiti all'edge.

Le scritture di collaborazione e le revoche sono serializzate da un advisory lock
transazionale nel database; le letture non lo acquisiscono. È una scelta iniziale
per self-hosting, da misurare prima di aumentare il carico. Non effettuare chiamate di rete sotto questo lock.
Pulizia oraria di sessioni scadute, refresh consumati da oltre 90 giorni e
richieste/inviti scaduti da oltre un giorno.
Le membership rimangono fino a rimozione o uscita; non esistono identità ospiti
separate da ripulire. Non registrare token o body privati nei log.
