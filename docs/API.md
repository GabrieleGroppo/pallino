# API v1

Il contratto fra Pallino Cloud e i suoi client. Dove questo documento e il codice dicono cose diverse, è un errore
di uno dei due: va corretto, non interpretato.

- La forma di `data` di note e task, che il server non legge, è in [DATA.md](DATA.md).
- Chi nel codice risponde di ogni parte è in [architecture.md](architecture.md); i test in [TESTS.md](TESTS.md).

## Stato delle route

`fatto`: implementato e provato. `fase N`: la route esiste e risponde `501 not_implemented` finché la fase N di
[IMPLEMENTING.md](IMPLEMENTING.md) non è scritta.

| Metodo e percorso | Che cosa fa | Stato |
| --- | --- | --- |
| `GET /health/live`, `GET /health/ready` | Vita del processo, con la versione; database raggiungibile e migrato | fatto |
| `POST /v1/auth/register`, `/login`, `/logout`, `/refresh` | Account e sessioni | fatto |
| `POST /v1/auth/password/forgot`, `/reset` | [Password dimenticata](#password-dimenticata): chiedere il link, scegliere la nuova | fatto |
| `GET`, `PATCH /v1/users/me`; `POST /v1/users/me/password`, `/delete` | Il proprio account | fatto |
| `GET`, `POST /v1/spaces`; `GET`, `PATCH`, `DELETE /v1/spaces/{space}` | Space | fatto |
| `POST /v1/spaces/sync` | Sincronizzazione dei soli space | fatto |
| `POST /v1/spaces/{space}/invitations`; `GET`; `DELETE …/{id}` | Inviti di uno space | fatto |
| `POST /v1/invitations/preview`, `/accept` | Guardare e accettare un invito | fatto |
| `GET /v1/spaces/{space}/members`; `PATCH`, `DELETE …/{member}` | Membri di uno space | fatto |
| `POST /v1/sync` | Sincronizzazione dei contenuti | fatto (protocollo 2) |
| `GET /v1/notes/{note}/versions`; `GET …/{version}`; `POST …/{version}/restore` | Versioni del testo di una nota | fatto |
| `PUT`, `GET`, `HEAD /v1/spaces/{space}/blobs/{sha256}` | Immagini delle note | fatto |
| `GET /v1/events` | Avviso che qualcosa è cambiato (SSE) | fatto |
| `GET /v1/capabilities` | Che cosa sa fare questo server | fatto |
| `GET /v1/api` | Questa API come documento OpenAPI | fatto |
| `PUT`, `DELETE /v1/devices/me` | Registrazione per le push | fatto |
| `POST`, `GET /v1/keys`; `PATCH`, `DELETE /v1/keys/{key}` | Chiavi API dell'account, con la sessione | fatto |
| `GET /v1/agent/spaces`; `GET`, `POST /v1/agent/spaces/{space}/projects`, `…/notes`, `…/tasks` | Ciò che una chiave raggiunge; elenchi e creazioni | fatto |
| `PATCH`, `DELETE /v1/agent/projects/{project}`; `GET`, `PATCH`, `DELETE /v1/agent/notes/{note}`, `/v1/agent/tasks/{task}` | Un record, con una chiave | fatto |
| `POST /mcp` | Server MCP: ciò che fa una chiave, come tool per un client di intelligenza artificiale | fatto |
| `GET` ogni altro percorso (`/`, `/tasks`, `/invite`, `/reset`…) | L'app web, se il server ha `WEB_DIR` (README, «App web»); altrimenti `404` | fatto |

## Convenzioni

- JSON in UTF-8. I body richiedono `Content-Type: application/json`, sono un solo oggetto e i campi sconosciuti
  sono un errore (`400 invalid_json`). Limite 16 KiB, tranne dove detto.
- Autenticazione: `Authorization: Bearer <access_token>`. Nessuna credenziale in query string.
- Gli ID sono UUID. Si accettano in maiuscolo o minuscolo e si restituiscono in minuscolo.
- Gli istanti sono RFC 3339 in UTC, con al più i microsecondi.
- Un collegamento che non c'è è `null`, mai una stringa vuota.
- Ogni risposta ha `Cache-Control: no-store`, tranne le immagini.

### Errori

`{"error":{"code":"…","message":"…"}}`. Il client decide sul `code`; `message` è per chi legge i log.

| Stato | `code` | Quando |
| --- | --- | --- |
| 400 | `invalid_json` | Body che non è un oggetto JSON con i campi previsti |
| 400 | `invalid_input` | Un campo, un ID o un numero di record fuori dalle regole. Nelle route delle [chiavi](#chiavi-api) porta anche `field` |
| 400 | `hash_mismatch` | Un'immagine il cui contenuto non ha l'impronta del percorso |
| 401 | `unauthorized` | Token assente, scaduto o revocato |
| 401 | `invalid_credentials` | Username, email o password sbagliati |
| 403 | `forbidden` | Il ruolo non permette l'azione; registrazione chiusa |
| 404 | `not_found` | La cosa non esiste, **oppure** chi chiama non la può vedere: le due non si distinguono mai |
| 409 | `conflict` | Versione superata di uno space; `revision` superata nella modifica di una [chiave](#chiavi-api) |
| 409 | `username_exists`, `email_exists` | Registrazione o profilo |
| 409 | `already_member` | Invito a uno space di cui si è già membri |
| 409 | `space_full` | Troppi membri o troppi inviti in attesa |
| 409 | `reset_required` | Il cursore appartiene a un'altra storia: vedi [Reset](#reset). Porta anche `epoch` |
| 409 | `too_many_keys` | L'account ha già 20 chiavi API |
| 409 | `name_taken` | Una chiave crea o rinomina un progetto sul nome di un altro progetto dello space |
| 410 | `gone` | Invito scaduto, usato o revocato; link di una password dimenticata scaduto, usato o superato |
| 411 | `length_required` | Immagine caricata senza `Content-Length` |
| 413 | `body_too_large` | Body JSON oltre il limite |
| 413 | `blob_too_large`, `quota_exceeded` | Immagine troppo grande; space senza più posto |
| 415 | `unsupported_media_type` | `Content-Type` non previsto, o immagine di un tipo non accettato |
| 429 | `rate_limited` | Troppe richieste; `Retry-After: 60` |
| 501 | `not_implemented` | Route dichiarata e non ancora scritta |
| 503 | `disabled`, `push_disabled`, `not_ready` | Funzione non configurata; database non pronto |

## Account e rinnovo

- `POST /v1/auth/register`: `email`, `first_name`, `last_name`, `password`, `username` opzionale. `201` restituisce
  il profilo.
- `POST /v1/auth/login`: `username` **oppure** `email`, più `password`. `200` restituisce i token e `user`.
- `GET /v1/users/me`: profilo dell'account.
- `PATCH /v1/users/me`: `username`, `first_name`, `last_name`, tutti opzionali; i campi omessi restano invariati.
- `POST /v1/users/me/password`: `current_password`, `new_password`; `204`, revoca tutte le sessioni dell'account.
- `POST /v1/users/me/delete`: `{"password":"…"}`; `204`. Elimina l'account e ciò che il server conserva per lui.
  Password sbagliata: `401 invalid_credentials`; nulla viene toccato. Il client conserva i propri dati locali.
  Gli space di cui era owner spariscono per ogni membro come se li avesse eliminati; dagli altri esce
  come un membro che se ne va; ciò che ha scritto negli space altrui resta.
- `POST /v1/auth/password/forgot`, `/reset`: vedi [Password dimenticata](#password-dimenticata).
- `POST /v1/auth/logout`: `204`, revoca la sessione corrente, incluso il refresh.
- `POST /v1/auth/refresh`: `{"refresh_token":"…"}`, senza access token.

Username canonici in minuscolo, 3–40 caratteri `[a-z0-9_]`, univoci sul server. Chi si registra senza username
riceve `u_` seguito da 32 caratteri, modificabile.

Login e refresh restituiscono:

```json
{
  "access_token": "…", "refresh_token": "…", "token_type": "Bearer",
  "expires_at": "2026-11-03T12:15:00Z", "refresh_expires_at": "2027-02-01T12:00:00Z"
}
```

Il login aggiunge `user`. Gli access token scadono dopo 15 minuti; ogni refresh ruota entrambi i token e riparte da
90 giorni. Il client serializza i refresh per sessione e salva atomicamente la nuova coppia. Se la risposta di un
refresh non arriva (timeout, connessione interrotta, app chiusa), il client ripete la richiesta con lo stesso refresh
token: finché la coppia nata da quel token non è stata usata, il server la ritira e ne restituisce una nuova, quante
volte serve. Riutilizzare un refresh consumato in ogni altro caso (la coppia successiva è già stata usata, o è un
token più vecchio) revoca quella sessione. Un `401` può significare token scaduto: provare il refresh una sola volta;
se fallisce, richiedere il login senza eliminare dati locali.

### Password dimenticata

Chi non ricorda la password riceve per email un link con cui sceglierne un'altra. Serve un server che manda email
(`password_reset` in [`/v1/capabilities`](#capacità)).

- `POST /v1/auth/password/forgot`: `username` **oppure** `email`, senza autenticazione. `202` senza body, **sempre**:
  che l'account esista o no, e prima ancora di averlo cercato. Il messaggio parte dopo la risposta, e solo la casella di
  posta sa se è partito. `400 invalid_input` se mancano o ci sono tutti e due i campi, `503 disabled` se il server non
  manda email, `429` oltre il limite o con troppi messaggi in attesa.
- `POST /v1/auth/password/reset`: `{"token":"…","new_password":"…"}`, senza autenticazione. `204`: la password è
  cambiata, e finiscono tutte le sessioni dell'account e ogni altro suo link. `410 gone` se il link non vale più, senza
  dire perché. Una password rifiutata (`400 invalid_input`) non consuma il link.
- Il link è `PUBLIC_URL/reset#<segreto>`: 43 caratteri base64url dopo il `#`. Il segreto sta nel fragment, come quello di
  un invito, e non arriva nei log di un server o di un proxy. Il server ne conserva solo il digest SHA-256. Aprire il link
  non lo consuma: lo fa solo `reset`, quindi un antivirus o un client di posta che lo visita non lo brucia.
- Vale **un'ora** e **una volta**. Un account ha al massimo tre link validi insieme: oltre, la richiesta risponde `202`
  come le altre e non parte nulla, così nessuno riempie la casella di un altro. Cambiare la password, in qualsiasi modo,
  li annulla tutti.
- Il messaggio nomina l'account per username e mai per nome: chiunque può registrare l'indirizzo di un altro, con un nome
  scelto per farci arrivare un testo.
- Le [chiavi API](#chiavi-api) restano valide, come con ogni cambio di password.
- La pagina `/reset` è dell'app web: legge il segreto dal fragment, lo toglie dalla barra degli indirizzi e chiama
  `reset`. Le altre app chiedono il link e lasciano che si apra nel browser.

## Space

| Metodo e percorso | Body / comportamento |
| --- | --- |
| `GET /v1/spaces` | Gli space di cui l'account è membro |
| `POST /v1/spaces` | `name`, `palette` (0–7), `prompt`; `201`. Chi lo crea ne è l'owner |
| `GET /v1/spaces/{space}` | Lo space, per un membro; altrimenti `404` |
| `PATCH /v1/spaces/{space}` | `name`, `palette`, `prompt`, `version` attesa; `200`. Solo owner |
| `DELETE /v1/spaces/{space}` | Solo owner; `204`. Lo space sparisce per ogni membro |

Uno space come lo vede chi chiama:

```json
{
  "id": "…", "name": "Casa", "palette": 5, "prompt": "", "version": 4, "updated_at": "2026-11-16T10:00:00Z",
  "look": {"palette": 5, "updated_at": "2026-12-23T18:00:00Z"},
  "role": "member", "membership_id": "…",
  "owner": "gabriele",
  "members": [{"id": "…", "name": "Gabriele", "role": "owner"}, {"id": "…", "name": "Anna", "role": "member"}]
}
```

- `role` e `membership_id` sono quelli di chi chiama. `owner` è lo username dell'owner. `members` elenca tutti, chi
  chiama compreso: l'owner per primo, poi per istante d'ingresso.
- `palette` è l'icona e il colore **come li vede chi chiama**: quelli che ha scelto per sé (`look`), altrimenti quelli
  dello space. `look` è `null` per l'owner e per chi non ha mai scelto. Vedi
  [Icona e colore di ciascuno](#icona-e-colore-di-ciascuno).
- `PATCH` sostituisce tutti i metadati; omettere `prompt` lo svuota. La versione parte da 1 e aumenta a ogni
  modifica; una versione superata produce `409 conflict`.
- Nome: 1–100 caratteri, senza a capo, spazi esterni rimossi. Prompt: massimo 10.000 caratteri.
- Gli space di cui non si è membri rispondono `404`, come quelli inesistenti.

## Condivisione

Uno space si condivide fra account **dello stesso server**. Tutto ciò che contiene (progetti, note, task, immagini)
è di tutti i suoi membri.

### Chi può fare che cosa

| Azione | `owner` | `member` |
| --- | --- | --- |
| Leggere, creare, modificare, eliminare progetti, note, task, immagini; leggere e ripristinare versioni | sì | sì |
| Vedere i membri | sì | sì |
| Modificare nome, palette, prompt dello space | sì | no |
| Scegliere per sé l'icona e il colore dello space (`look`) | con la palette dello space | sì |
| Creare, elencare, revocare inviti | sì | no |
| Rimuovere un altro membro | sì | no |
| Eliminare lo space | sì | no |
| Uscire dallo space | no: lo elimina | sì |
| Cambiare il proprio nome nello space | sì | sì |
| Cambiare il nome di un altro membro | sì | no |

L'owner è uno solo e non cambia. Un'azione non permessa dal ruolo è `403 forbidden`; uno space di cui non si è
membri è `404`.

Nella sincronizzazione un membro che manda una modifica o un'eliminazione **dello space** non riceve un errore: la
scrittura è ignorata, lo space resta nell'istantanea com'è sul server e il suo ID **non** compare in `rejected`
(che direbbe al client di dare un nuovo ID alla propria copia). Il client deve offrire «esci», non «elimina».
Fa eccezione `look`, che è suo.

### Icona e colore di ciascuno

Ogni persona di uno space, anche invitata, gli dà l'icona e il colore che vuole. Nelle app sono una scelta sola, la
`palette` (0–7). La scelta è personale: nessun altro la vede, e segue l'account su tutti i suoi dispositivi.

- **L'owner** sceglie la `palette` dello space, come sempre: è quella che vede chi non ne ha scelta una sua, e quella
  dell'anteprima di un invito. Un `look` mandato dall'owner è ignorato.
- **Un membro** sceglie mandando `look` con lo space, in `POST /v1/sync` o in `POST /v1/spaces/sync`:

```json
{"id": "…", "name": "Casa", "palette": 2, "prompt": "", "updated_at": "…",
 "look": {"palette": 5, "updated_at": "2026-12-23T18:00:00Z"}}
```

- Vince il `look` con l'`updated_at` più recente; a parità resta quello del server, e un istante futuro conta come
  adesso. L'`updated_at` dello space non c'entra: non viene confrontato e non cambia.
- `look` assente o `null` non dice nulla: la scelta che c'è resta. Il resto della copia di un membro è ignorato,
  `palette` compresa: i client di prima di `look` la mandano a ogni giro, e non è una scelta.
- Una `palette` fuori da 0–7 o assente, o un `look` senza `updated_at`, è `400 invalid_input` per l'intera richiesta.
- Un `look` che cambia la palette fa avanzare la testa del solo account che l'ha scelto, e avvisa solo i suoi
  dispositivi.
- Chi non ha mai scelto continua a seguire la palette dell'owner, anche quando cambia. Una scelta fatta non si toglie:
  se ne fa un'altra.
- Il `look` appartiene alla membership: chi esce o viene rimosso lo perde, e se rientra riparte dalla palette dello
  space.
- Il client manda `look` solo a un server che annuncia `sync.space_looks` ([Capacità](#capacità)): uno di prima rifiuta
  il campo.

### Inviti

| Metodo e percorso | Chi | Comportamento |
| --- | --- | --- |
| `POST /v1/spaces/{space}/invitations` | owner | Nessun body. `201 {"id","link","expires_at"}` |
| `GET /v1/spaces/{space}/invitations` | owner | `200`, elenco dal più recente |
| `DELETE /v1/spaces/{space}/invitations/{id}` | owner | Revoca un invito in attesa: `204`. Già usato, revocato o sconosciuto: `404` |
| `POST /v1/invitations/preview` | qualsiasi account | `{"token"}` → dove porta l'invito |
| `POST /v1/invitations/accept` | qualsiasi account | `{"token","name"}` → lo space, con `role: "member"` |

- Il link è `PUBLIC_URL/invite#<segreto>`: 43 caratteri base64url dopo il `#`. Il segreto sta nel fragment e non
  arriva nei log di nessun server; il server ne conserva solo l'impronta SHA-256, quindi il link **non si può
  rileggere**: esiste solo nella risposta che lo crea. Un QR contiene esattamente quel link.
- Un invito vale 7 giorni e una sola accettazione. Al massimo 20 in attesa per space (`409 space_full`).
- `token` è il segreto. Se non ha la forma di un segreto: `400 invalid_input`. Mai emesso: `404`. Scaduto, usato o
  revocato: `410 gone`.
- `name` è il nome nello space: opzionale, 1–100 caratteri senza a capo; assente o vuoto vale lo username.
- Accettare uno space di cui si è già membri: `409 already_member`, e l'invito resta utilizzabile. Space con 50
  membri: `409 space_full`.
- Anteprima e accettazione richiedono un account: non rivelano nulla a chi non è registrato.

Un invito nell'elenco dell'owner:

```json
{"id": "…", "status": "accepted", "created_at": "…", "expires_at": "…", "accepted_by": "anna", "accepted_at": "…"}
```

`status` è `pending`, `accepted`, `revoked` o `expired`. `accepted_by` è lo username; con `accepted_at` è `null`
finché l'invito non è accettato.

L'anteprima dice sempre dove si sta entrando, e mai chi altro c'è:

```json
{"space_id": "…", "space_name": "Casa", "palette": 2, "owner": {"username": "gabriele", "name": "Gabriele"},
 "members": 2, "expires_at": "…", "server": "https://cloud.example.org"}
```

### Membri

| Metodo e percorso | Chi | Comportamento |
| --- | --- | --- |
| `GET /v1/spaces/{space}/members` | membro | `200`, owner per primo, poi per istante d'ingresso |
| `PATCH /v1/spaces/{space}/members/{member}` | sé stesso; l'owner per chiunque | `{"name"}`; `204` |
| `DELETE /v1/spaces/{space}/members/{member}` | l'owner rimuove; un membro esce | `204` |

```json
{"id": "…", "user_id": "…", "username": "anna", "name": "Anna", "role": "member", "joined_at": "…"}
```

- `id` è la **membership**: indica una persona in questo space. È ciò che portano `updated_by` e il `who` di una
  task. Chi esce e rientra riceve una membership nuova.
- La membership dell'owner non si elimina: `403`, chiunque lo chieda. Un membro non ne rimuove un altro: `403`.
- Una membership di un altro space o sconosciuta: `404`.

### Uno space che sparisce

Uno space sparisce per un account alla volta, con un motivo, che arriva nell'istantanea degli space:

| Evento | `reason` | Per chi |
| --- | --- | --- |
| L'owner elimina lo space, o elimina il proprio account | `deleted` | ogni membro, owner compreso |
| L'owner rimuove un membro | `removed` | quel membro |
| Un membro esce | `left` | quel membro |

In nessuno di questi casi il client manda eliminazioni. Che cosa fa dei dati locali dello space (cestino, copia
privata) è una scelta del client; se li rimanda in un altro space con gli stessi ID riceve `id_taken` e dà loro ID
nuovi. Ciò che il membro uscito aveva scritto resta nello space.

Entrare, uscire, essere rimossi e cambiare nome sono cambiamenti dello space per tutti: la testa di ogni membro
avanza, chi è appena uscito compreso, e i loro dispositivi vengono avvisati.

## Sincronizzazione

`POST /v1/sync` è l'unico scambio di contenuti: le scritture del client, i loro esiti e ciò che è cambiato per lui
viaggiano nella stessa richiesta e nella stessa transazione, per tutti i tipi, così il client vede uno stato
coerente fra record che si riferiscono a vicenda.

> **Oggi** il server parla il protocollo 2 per space, progetti, note e task. Un client manda solo i tipi che
> `sync.kinds` in [`/v1/capabilities`](#capacità) nomina: un server che non li nomina tutti risponde
> `400 invalid_input` a `tasks` e a un `kind` che non c'è in `kinds`, e la sua lista `tasks` è vuota.

### Richiesta

Body fino a 4 MiB. Ogni lista può mancare.

```json
{
  "since": 120,
  "epoch": "6f0c…",
  "page": "",
  "spaces": [{"id": "…", "name": "Casa", "palette": 2, "prompt": "", "updated_at": "…"}],
  "deleted_spaces": [{"id": "…", "deleted_at": "…"}],
  "projects": [{"id": "…", "space_id": "…", "name": "Tesi", "icon": "school", "updated_at": "…", "base_revision": 0}],
  "notes": [{
    "id": "…", "space_id": "…", "project_id": null,
    "updated_at": "2026-11-16T10:00:00.000Z", "base_revision": 97,
    "data": {"schema": 1, "type": "note", "pinned": false, "archived": false, "tags": ["idee"]},
    "text": {"title": "Tesi", "body": "# Tesi\n…", "updated_at": "2026-11-16T10:00:00.000Z", "base_revision": 97,
             "blobs": [{"file": "<sha256>.webp", "w": 1200, "h": 800, "bytes": 183402}]}
  }],
  "tasks": [{
    "id": "…", "space_id": "…", "project_id": null, "note_id": "…", "parent_id": null,
    "updated_at": "2026-11-16T10:01:00.000Z", "base_revision": 0,
    "data": {"schema": 1, "title": "Scrivere il capitolo 2", "done": false}
  }],
  "deleted": [{"kind": "task", "id": "…", "deleted_at": "2026-11-16T10:02:00Z", "base_revision": 88}]
}
```

- `since`: l'ultima revisione applicata per intero; 0 per chi non ha ancora nulla.
- `epoch`: quella dell'ultima risposta; assente finché il client non ne ha una.
- `page`: il `page` della risposta precedente finché il suo `more` era vero; assente alla prima richiesta di un giro.
- `base_revision`: la revisione del record che il client aveva quando ha fatto la modifica; 0 per un record che il
  server non ha mai visto.
- `kind` in `deleted`: `project`, `note` o `task`; assente vale `project`.
- `spaces` e `deleted_spaces` seguono le regole di [`/v1/spaces/sync`](#sincronizzazione-dei-soli-space): al massimo
  100 e 1000. Uno space può portare il `look` di chi lo manda
  ([Icona e colore di ciascuno](#icona-e-colore-di-ciascuno)).
- Al massimo **200 scritture** per richiesta, contando insieme `projects`, `notes`, `tasks` e `deleted`.
- Il client manda le scritture in ordine di dipendenza, anche fra richieste successive: progetti, note, task senza
  padre, sottotask.

Sono errori dell'intera richiesta (`400 invalid_input`, nulla viene scritto): un ID o un collegamento che non è un
UUID; lo stesso ID due volte per lo stesso tipo, fra scritture ed eliminazioni; un `kind` sconosciuto o che non è
in `sync.kinds`; più di 200 scritture; `since` negativo; un `page` che il server non ha emesso, o rimandato con un
`since` oltre il suo `until`; campi degli space non validi. Un `epoch` che non è un UUID è `400`.

### Risposta

Ogni lista è presente, vuota se non c'è nulla.

```json
{
  "epoch": "6f0c…", "revision": 131, "until": 128, "next_since": 120, "more": true, "page": "eyJ1Ijo…",
  "spaces": {"revision": 131, "spaces": [], "deleted": [{"id": "…", "deleted_at": "…", "reason": "removed"}],
             "rejected": []},
  "projects": [{"id": "…", "space_id": "…", "name": "Tesi", "icon": "school", "updated_at": "…", "revision": 121}],
  "notes": [{"id": "…", "space_id": "…", "project_id": null, "updated_at": "…", "revision": 125,
             "updated_by": "…", "data": {}, "text_revision": 101}],
  "tasks": [{"id": "…", "space_id": "…", "project_id": null, "note_id": "…", "parent_id": null,
             "updated_at": "…", "revision": 126, "updated_by": "…", "data": {}}],
  "deleted": [{"kind": "note", "id": "…", "space_id": "…", "deleted_at": "…", "revision": 127}],
  "outcomes": [{"kind": "note", "id": "…", "code": "settled", "note": {}}]
}
```

- `epoch`: la storia a cui appartengono le revisioni dell'account, da conservare con il cursore.
- `revision`: la **testa** dell'account, cioè l'ultima revisione che lo riguarda. È il numero che viaggia negli
  avvisi SSE e FCM.
- `until`, `next_since`, `more`, `page`: vedi [Il giro di pull](#il-giro-di-pull).
- `spaces`: l'istantanea degli space, intera in ogni risposta: quelli di cui si è membri, quelli spariti con il
  motivo, e `rejected` (gli ID di space mandati che appartengono a qualcun altro: il client dà loro un nuovo ID).
- `updated_by`: la membership, nello space del record, di chi lo ha modificato per ultimo; `null` se non è più
  membro.
- `outcomes`: un esito per ogni scrittura, nell'ordine delle liste della richiesta (`projects`, `notes`, `tasks`,
  `deleted`), che il record cada o no nella pagina.
- `space_id` di un'eliminazione è lo space in cui il record stava. È `null` solo per le eliminazioni registrate prima
  del protocollo 2, che non conoscono lo space: arrivano soltanto all'account che le aveva fatte.

### Che cosa vede un account

- Le righe (progetti, note, task) degli space di cui è membro. Null'altro dà accesso: chi ha creato un record non
  ha su di esso più diritti di un altro membro.
- Una riga è **nuova** per lui quando la revisione della riga **oppure** quella della sua membership supera
  `since`. Chi entra in uno space ne riceve quindi tutto il contenuto al giro successivo, senza che nessuna riga
  venga riscritta; chi c'era già riceve solo ciò che è cambiato.
- Le eliminazioni con revisione oltre `since` degli space di cui è membro, o che sono stati eliminati mentre ne era
  membro (è così che riceve le tombstone del contenuto di uno space eliminato), tranne due casi: con `since = 0` non ne
  arriva nessuna (chi non ha nulla non ha nulla da eliminare), e non arriva quella di un record che può ancora
  vedere vivo in un altro suo space (il record si è spostato, non è stato eliminato).

### Il giro di pull

Una richiesta non può portare tutto, e un client deve ricevere ciò a cui un record si riferisce **prima** del
record. Un giro è quindi ordinato **per tappa, poi per revisione**:

1. progetti; 2. note; 3. task senza padre; 4. sottotask; 5. eliminazioni.

- La prima richiesta di un giro (senza `page`) fissa `until`: la testa dell'account dopo le scritture di quella
  richiesta. `until` non cambia per tutto il giro.
- Ogni pagina contiene lo stato **attuale** delle righe nuove per chi chiama, anche con revisione oltre `until`.
- Una pagina ha al massimo 500 record ed eliminazioni e circa 2 MiB di testo e `data`; contiene sempre almeno un
  record, anche se da solo supera il limite.
- Finché `more` è vero: `next_since` vale `since`, e `page` è il cursore da rimandare **con lo stesso `since`**.
  Quando `more` è falso: `page` è vuoto e `next_since` vale `until`. Il client salva `next_since` solo insieme ai
  dati applicati, e solo a giro concluso; durante il giro può salvare `page` per riprendere, altrimenti ricomincia.
- `page` è opaco: il client non lo legge e non lo costruisce. Non è un segreto.
- Niente va perso: una riga modificata durante il giro ha revisione oltre `until` e torna al giro successivo; una
  riga già consegnata e poi modificata arriva due volte. **Applicare è idempotente**: il client ignora ciò che non
  supera la revisione che ha già.
- Resta un solo caso di figlio senza genitore: entrambi creati durante il giro, il genitore dopo che la sua tappa
  era passata. Regola del client: riferimento sconosciuto **e** revisione del record oltre `until` → il record si
  salta, arriverà al giro successivo dopo il genitore.
- Le scritture possono accompagnare qualsiasi pagina; i loro esiti non dipendono dalla pagina.
- Il client continua finché ha pagine remote **o** modifiche locali da inviare, non soltanto finché `more` è vero.

### Reset

Un `since` o una `base_revision` oltre la testa dell'account, oppure un `epoch` diverso da quello dell'account,
producono `409` e nessuna scrittura:

```json
{"error": {"code": "reset_required", "message": "reset_required"}, "epoch": "…"}
```

Succede dopo il ripristino del database da un backup (l'operatore ruota le epoche con `migrate rotate-epochs`). Il
client non tocca i propri dati: azzera il cursore e la `base_revision` di ogni riga, conserva il nuovo `epoch` e
ripete il primo collegamento. Ciò che il server non ha più torna su; ciò che è uguale non produce nuove revisioni.

### La regola dei conflitti

Una sola, per progetti, intestazioni delle note, testi delle note, task ed eliminazioni.

1. `base_revision` **uguale** alla revisione corrente: la modifica è stata fatta a partire da ciò che il server ha.
   È accettata, qualunque cosa dicano gli orologi.
2. **Altrimenti** qualcun altro ha scritto nel frattempo, e decide il tempo: la modifica è accettata solo se il suo
   istante è **strettamente successivo** a quello salvato **e non è nel futuro** rispetto all'orologio del server.
   A parità resta il server. Un istante futuro con base superata perde: un nuovo invio da un orologio avanti non
   deve sovrascrivere ciò che è arrivato dopo il primo.

Un istante accettato viene salvato non oltre l'orologio del server, così un dispositivo con l'orologio avanti non
vince ogni modifica successiva. Un invio ripetuto con gli stessi dati non avanza la revisione e riceve lo stato
corrente nell'esito. Per un record eliminato «ciò che il server ha» è la sua tombstone: rimandarlo a partire dalla
revisione della tombstone lo ripristina.

Non c'è fusione di campi. Per il testo delle note la regola è la stessa, e in più ciò che non vince viene
conservato: vedi [Versioni](#versioni).

### Esiti

Ogni scrittura ha un esito, con il record com'è sul server dopo la richiesta.

```json
{"kind": "note", "id": "…", "code": "settled", "note": {}, "saved_version": "…", "missing_blobs": ["<sha256>"]}
```

| `code` | Tipi | Significato | Che cosa fa il client |
| --- | --- | --- | --- |
| `settled` | tutti | Accettata, oppure ha perso contro uno stato più recente. Porta il record, o `deleted` se è eliminato | Prende il record restituito, se non ha cambiato la riga dopo l'invio |
| `invalid` | tutti | Il record da solo non è accettabile; `reason` dice il campo. Nulla è stato salvato, e gli altri record proseguono | Lo segna come non sincronizzabile e non lo rimanda finché non cambia |
| `invalid_space` | tutti | Chi chiama non è membro dello space del record, o lo space non esiste | Lo space è sparito per lui: vedi l'istantanea |
| `id_taken` | note, task | L'ID è di un record che chi chiama non può vedere, oppure la scrittura creerebbe un record il cui ID vive in un altro space | Dà al proprio record un nuovo UUID, aggiorna i collegamenti locali e lo rimanda |
| `text_required` | note | La scrittura creerebbe o ripristinerebbe la nota e non porta `text` | La rimanda con il testo |
| `foreign_id` | progetti | L'ID è di un progetto che chi chiama non può vedere | Dà al progetto un nuovo ID |
| `joined` | progetti | Lo space aveva già un progetto con quel nome; l'esito porta quello | Unisce il proprio a quello |
| `name_taken` | progetti | Rinomina sul nome di un altro progetto; l'esito porta lo stato corrente | Tiene il nome di prima |

- `invalid`, `invalid_space`, `id_taken` e `foreign_id` non portano mai un record: non devono dire nulla di ciò che
  chi chiama non può vedere.
- `saved_version` (note): la versione in cui è stato conservato il testo di questa scrittura quando non è diventato
  quello della nota.
- `missing_blobs` (note): le impronte delle immagini dichiarate dal testo della nota com'è sul server che il suo space
  non ha, nell'ordine di `text.blobs`. C'è in ogni esito che porta la nota, anche senza `text` nella scrittura (uno
  spostamento); assente quando non manca nulla. La nota è salvata lo stesso.
- Un esito `settled` può riportare collegamenti svuotati dal server: vedi [Integrità](#integrità).

### Ordine nella transazione

1. Creazioni e modifiche degli space.
2. Eliminazioni dei progetti (liberano i nomi), poi progetti.
3. Note, nell'ordine inviato.
4. Task: prima quelle senza padre, poi le altre.
5. Eliminazioni di note e task.
6. Eliminazioni degli space, ciascuna con le tombstone di ciò che contiene ancora.
7. Riparazione dei collegamenti sullo stato finale.
8. Lettura degli esiti, della pagina di pull e dell'istantanea degli space.

Le eliminazioni dopo le scritture permettono a ciò che la richiesta sposta di uscire dal genitore prima che il
genitore sparisca: una nota spostata fuori da uno space che la stessa richiesta elimina non lo segue.

### Integrità

Il server custodisce i collegamenti (`project_id`, `note_id`, `parent_id`). Le regole si applicano allo **stato
finale** della richiesta, quindi una task può arrivare nella stessa richiesta della nota o del padre a cui si
riferisce. Ogni riparazione dà alla riga una **nuova revisione senza cambiarne `updated_at` né `updated_by`**: il
server ha riparato il record, nessuno lo ha modificato.

| Evento | Effetto |
| --- | --- |
| Progetto eliminato | Le sue note e task restano nello space, con `project_id` vuoto |
| Progetto spostato in un altro space | Le sue note e task lo seguono |
| Nota eliminata | `note_id` vuoto sulle sue task, che restano |
| Task eliminata | `parent_id` vuoto sulle sue sottotask, che restano |
| Space eliminato | Tombstone per i suoi progetti, note e task; ciò che la stessa richiesta sposta altrove resta vivo |
| Collegamento a un bersaglio assente, eliminato o **in un altro space** | Il collegamento è salvato vuoto; il record è salvato lo stesso |
| Sottotask il cui padre ha a sua volta un padre | `parent_id` vuoto: due livelli al massimo. In una catena P ← T ← C si svuota il collegamento più profondo, quello di C |
| Nota che cambia space | Le sue immagini sono disponibili anche nello space di arrivo |

Il client che elimina o sposta applica già le proprie regole e manda le righe che ne escono cambiate; il server lo
rifà perché un altro dispositivo, non in linea, può aver collegato qualcosa a ciò che nel frattempo è sparito.

### ID e space

Gli ID di note e task sono **unici su tutto il server**, per tipo: un membro di due space non deve mai ricevere due
record diversi con lo stesso ID. (Una nota e una task possono avere lo stesso ID.)

Per decidere di chi è un ID contano le tombstone degli space di cui chi scrive è membro **ora**: un ID noto solo dalla
tombstone di uno space eliminato, o di uno space da cui si è usciti, è di un altro (`id_taken`, e per i progetti
`foreign_id`), anche se quella tombstone arriva nel pull a chi era membro quando lo space è stato eliminato.

- Un ID che vive in uno space di cui chi chiama non è membro, o noto solo da tombstone di space simili: `id_taken`.
- **Una creazione non sposta mai un record esistente**: una scrittura con `base_revision` 0 per un ID che vive in
  un altro space riceve `id_taken`, anche se chi scrive è membro di entrambi. Altrimenti la copia della demo o di
  un backup di un membro porterebbe via la nota di un altro. Nello stesso space si unisce per ID, con la regola dei
  conflitti.
- **Spostare** un record in un altro proprio space è una modifica come le altre (`space_id` nuovo, base giusta). Chi
  è membro solo dello space di partenza riceve un'eliminazione con quello `space_id`; chi è membro di entrambi
  riceve il record nel nuovo space e nessuna eliminazione. Una nota che cambia space prende un nuovo
  `text_revision`: il suo testo viaggia di nuovo.

### Progetti

Un progetto è tipizzato: `id`, `space_id`, `name`, `icon`, `updated_at`. Il server ne legge il nome perché unisce i
progetti omonimi.

- `icon` è la chiave della sua icona, come l'app le chiama da Pallino 0.25 (`school`, `travel`): una parola
  minuscola di al massimo 32 caratteri (lettere, cifre, `-` e `_`, a cominciare da una lettera), `""` per nessuna.
  Il server non sa quali icone esistono: una chiave che il client non conosce si disegna come un progetto senza
  icona. Il client la manda solo a un server che annuncia `sync.project_icons` ([Capacità](#capacità)): uno di
  prima rifiuta il campo con `400`.
- Nella richiesta `icon` assente o `null` vuol dire «non lo dico»: il progetto tiene l'icona che ha. È ciò che
  mandano i client di prima, che così rinominano o spostano un progetto senza togliergli l'icona. Una scrittura che
  cambia solo l'icona è una modifica come le altre: nuova revisione, regola dei conflitti, nessuna fusione con il
  nome di un'altra.
- Nella risposta `icon` c'è sempre, `null` finché nessun client che conosce le icone ha scritto il progetto: quelli
  di prima della migrazione `016` e quelli fatti da allora dai client di prima. Chi riceve `null` tiene l'icona che
  ha; un client che vede `project_icons` per la prima volta può mandare le icone dei suoi progetti, a partire dalla
  revisione che ha.
- Un progetto che si unisce a un omonimo (`joined`) prende l'icona di quello.

- Creazioni concorrenti con lo stesso nome normalizzato nello stesso space convergono sul primo progetto salvato:
  esito `joined` con l'ID canonico, stabile nei nuovi invii. Vale anche fra due membri.
- Rinomine che collidono con un progetto esistente: `name_taken` e lo stato corrente.
- Un progetto spostato fuori da uno space che la stessa richiesta elimina non segue la cascata; se nella
  destinazione c'è già il suo nome si unisce a quel progetto.
- `reason` di `invalid`: `name` (vuoto, oltre 100 caratteri o con a capo), `icon` (non è una chiave né `""`),
  `updated_at`, `base_revision`.

### Note

Una nota ha tre parti:

| Parte | Campi | Come viaggia |
| --- | --- | --- |
| Busta | `id`, `space_id`, `project_id` | Il server la legge |
| Intestazione | `data`, con `updated_at` e `base_revision` della nota | Opaca: vedi [DATA.md](DATA.md). Liste, bookmark e template sono note con un altro `type` in `data` |
| Testo | `text`: `title`, `body`, `blobs`, con `updated_at` e `base_revision` propri | A parte: fissare una nota non rimanda il suo testo |

- **Intestazione e testo sono decisi separatamente**, ciascuno con la regola dei conflitti: l'intestazione contro
  `revision` e `updated_at` della nota, il testo contro `text_revision` e l'istante del testo. Fissare una nota su
  un dispositivo non entra in conflitto con chi ne sta scrivendo il testo su un altro.
- `revision` è il posto della nota nel flusso (l'ultima modifica, di intestazione o testo); `text_revision` quello
  dell'ultima modifica del testo, ed è ciò che il client rimanda come base del testo.
- Il client manda `text` **solo se il testo è cambiato lì**. Una nota che il server non ha, o che ha eliminata, non
  può nascere senza: `text_required`.
- Il server conserva `data` e lo restituisce **uguale come JSON**: stessi campi e valori, non necessariamente
  stesso ordine o stessi spazi. Titolo e corpo tornano byte per byte: il server non riscrive gli a capo.
- `reason` di `invalid`, il primo che vale: `updated_at`; `base_revision`; `data` (non è un oggetto JSON, supera
  4 KiB, o contiene ciò che il database non conserva: `\u0000`, un surrogato spaiato); `text.updated_at`; `text.base_revision`; `title` (oltre 500 caratteri, con a capo o NUL); `body` (titolo
  e corpo oltre 1 MiB, o NUL); `blobs` (più di 100, un nome che non è `<sha256>.<estensione>`, un'immagine due
  volte, dimensioni negative).

#### Quando viaggia il testo

- **Nel pull**: una nota porta `text` quando `text_revision`, o la revisione della membership di chi chiama,
  supera `since`. Altrimenti porta solo `text_revision`, che il client ha già.
- **In un esito**: la nota porta `text` solo quando il client ha mandato un testo e quello del server è un altro
  (ha perso): il client prende quello del server. Se ha scritto ancora mentre la risposta viaggiava, non applica
  nulla: il giro successivo ripete il confronto.
- **Nel ripristino di una versione**: sempre.

```json
"text": {"title": "Tesi", "body": "…", "updated_at": "…", "updated_by": "…", "blobs": []}
```

#### Eliminare una nota

L'eliminazione è decisa dalla regola dei conflitti contro il **più recente** fra l'istante dell'intestazione e
quello del testo: un'eliminazione più vecchia dell'ultima cosa scritta perde, e l'esito riporta la nota. Se vince, le
versioni della nota spariscono con lei: il testo resta nel cestino del dispositivo che l'ha eliminata o che lo stava
scrivendo, non sul server.

### Task

Una task è **un'unità sola**: `id`, `space_id`, i tre collegamenti e `data`, con un `updated_at` e una
`base_revision`. Vince l'ultima modifica del record intero.

- Punto debole noto: un dispositivo completa una task non in linea, un altro la rinomina dopo e sincronizza per
  primo; il completamento, più vecchio e con base superata, perde. È raro, visibile e rimediabile a mano. Dividere
  la task in gruppi di campi è un'evoluzione possibile, da decidere con dati d'uso.
- `reason` di `invalid`, il primo che vale: `updated_at`; `base_revision`; `data` (non è un oggetto JSON, supera
  16 KiB, o contiene `\u0000` o un surrogato spaiato, come per le note); `parent_id` (la task stessa).
- Un collegamento a qualcosa che non c'è non è un errore: la task è salvata senza (vedi [Integrità](#integrità)).
- Un nuovo invio uguale (stesso space, collegamenti e `data`) non avanza la revisione. Una task che ha perso porta
  nell'esito lo stato del server; una task eliminata nel frattempo porta la sua tombstone in `deleted`.
- Nel giro una task arriva nella tappa di ciò che è quando la pagina viene letta: senza padre fra le task, con un padre
  fra le sottotask.

```json
{"id": "…", "space_id": "…", "project_id": null, "note_id": "…", "parent_id": null,
 "updated_at": "2026-11-16T10:01:00Z", "revision": 126, "updated_by": "…", "data": {"schema": 1, "title": "…"}}
```

Un'eliminazione di una task, nella risposta e nell'esito, è come le altre, con `kind: "task"`:

```json
{"kind": "task", "id": "…", "space_id": "…", "deleted_at": "2026-11-16T10:02:00Z", "revision": 127}
```

## Versioni

**Vince l'ultima modifica, e niente va perso.** Quando il testo di una nota cambia, ciò che non resta come testo
della nota viene conservato come versione, con autore e data.

| Quando | `reason` |
| --- | --- |
| Un testo accettato ne sostituisce un altro: quello sostituito diventa una versione | `overwritten` |
| Un testo arriva da chi non aveva visto quello corrente ed è più vecchio: resta quello corrente, e il testo arrivato diventa una versione. L'esito lo dice con `saved_version` | `lost` |

Non si conserva una versione quando:

- lo **stesso account** sostituisce il proprio testo, a partire da esso, entro **10 minuti** da quando il server lo
  ha ricevuto: sta ancora scrivendo. Un testo sostituito da un altro account, o dallo stesso con una base superata
  (un suo altro dispositivo), si conserva sempre;
- il testo è uguale a quello corrente della nota o all'ultima versione salvata: lo stesso testo non si conserva due
  volte di seguito. Un testo uguale a quello del server non è un conflitto.

Una nota tiene le sue ultime **50** versioni. Le versioni seguono la nota quando cambia space, e spariscono con lei
quando viene eliminata. Non viaggiano nella sincronizzazione: si chiedono quando qualcuno le vuole guardare.

| Metodo e percorso | Comportamento |
| --- | --- |
| `GET /v1/notes/{note}/versions` | `200`, dalla più recente, **senza** `body` |
| `GET /v1/notes/{note}/versions/{version}` | `200`, una versione con il `body` |
| `POST /v1/notes/{note}/versions/{version}/restore` | Nessun body. `200 {"note": {…}}` |

```json
{
  "id": "…", "title": "Tesi", "body": "…", "bytes": 18240,
  "text_updated_at": "2026-11-16T09:00:00Z", "saved_at": "2026-11-16T10:00:03Z",
  "reason": "lost", "author": {"member_id": "…", "name": "Anna"}
}
```

- `text_updated_at` è quando l'autore lo ha scritto, `saved_at` quando il server lo ha messo da parte.
- `author.member_id` è `null` se l'autore non è più membro; `author.name` è il nome che aveva nello space.
- Per ogni membro dello space della nota. Nota inesistente, eliminata o non visibile, versione di un'altra nota:
  `404`. ID che non è un UUID: `400`.
- **Ripristinare** rende di nuovo quel testo il testo della nota, come una modifica fatta ora da chi chiama: nuova
  `revision` e `text_revision`, intestazione intatta. Il testo sostituito diventa una versione (sempre, anche entro i
  10 minuti); la versione ripristinata resta nell'elenco. Ogni dispositivo, anche quello di chi ha ripristinato, la
  riceve al giro successivo. Ripristinare il testo che la nota ha già non cambia nulla.

## Immagini

Le immagini delle note sono file nominati dal loro SHA-256. Stanno **nello space**, non nell'account: ogni membro
deve poter scaricare le immagini delle note condivise.

| Metodo e percorso | Comportamento |
| --- | --- |
| `PUT /v1/spaces/{space}/blobs/{sha256}` | Il body è il file. `204`, anche se c'era già |
| `GET /v1/spaces/{space}/blobs/{sha256}` | `200` con il file |
| `HEAD /v1/spaces/{space}/blobs/{sha256}` | Le stesse intestazioni, senza body |

- `{sha256}`: 64 caratteri esadecimali minuscoli. Tipi accettati: `image/webp`, `image/png`, `image/jpeg`,
  `image/gif`.
- `PUT` richiede `Content-Type` del tipo giusto e `Content-Length`. Il server verifica, in quest'ordine: token
  (`401`); `{space}` UUID e `{sha256}` (`400 invalid_input`); `Content-Type` (`415`); `Content-Length` presente
  (`411 length_required`, per esempio un caricamento a pezzi) e al massimo 10 MiB (`413 blob_too_large`, senza
  leggere il body); membership (`404`) e posto (`413 quota_exceeded`); tipo dai primi byte (`415`); impronta
  (`400 hash_mismatch`). Un body più corto del suo `Content-Length` è `400 invalid_input`. Se qualcosa non torna non
  resta nulla. Uno space ha posto per 1 GiB di immagini.
- Un'immagine che lo space ha già risponde `204` subito, senza leggere il body e senza contare di nuovo nel posto.
- `GET` risponde con `Content-Type`, `Content-Length`, `ETag: "<sha256>"` e
  `Cache-Control: private, max-age=31536000, immutable`; accetta `If-None-Match` e `Range`.
- Per i membri dello space. Uno space che non ha l'immagine risponde `404` anche se lo stesso file esiste per un
  altro space: nessuna deduplicazione è visibile al client.
- Il testo di una nota dichiara le sue immagini in `text.blobs`: `file` è `<sha256>.<estensione>`, con `w`, `h` in
  pixel e `bytes`. Il server non legge il Markdown.
- Ordine: il client carica le immagini prima della nota che le cita, quando può. Se manca qualcosa la nota è
  accettata lo stesso e l'esito porta `missing_blobs`; chi riceve una nota con un'immagine che risponde `404` mostra
  il segnaposto e riprova. Caricamenti e scaricamenti stanno fuori dal giro di sync.
- Un'immagine che nessuna nota viva dello space (né una sua versione) cita da più di 45 giorni viene rimossa. Le
  immagini di uno space eliminato, anche con l'account del suo owner, spariscono con lui; il file, se nessun altro
  space lo ha, alla pulizia oraria successiva.
- Una nota che cambia space porta le sue immagini nello space di arrivo, se c'è posto: quelle che non ci stanno
  tornano in `missing_blobs`.
- Un server senza posto per le immagini (`BLOB_DIR` non impostato) risponde `503 disabled` alle tre route, prima di
  guardare il token, e lo annuncia con `sync.blobs = false`; le note con immagini si sincronizzano lo stesso, con
  tutte le immagini in `missing_blobs`.

## Chiavi API

Una chiave lascia che un programma (un server MCP, uno script) agisca **per l'account** entro ciò che l'account gli
concede: per ogni space, quali tipi di contenuto, e per ogni tipo quali azioni. Una chiave non raggiunge mai più del
suo account: il permesso su uno space è legato alla membership, e il ruolo decide comunque (`cloud.Can`).

### Gestione, con la sessione

| Metodo e percorso | Comportamento |
| --- | --- |
| `POST /v1/keys` | `{"name","password","expires_at","grants"}`; `201` con la chiave e il suo `secret` |
| `GET /v1/keys` | `200`, le chiavi dell'account dalla più recente, senza segreto |
| `PATCH /v1/keys/{key}` | `{"name"}` rinomina; `{"grants","password"}` sostituisce tutti i permessi. `200` con la chiave |
| `DELETE /v1/keys/{key}` | Revoca: `204`. La richiesta successiva della chiave è `401` |

```json
{
  "id": "…", "name": "Claude Desktop", "created_at": "…", "expires_at": null, "last_used_at": "…",
  "expired": false,
  "grants": [{"space_id": "…", "actions": {"note": ["read", "create"], "task": ["read", "complete", "reschedule"]}}],
  "secret": "pallino_…"
}
```

- Il segreto è `pallino_` seguito da 43 caratteri base64url. Il server ne conserva solo l'impronta SHA-256, come
  per gli inviti: `secret` c'è **solo** nella risposta di `POST`, e non si può rileggere.
- Creare una chiave, e cambiarne i permessi, chiede di nuovo la password (`401 invalid_credentials` se è
  sbagliata): una chiave sopravvive alla sessione che la crea, e un access token rubato non deve diventare un
  accesso che dura. Rinominare non la chiede. Queste due route hanno il limite di frequenza del login.
- `name`: 1–100 caratteri, senza a capo. `expires_at`: facoltativo, nel futuro (`400` con `field: "expires_at"`
  altrimenti); `null` non scade. Una chiave scaduta è `401` e resta nell'elenco con `expired: true` finché non la si
  revoca.
- `grants`: al massimo 100 space, ciascuno una volta, ciascuno con almeno un'azione (`400`, `field: "grants"`).
  Ogni tipo ha le sue azioni (tabella sotto); un'azione che il tipo non conosce, ripetuta, o un'azione diversa da
  `read` e `create` senza `read` sullo stesso tipo sono `400`, `field: "actions"`: chi modifica o elimina un record
  lo vede. Uno space di cui l'account non è membro: `404`, e nessuna chiave viene creata. Una chiave senza permessi
  è valida e non raggiunge nulla.
- Al massimo 20 chiavi per account, scadute comprese: `409 too_many_keys`.
- Una chiave di un altro account, o sconosciuta: `404`.
- `last_used_at` si muove al più una volta al minuto.
- Il permesso su uno space sparisce con la membership: chi esce, è rimosso o vede eliminato lo space lo perde su
  ogni sua chiave, e rientrare non lo riporta. Cambiare la password **non** revoca le chiavi; eliminare l'account sì.

### Le azioni

| Tipo | Azione | Che cosa permette |
| --- | --- | --- |
| `project` | `read` | Elencare i progetti dello space |
| | `create` | Creare un progetto |
| | `rename` | Rinominarlo |
| | `delete` | Eliminarlo: note e task restano nello space senza progetto |
| `note` | `read` | Elencare e leggere le note |
| | `create` | Creare una nota, con tipo, fissata, archiviata, tag e progetto |
| | `edit` | Cambiare `title` e `body` |
| | `organize` | Cambiare `pinned`, `archived`, `tags`, `project_id` |
| | `delete` | Eliminarla, con le sue versioni |
| `task` | `read` | Elencare e leggere le task |
| | `create` | Creare una task, con tutti i suoi campi |
| | `complete` | Cambiare `done`: completare (vedi sotto) o rimettere da fare |
| | `reschedule` | Cambiare `due`, `time`, `deadline`, `deadline_time` |
| | `edit` | Cambiare ogni altro campo, collegamenti compresi |
| | `delete` | Eliminarla: le sottotask restano senza padre |

Una modifica chiede **tutte** le azioni dei campi che nomina: `{"done": true, "due": "…"}` chiede `complete` e
`reschedule`. Mancandone una è `403 forbidden` e non cambia nulla.

### Con la chiave

`Authorization: Bearer pallino_…`. Una chiave apre **solo** le route `/v1/agent/…` e [`/mcp`](#server-mcp), e una sessione non le apre:
nell'uno e nell'altro caso `401`. Chiave revocata, scaduta o sconosciuta: `401`.

| Metodo e percorso | Azione | Comportamento |
| --- | --- | --- |
| `GET /v1/agent/spaces` | | `200 {"spaces": […]}`: gli space che la chiave raggiunge |
| `GET /v1/agent/spaces/{space}/projects` | `read` | `200 {"projects": […]}`, per nome |
| `POST /v1/agent/spaces/{space}/projects` | `create` | `{"name","icon"}`, `icon` facoltativo; `201` con il progetto. Nome già nello space: `409 name_taken` |
| `PATCH /v1/agent/projects/{project}` | `rename` | `{"name","icon","revision"}`, nome e icona facoltativi: ciò che manca resta com'è; `200` |
| `DELETE /v1/agent/projects/{project}` | `delete` | `204` |
| `GET /v1/agent/spaces/{space}/notes` | `read` | `200 {"notes": […], "more"}`, senza `body`, dalla modifica più recente |
| `GET /v1/agent/notes/{note}` | `read` | `200`, con `body` |
| `POST /v1/agent/spaces/{space}/notes` | `create` | `{"title","body","type","pinned","archived","tags","project_id"}`, tutti facoltativi; `201` |
| `PATCH /v1/agent/notes/{note}` | per campo | `{"title","body","pinned","archived","tags","project_id","revision"}`; `200` |
| `DELETE /v1/agent/notes/{note}` | `delete` | `204` |
| `GET /v1/agent/spaces/{space}/tasks` | `read` | `200 {"tasks": […], "more"}`, per giorno (quelle senza per ultime), poi dalla più recente |
| `GET /v1/agent/tasks/{task}` | `read` | `200` |
| `POST /v1/agent/spaces/{space}/tasks` | `create` | I campi di una task (sotto), `title` obbligatorio, e `today`; `201` |
| `PATCH /v1/agent/tasks/{task}` | per campo | I campi di una task, `done`, `started`, `today`, `revision`; `200` |
| `DELETE /v1/agent/tasks/{task}` | `delete` | `204` |

Che cosa risponde una chiave che non può:

- Uno space che non raggiunge, e un record che non esiste, che l'account non vede o che la chiave non può leggere
  (manca `read` sul suo tipo): `404`, sempre la stessa risposta. Una chiave non sa mai che esiste ciò che non legge.
- Un'azione che manca in uno space che raggiunge: `403 forbidden`. Una chiave con solo `create` crea e riceve ciò che
  ha creato, ma l'elenco è `403` e il record letto per ID `404`.
- `revision`, se non è 0, è quella da cui è stata fatta la modifica: se il record ne ha un'altra, `409 conflict` e
  nulla cambia. Senza, la modifica vale su ciò che il server ha.
- Un valore che il record non può prendere: `400 invalid_input` con `field`, il nome del campo (o del parametro).
  Un campo sconosciuto nel body è `400 invalid_json`; un parametro sconosciuto o ripetuto è `400` con il suo nome.

```json
{"error": {"code": "invalid_input", "message": "invalid due", "field": "due"}}
```

Uno space come lo vede una chiave:

```json
{"id": "…", "name": "Casa", "role": "owner", "membership_id": "…",
 "members": [{"id": "…", "name": "Gabriele", "role": "owner"}, {"id": "…", "name": "Anna", "role": "member"}],
 "actions": {"note": ["read", "create"], "task": ["read", "complete"]}}
```

`membership_id` è l'account in quello space: è ciò che va in `who` per assegnargli una task; gli altri `id` di
`members` sono gli altri membri.

Un progetto come lo vede una chiave è quello della sincronizzazione, `icon` compresa (vedi [Progetti](#progetti)):

```json
{"id": "…", "space_id": "…", "name": "Tesi", "icon": "school", "updated_at": "…", "revision": 131}
```

`rename` cambia il nome e l'icona. Nel body `icon` assente o `null` la lascia com'è, `""` la toglie; una chiave che
non è valida è `400 invalid_input` con `field` `icon`.

### Note e task come le vede una chiave

Una chiave non vede `data` (DATA.md): vede i suoi campi per nome, letti come li legge l'app (un valore che manca o
che non si capisce vale il suo default), e li scrive come li scrive l'app. Ciò che il server non conosce resta com'è.

Il `body` di una nota è il Markdown dell'app, con due segni suoi che il server non legge: una riga
`[[ts:<id>|Titolo]]` è la task con quell'ID messa nella nota (da Pallino 0.25; il titolo è quello di allora, per chi
non ha la task), e `<!-- pallino: done-last -->` sulla riga sopra una lista la tiene con le voci spuntate in fondo
(da 0.23). Il server salva il body che riceve: una chiave che lo riscrive riporta questi segni com'erano.

```json
{"id": "…", "space_id": "…", "project_id": null, "type": "list", "title": "Spesa", "body": "- latte\n- pane",
 "pinned": false, "archived": false, "tags": ["casa"], "created_at": "…", "updated_at": "…", "revision": 131,
 "updated_by": "…"}
```

```json
{"id": "…", "space_id": "…", "project_id": null, "note_id": null, "parent_id": null,
 "title": "Corsa", "desc": "", "due": "2026-11-19", "time": "07:30", "deadline": null, "deadline_time": "",
 "prio": 2, "duration_minutes": 30, "tags": [], "who": "", "location": "", "done": false, "started": false,
 "recurrence": {"unit": "day", "interval": 1, "from_completion": false}, "habit": {"total": 12, "streak": 4, "best": 9},
 "updated_at": "…", "revision": 132, "updated_by": "…"}
```

- Giorni `AAAA-MM-GG`, ore `HH:MM` sulle 24 ore (nel `data` l'app le tiene come `5:00 PM`); `""` o `null` è
  nessuna ora. `habit` c'è solo per una task ricorrente.
- `type` di una nota: `note`, `list`, `template`, `bookmark`; si sceglie alla creazione (default `note`). Un template
  non è mai fissato né archiviato (`400`). `body` con `\r\n` diventa `\n`.
- `prio` 1–4; `duration_minutes` 1–1440 o `null`; `tags` al massimo 3, senza ripetizioni a meno di maiuscole, 1–50
  caratteri; `title` di una task fino a 500 caratteri senza a capo; `who` fino a 100 e `location` fino a 200, senza
  a capo; `recurrence` `null` o un'unità (`day`, `week`, `month`, `year`, `weekday`) con `interval` 1–999 (1 per
  `weekday`).
- I collegamenti (`project_id`, `note_id`, `parent_id`) devono essere record vivi dello **stesso space**, e le task
  restano su due livelli: un padre che ha a sua volta un padre, la task stessa, o un padre per una task che ha
  sottotask sono `400 parent_id`. Dove un dispositivo vedrebbe il collegamento svuotato, una chiave riceve l'errore.
  Le chiavi non spostano record fra space.
- Una task spostata a un giorno o un'ora successivi, se era avviata a mano, torna da fare, salvo che la stessa
  modifica la avvii; una ricorrente ha sempre un giorno (oggi, o il primo giorno feriale) e il suo giorno del mese.
  Lo fa l'app quando salva una task, e lo fa il server.

#### Completare una task

`{"done": true}` completa l'occorrenza, come nell'app:

- una task senza ricorrenza diventa fatta, e non più avviata;
- una task **ricorrente** resta da fare e torna alla **prossima data** della sua regola dopo `today` (dal suo giorno,
  o da `today` se non ne ha): finché la ricorrenza c'è, continua a ripresentarsi. `habit` conta il completamento,
  restano solo i promemoria relativi (`before N`), e le sue sottotask senza ricorrenza tornano da fare, spostate di
  altrettanti giorni;
- `{"done": false}` rimette da fare una task fatta; completare una task già fatta non cambia nulla.

`today` è il giorno di chi chiama, `AAAA-MM-GG`: il server non conosce il fuso dell'utente. Senza, vale il giorno UTC
del server; più di un giorno lontano da esso è `400 today`.

#### Elenchi

Parametri di `GET …/notes`: `q` (nel titolo o nel corpo, maiuscole a parte), `type`, `archived` (`true`, `false`),
`project_id`. Di `GET …/tasks`: `q` (nel titolo o nella descrizione), `done`, `due_from`, `due_to` (giorni, compresi:
una task senza giorno è fuori da ogni limite), `project_id`, `note_id`, `parent_id`. Per entrambi `limit` (1–200,
default 50) e `offset` (0–100000); `more` dice se c'è un'altra pagina.

### Che cosa fa una scrittura

Una scrittura di una chiave è una modifica **dell'account**, fatta ora. Passa dalle stesse regole della
sincronizzazione, con `base_revision` la revisione corrente del record: prende una revisione, muove la testa di ogni
membro dello space (SSE e FCM avvisano), lascia le tombstone, ripara i collegamenti; `updated_by` è la membership
dell'account. I telefoni la ricevono al giro successivo come quella di un altro suo dispositivo.

Un testo di nota che una chiave sostituisce diventa **sempre** una versione (`overwritten`), anche entro i 10 minuti
in cui l'autore che continua a scrivere non ne accumula: un programma che riscrive una nota non è il suo autore che
sta ancora scrivendo.

## Server MCP

`POST /mcp`, con una chiave API: un client di intelligenza artificiale (Claude Code, claude.ai…) usa Pallino con il
[Model Context Protocol](https://modelcontextprotocol.io). Deriva da
[pallino-mcp](https://github.com/gorlix/pallino-mcp) di Alessandro Gorla.

- **Trasporto**: Streamable HTTP senza sessioni. Un messaggio JSON-RPC 2.0 per richiesta, una risposta JSON; nessuno
  stream, nessun batch. `GET` e `DELETE` sono `405`.
- **Versioni**: `2026-07-28` (la versione in ogni richiesta, in `_meta` e nelle intestazioni `MCP-Protocol-Version`,
  `Mcp-Method`, `Mcp-Name`; `server/discover`) e, con `initialize`, `2025-11-25`, `2025-06-18`, `2025-03-26`.
- **Accesso**: `Authorization: Bearer pallino_…`; senza, o con una chiave non valida, `401`. Non c'è OAuth. Una
  richiesta con `Origin` è accettata solo da `PUBLIC_URL`, `https://claude.ai` e `https://claude.com`: altrimenti
  `403`.
- **Tool**: uno per ogni route di `/v1/agent/…`, più `pallino_complete_task`. Gli argomenti hanno i nomi dei campi e
  dei parametri della route; gli ID del percorso sono `space_id`, `project_id`, `note_id`, `task_id`.

| Tool | Route |
| --- | --- |
| `pallino_list_spaces` | `GET /v1/agent/spaces` |
| `pallino_list_projects`, `pallino_create_project` | `GET`, `POST …/spaces/{space}/projects` |
| `pallino_rename_project`, `pallino_delete_project` | `PATCH`, `DELETE …/projects/{project}` |
| `pallino_list_notes`, `pallino_create_note` | `GET`, `POST …/spaces/{space}/notes` |
| `pallino_get_note`, `pallino_update_note`, `pallino_delete_note` | `GET`, `PATCH`, `DELETE …/notes/{note}` |
| `pallino_list_tasks`, `pallino_create_task` | `GET`, `POST …/spaces/{space}/tasks` |
| `pallino_get_task`, `pallino_update_task`, `pallino_delete_task` | `GET`, `PATCH`, `DELETE …/tasks/{task}` |
| `pallino_complete_task` | `PATCH …/tasks/{task}` con `done`, vero se manca |

- Il risultato è il JSON della route, come testo. Ciò che la route rifiuta è un risultato con `isError`, che dice il
  codice, il campo e che cosa fare: il modello può correggersi. Una chiave revocata è `401` anche qui.
- Un errore del protocollo è un `error` JSON-RPC: `-32700` JSON non valido, `-32600` non una richiesta, `-32601`
  metodo sconosciuto, `-32602` parametri o tool sconosciuti, `-32020` intestazioni diverse dal body, `-32022`
  versione non parlata.
- Conta nel limite di frequenza delle altre route, una volta per messaggio.

## Capacità

`GET /v1/capabilities`, senza autenticazione:

```json
{
  "push_project_id": "",
  "password_reset": true,
  "sync": {
    "protocol": 2, "kinds": ["project", "note", "task"], "sharing": true, "versions": true, "blobs": true,
    "project_icons": true, "space_looks": true,
    "limits": {
      "body_bytes": 4194304, "writes": 200, "page_records": 500, "page_bytes": 2097152,
      "note_title_chars": 500, "note_text_bytes": 1048576, "note_data_bytes": 4096, "task_data_bytes": 16384,
      "note_blobs": 100, "blob_bytes": 10485760, "space_blob_bytes": 1073741824,
      "space_members": 50, "space_invitations": 20, "note_versions": 50
    }
  },
  "agent": {
    "keys": 20, "page": 200,
    "actions": {"project": ["read", "create", "rename", "delete"],
                "note": ["read", "create", "edit", "organize", "delete"],
                "task": ["read", "create", "edit", "complete", "reschedule", "delete"]}
  }
}
```

- Senza `sync` il server parla il protocollo 1: solo space e progetti.
- `blobs` è vero quando il server ha un posto per le immagini (`BLOB_DIR`).
- `project_icons` è vero: l'icona di un progetto viaggia con lui (`icon`, vedi [Progetti](#progetti)). Un server
  senza il campo non la conosce e rifiuta `icon`.
- `space_looks` è vero: ogni membro sceglie per sé l'icona e il colore di uno space (`look`, vedi
  [Icona e colore di ciascuno](#icona-e-colore-di-ciascuno)). Un server senza il campo rifiuta `look`.
- Il client manda solo i tipi in `kinds`, mostra inviti e membri solo con `sharing`, versioni solo con `versions`,
  l'icona dei progetti solo con `project_icons`, `look` solo con `space_looks`, e rispetta i limiti prima di inviare.
- `push_project_id` è vuoto se FCM non è configurato.
- `password_reset` è vero quando il server manda email (`SMTP_HOST`): solo allora il client offre di recuperare una
  [password dimenticata](#password-dimenticata). Un server senza il campo non ha quelle route.
- `agent`: le [chiavi API](#chiavi-api). `keys` è quante ne può avere un account, `page` quanti record al massimo
  dà un elenco, `actions` il vocabolario dei permessi per tipo, nell'ordine in cui mostrarli. Un server senza
  `agent` non ha chiavi.

## Documento OpenAPI

`GET /v1/api`, senza autenticazione: `200` con questa API in OpenAPI 3.0 (JSON), da dare a Swagger UI, Bruno, Postman
o a un generatore di client. `info.version` è la versione del server che risponde. Dice com'è fatta l'API, mai che
cosa tiene un account.

Il documento (`internal/httpapi/openapi.json`) è un riassunto di queste pagine, route per route: una modifica al
contratto si scrive qui e va portata anche lì. I test confrontano le sue route e i suoi campi con il codice, e le
risposte vere con i suoi schemi (TESTS.md).

## SSE

`GET /v1/events`, con Bearer nell'intestazione. Risposta `text/event-stream`:

```text
event: changed
data: {"revision": 42}

```

- Un evento iniziale, poi uno ogni volta che la **testa** dell'account avanza: per una modifica sua da un altro
  dispositivo (il suo `look` compreso) e per qualsiasi cambiamento in uno dei suoi space fatto da un altro membro, per un
  ingresso, un'uscita o una rimozione. I commenti di heartbeat non sono eventi.
- Gli eventi sono avvisi senza contenuti e senza storico: alla ricezione, all'avvio e alla riconnessione il client
  esegue una sincronizzazione. Non usare `Last-Event-ID`.
- Un controllo ogni 25 secondi copre notifiche perse. La revoca della sessione chiude lo stream al più tardi al
  controllo successivo; la scadenza dell'access token chiude la connessione.
- Massimo 128 stream per processo. Configurare il reverse proxy per SSE senza buffering.

Senza SSE e senza push il client vede il nuovo quando apre l'app e al controllo periodico: nulla in questo contratto
dipende dagli avvisi.

## Sincronizzazione dei soli space

`POST /v1/spaces/sync` unisce gli space di un client a quelli dell'account. Resta per i client che non sincronizzano
contenuti; chi usa `/v1/sync` manda gli space lì. Body fino a 1 MiB:

```json
{
  "spaces": [{"id": "…", "name": "Personal", "palette": 1, "prompt": "", "updated_at": "2026-11-03T15:00:00.123Z"}],
  "deleted": [{"id": "…", "deleted_at": "2026-11-03T15:01:00Z"}]
}
```

- `spaces`: massimo 100; `deleted`: massimo 1000. Ogni UUID compare una sola volta fra le due liste.
- Uno space che il server non ha mai visto viene **creato** con l'ID del client: chi lo manda ne è l'owner. Uno
  space esistente viene sostituito solo se chi lo manda è l'**owner** e lo ha modificato **dopo** il server; a
  parità resta il server.
- Un'eliminazione cancella lo space se chi la manda è l'owner e non è più vecchia dell'ultima modifica sul server.
  Una copia modificata dopo la traccia ricrea lo space con lo stesso ID, solo se la manda chi ne era l'owner: per un
  ex membro l'ID è di un altro, e torna in `rejected`.
- Ogni space può avere `look`: l'icona e il colore scelti per sé da un membro, con il loro istante
  ([Icona e colore di ciascuno](#icona-e-colore-di-ciascuno)).
- Ciò che un membro manda dello space, `look` a parte (una modifica o un'eliminazione), è ignorato e non torna in
  `rejected`; così l'eliminazione di uno space da cui si è usciti o si è stati rimossi.
- Gli istanti successivi all'orologio del database contano come adesso.
- Gli ID di space di cui chi chiama non è membro tornano in `rejected`: il client usa un nuovo ID.

La risposta `200` è lo stato unito: `spaces`, `deleted` (con `reason`) e `rejected`.

## Push opzionali

`PUT /v1/devices/me`, autenticato, registra `{"token":"…"}` per la sessione corrente; `204`. `DELETE` rimuove le
registrazioni della sessione. Il client registra push soltanto se `push_project_id` coincide con il proprio progetto.
Gli avvisi contengono solo `changed` e `revision`, sono accorpabili e avviano il normale giro di sync. La consegna
non è una garanzia temporale.

## Limiti e operatività

- Refresh: 20 richieste/minuto per IP. Route con Bearer: 300 richieste/minuto per IP, condivise. Registrazione,
  login, cambio password e scelta di una nuova da un link hanno il proprio limite; `POST /v1/auth/password/forgot` ne
  ha uno suo, di 20 richieste/minuto per IP. Tutti i limiti sono per processo; `429` include `Retry-After: 60`.
- Scadenze: 10 secondi per richiesta; 60 secondi per `/v1/sync` e per le immagini.
- Le scritture e le revoche sono serializzate da un advisory lock transazionale; le letture non lo acquisiscono.
- Le tombstone vengono conservate: nessuna potatura in questa versione.
- Non registrare token, segreti degli inviti e dei link di una password, indirizzi email o body privati nei log.

## Compatibilità

Il protocollo 2 cambia due cose che un client del protocollo 1 non conosce: il giro a più pagine (`page` al posto di
`next_since` che avanza) e le revisioni condivise. Con una sola pagina le due versioni coincidono. App e server si
aggiornano insieme: il client nuovo legge `sync.protocol` e contro un server vecchio continua a sincronizzare space
e progetti; un client vecchio contro un server nuovo funziona finché un giro sta in una pagina.

L'icona dei progetti (`icon`, migrazione `016`) si aggiunge senza toccare il protocollo: un client che non la conosce
non la manda e non la legge, e le sue scritture tengono quella che c'è; un client che la conosce la manda solo con
`sync.project_icons`, e contro un server di prima tiene le icone sul dispositivo, come prima.

L'icona e il colore di ciascuno (`look`, migrazione `017`) si aggiungono allo stesso modo. Un client di prima non manda
`look` e ignora quello che riceve, ma mostra già la scelta fatta altrove, perché la legge in `palette`; la copia che
rimanda non la cambia.

Il recupero di una [password dimenticata](#password-dimenticata) (migrazione `018`) è fatto di due route nuove e di
`password_reset` nelle capacità: un client di prima non le conosce e non cambia nulla per lui.
