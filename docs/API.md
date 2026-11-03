# API v1: account, sessioni e space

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
| `DELETE /v1/spaces/{space}` | Solo owner; `204` |

Ogni space appartiene all'account che lo crea, che ne è l'unico owner. Gli space
di altri account non compaiono nell'elenco e rispondono `404`, come quelli
inesistenti. La condivisione è rinviata: la proposta è in
[space condivisi](proposals/shared-spaces.md).

PATCH dello space sostituisce tutti i metadati; omettere `prompt` lo svuota.
La risposta space contiene `id`, `name`, `palette`, `prompt`, `version`, `role`,
`membership_id`. In questa iterazione `role` vale sempre `owner`: i client
dovrebbero già basarsi sul ruolo, che resterà valido con la condivisione. La
versione parte da 1 e aumenta a ogni modifica; una versione superata produce `409`.
Nome: 1–100 caratteri, senza a capo, spazi esterni rimossi. Prompt: massimo 10.000
caratteri. Nessun limite server sul numero di space. UUID non validi nel percorso
producono `400`.

## SSE e riallineamento

`GET /v1/events`, con Bearer nell'header. Risposta `text/event-stream`:

```text
event: changed
data: {}

```

Un evento iniziale richiede di rileggere lo snapshot. Gli eventi successivi
segnalano variazioni degli space dell'account, anche se fatte da un altro
dispositivo; i commenti heartbeat non sono eventi.

Gli eventi sono avvisi senza storico: avvio e riconnessione rileggono sempre
`GET /v1/spaces`. Non usare `Last-Event-ID` come protocollo incrementale.
Il listener PostgreSQL distribuisce segnali tra istanze; un controllo ogni 5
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
