# Pallino Cloud

Backend Go di Pallino: account con username/email e password, sessioni rinnovabili,
space condivisi fra più account dello stesso server, e il loro contenuto (progetti,
note con le versioni del testo, task, immagini) sincronizzato fra dispositivi e membri:
vince l'ultima modifica, il testo che perde resta come versione, e gli avvisi arrivano
in tempo reale. Da dove partire:

| Documento | Che cosa dice |
| --- | --- |
| [architettura](docs/architecture.md) | Quale file Go ha quale responsabilità |
| [API](docs/API.md) | Il contratto di ogni route, con lo stato di ciascuna |
| [contenuto di note e task](docs/DATA.md) | Che cosa c'è in `data`, che il server non legge |
| [test](docs/TESTS.md) | Che cosa prova ogni test, e come si scrive |
| [come è stato scritto](docs/IMPLEMENTING.md) | Le fasi, le regole di lavoro e le decisioni prese |

PostgreSQL, HTTP con `net/http`, SQL esplicito e due sole dipendenze dirette:
`pgx/v5` e `golang.org/x/crypto/argon2`. Le passkey sono nel
[backlog](docs/BACKLOG.md).

## Avvio con Docker Compose

```sh
cp .env.example .env
docker compose up --build -d --wait
curl http://localhost:8080/health/ready
```

Il Compose avvia PostgreSQL 18, esegue le migrazioni e poi avvia l'API su
`http://localhost:8080`. Database e API sono esposti solo su loopback. I volumi
`postgres_data` e `blob_data` (le immagini) conservano i dati tra i riavvii.
`docker compose down` li mantiene; `docker compose down --volumes` li elimina.

Le credenziali di esempio sono per sviluppo locale. Sostituire la password nel
file `.env`; per il DSN costruito da Compose usare una password URL-safe (per
esempio esadecimale casuale). Fuori dallo sviluppo usare HTTPS e una connessione
PostgreSQL protetta con verifica del certificato. L'API non termina TLS.

## Sviluppo senza container API

Serve Go 1.27 e un PostgreSQL raggiungibile. `.env` viene letto automaticamente
da Compose, mentre i comandi Go leggono le variabili già esportate nell'ambiente:

```sh
docker compose up -d db
export DATABASE_URL='postgres://pallino:pallino-local-development@localhost:5432/pallino?sslmode=disable'
go run ./cmd/migrate
go run ./cmd/api
```

`HTTP_ADDR` è opzionale, default `:8080`. `DATABASE_URL` è obbligatoria.
`REGISTRATION_MODE=open|disabled` controlla la registrazione pubblica degli account.
`PUBLIC_URL` è l'origine con cui i client raggiungono il server (http o https, senza
percorso), da cui iniziano i link d'invito; default `http://localhost:8080`.
`BLOB_DIR` è la directory delle immagini delle note, creata se manca; senza, il server
non tiene immagini e lo annuncia in `/v1/capabilities`. Nel Compose è il volume
`blob_data`, unico punto scrivibile del container dell'API; impostarla vuota nel `.env`
spegne le immagini. Ogni ora il processo toglie le immagini che nessuna nota usa più da
45 giorni e quelle degli space eliminati.
Per Neon impostare `DIRECT_DATABASE_URL` con la stringa non pooled: viene usata
da migrazioni e listener `LISTEN/NOTIFY`.
Senza questa variabile viene usata `DATABASE_URL` anche per queste operazioni.

`SMTP_HOST` accende le email (vedi «Email»); senza, il server non ne manda.

Per un server con registrazione disabilitata, dopo le migrazioni creare il primo
account con il comando amministrativo; la password va letta da un file protetto
o da un password manager tramite stdin, mai passata negli argomenti:

```sh
go run ./cmd/create-user -username admin -email admin@example.com \
  -first-name Nome -last-name Cognome < /percorso/password-protetta
```

Il comando rifiuta stdin da terminale per evitare password visibili. Nell'immagine
è disponibile come `create-user`. Non avvia migrazioni automaticamente.

Il comando `migrate` crea e aggiorna lo schema separatamente dal server HTTP.
I file SQL sono ordinati, applicati una sola volta, in transazione e con lock;
un checksum impedisce di modificare silenziosamente una migrazione già applicata.
Per evolvere lo schema aggiungere un nuovo file SQL numerato.

Dopo il **ripristino del database da un backup**, prima di riavviare l'API, ruotare le epoche di
sincronizzazione: i telefoni che hanno sincronizzato dopo quel backup hanno cursori che il server
ripristinato non ha mai emesso.

```sh
go run ./cmd/migrate rotate-epochs      # con Compose: docker compose run --rm migrate rotate-epochs
```

Al giro successivo ogni client riceve `409 reset_required` e ricomincia da zero senza toccare i propri dati:
ciò che ha solo lui torna sul server.

## App web

Il server può servire [Pallino Web](https://github.com/GabrieleGroppo/pallino/tree/dev/web) dalla propria origine, accanto
all'API: con `WEB_DIR` impostata alla build dell'app (`npm run build` nella cartella `web/` di pallino, che la mette in `web/build/`), ogni percorso
che non è `/v1/…`, `/health/…` o `/mcp` è l'app. L'app parla solo con la propria origine (CSP `connect-src 'self'`),
quindi non servono CORS né cookie, e il link di un invito (`PUBLIC_URL/invite#…`) aperto in un browser la apre su
«Join».

```sh
WEB_DIR=/percorso/pallino/web/build go run ./cmd/api
```

Con Compose, il file aggiuntivo `compose.web.yaml` monta la build nel container dell'API:

```sh
WEB_BUILD_DIR=/percorso/pallino/web/build docker compose -f compose.yaml -f compose.web.yaml up --build -d --wait
```

- Un file della build è servito com'è; qualsiasi altro percorso riceve `index.html` (l'app è una single-page app). Un
  file con estensione che non c'è (uno script, un'immagine) è `404`, mai la pagina dell'app. I file nascosti (`.env`,
  `.git/…`) non sono mai serviti, tranne `.well-known/`.
- I file con l'hash in `_app/immutable/` sono in cache per un anno; tutto il resto (`index.html`, il service worker, il
  manifest) è richiesto ogni volta, così una build nuova si vede subito. I file si leggono a ogni richiesta: aggiornare
  la build non chiede di riavviare il server.
- Intestazioni: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY` e `frame-ancestors 'none'`,
  `Referrer-Policy: same-origin`, `Cross-Origin-Opener-Policy: same-origin`. La CSP dell'app sta nel suo `<meta>` con
  gli hash dei suoi script.
- Una `WEB_DIR` senza `index.html` ferma il server all'avvio. Senza `WEB_DIR` il server serve solo l'API, come prima:
  l'immagine del server non la imposta e non contiene la build.
- Sulla macchina della release la imposta `deploy/compose.yaml`: prima dell'API esegue l'immagine di Pallino Web del
  commit nominato in `x-web-image`, che mette la build nel volume `web_app` (docs/DEPLOY.md, «App web»).

Il job `web` della CI prova Pallino Web contro questo server.

## Email

Con un server SMTP chi ha dimenticato la password la recupera da solo: chiede un link dall'app (o con
`POST /v1/auth/password/forgot`), lo riceve all'indirizzo dell'account e sceglie la password nuova sulla pagina `/reset`
dell'app web. Il contratto è in [docs/API.md](docs/API.md#password-dimenticata), la configurazione della macchina della
release, con Cloudflare o altri, in [docs/DEPLOY.md](docs/DEPLOY.md#email).

| Variabile | Che cosa è |
| --- | --- |
| `SMTP_HOST` | Il server SMTP. Vuota: nessuna email, e `password_reset` è falso in `/v1/capabilities` |
| `SMTP_PORT` | Default `587` |
| `SMTP_USERNAME`, `SMTP_PASSWORD` | Le credenziali, tutte e due o nessuna |
| `SMTP_SECURITY` | `starttls` (default, obbligatorio: senza, il messaggio non parte), `tls` (default su 465 e 2465), `off` (in chiaro, mai con una password) |
| `MAIL_FROM` | Il mittente, per esempio `Pallino <no-reply@example.com>`. Obbligatoria con `SMTP_HOST` |

In locale [Mailpit](https://mailpit.axllent.org) riceve tutto e non consegna niente; i messaggi si leggono su
`http://localhost:8025`:

```sh
docker run --rm -p 1025:1025 -p 8025:8025 axllent/mailpit
SMTP_HOST=localhost SMTP_PORT=1025 SMTP_SECURITY=off MAIL_FROM=no-reply@localhost \
  WEB_DIR=/percorso/pallino/web/build go run ./cmd/api
```

## API v1

Le richieste con body richiedono `Content-Type: application/json`, massimo 16 KiB.
Gli errori hanno forma `{"error":{"code":"...","message":"..."}}`.

| Metodo | Percorso | Autenticazione | Comportamento |
| --- | --- | --- | --- |
| POST | `/v1/auth/register` | No | Crea utente; risposta `201`, poi eseguire login |
| POST | `/v1/auth/login` | No | Restituisce token Bearer, scadenza e profilo |
| POST | `/v1/auth/refresh` | Refresh nel body | Ruota i token; rinnova per 90 giorni |
| POST | `/v1/auth/logout` | Bearer | Revoca la sessione corrente; `204` |
| GET | `/v1/users/me` | Bearer | Restituisce il proprio profilo |
| PATCH | `/v1/users/me` | Bearer | Aggiorna username, nome e cognome; campi opzionali |
| POST | `/v1/users/me/password` | Bearer | Cambia password e revoca tutte le sessioni; `204` |
| POST | `/v1/users/me/delete` | Bearer + password | Elimina l'account e tutto ciò che il server conserva per lui; `204` |
| POST | `/mcp` | Chiave API | Server MCP per client di intelligenza artificiale |
| GET | `/v1/api` | No | L'API intera come documento OpenAPI 3.0, in JSON |
| GET | `/health/live` | No | Verifica il processo e dice la versione (`{"status":"ok","version":"0.1.0+build.42"}`) |
| GET | `/health/ready` | No | Verifica database e presenza dello schema |

```sh
curl -i http://localhost:8080/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"ada@example.com","first_name":"Ada","last_name":"Lovelace","password":"una passphrase lunga e unica"}'

curl http://localhost:8080/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"ada@example.com","password":"una passphrase lunga e unica"}'

# Usare il valore access_token restituito dal login:
curl http://localhost:8080/v1/users/me \
  -H 'Authorization: Bearer INSERIRE_TOKEN'
```

Il login restituisce:

```json
{
  "access_token": "token-casuale",
  "refresh_token": "refresh-casuale",
  "token_type": "Bearer",
  "expires_at": "2026-11-03T12:15:00Z",
  "refresh_expires_at": "2027-02-01T12:00:00Z",
  "user": {
    "id": "uuid",
    "username": "ada",
    "email": "ada@example.com",
    "first_name": "Ada",
    "last_name": "Lovelace",
    "created_at": "2026-11-02T12:00:00Z",
    "updated_at": "2026-11-02T12:00:00Z"
  }
}
```

Le password richiedono almeno 15 caratteri, massimo 1024 byte, senza regole di
composizione né normalizzazione. L'hash è Argon2id con salt casuale distinto per
ogni password; password e token non vengono registrati nei log. Il database
conserva solo il digest SHA-256 del token casuale a 256 bit. Gli access token
durano 15 minuti; `POST /v1/auth/refresh` ruota i token e rinnova
la sessione per 90 giorni dall'ultimo refresh. Il client deve integrare il rinnovo
e serializzarlo per sessione. Logout e cambio password revocano anche i refresh.
Le sessioni precedenti alla migrazione conservano la scadenza originaria.
Il processo elimina ogni ora le sessioni definitivamente scadute.

Nome e cognome richiedono 1–100 caratteri. La mail viene normalizzata in minuscolo
e resta univoca anche per registrazioni con maiuscole differenti (`409` sui
duplicati). Il login restituisce lo stesso errore `401` per account inesistente
e password errata. La registrazione rende invece riconoscibili gli indirizzi già
registrati. Chi ha dimenticato la password riceve un link per email (vedi «Email»).
La proprietà dell'indirizzo non viene ancora verificata. Il cambio email verrà
aggiunto con la verifica dell'indirizzo.

Per cambiare username usare `{"username":"nuovo_nome"}`; i campi del profilo omessi restano invariati.
Per cambiare nome usare `{"first_name":"Ada","last_name":"Byron"}`. Per cambiare
password usare `{"current_password":"...","new_password":"..."}`; dopo il `204`
serve un nuovo login su tutti i dispositivi.

Registrazione, login, cambio password, scelta di una nuova da un link ed eliminazione dell'account condividono un limite di 20 richieste al
minuto per IP remoto e quattro operazioni contemporanee per processo (`429`,
`Retry-After: 60`). Non vengono fidati gli header `X-Forwarded-For`: dietro proxy
il limite si applica al proxy. Prima di scalare servono limiti condivisi/all'edge.
Il client Android dovrà conservare il token in storage protetto e inviarlo solo
su HTTPS. Il bootstrap non configura CORS o autenticazione tramite cookie.

## Verifica e pipeline dev

```sh
go vet ./...
go test -race ./...
```

I test di integrazione creano uno schema temporaneo isolato e lo eliminano alla
fine, senza modificare le tabelle applicative esistenti. Per eseguirli specificare
un database di test e un utente con permesso di creare schemi:

```sh
TEST_DATABASE_URL='postgres://postgres:password@localhost:5432/pallino_test?sslmode=disable' \
  go test -race -count=1 ./...
```

Senza `TEST_DATABASE_URL` i test PostgreSQL vengono esplicitamente saltati.
Coprono registrazione, vincolo email, password con hash, login, profilo,
scadenza/logout, cambio password e revoca di tutte le sessioni, migrazioni
idempotenti e controllo checksum. Coprono inoltre username, rotazione e riuso dei
refresh concorrenti e pulizia dei consumati, space privati per account,
validazione, conflitti di versione, letture senza lock, limiti di richieste,
SSE fra due istanze e aggiornamento dallo schema con condivisione. Per il sync
coprono ultima modifica vincente, upload di space sconosciuti, tracce delle
eliminazioni e loro pulizia, ID di altri account, limiti e notifiche solo sui
cambiamenti.

La [CI](.github/workflows/ci.yml) viene eseguita a ogni push su un branch: cerca segreti finiti nei commit
(gitleaks), poi formattazione, moduli, vet, lint (staticcheck), test con race detector e PostgreSQL reale,
compilazione, build e smoke test dell'intero Compose. Se uno di questi passi fallisce non si pubblica niente. Il job
`web`, fuori da questo cancello, compila Pallino Web (la cartella `web/` di pallino, `dev` o il ref in `PALLINO_WEB_REF`), lo fa servire da questo
server (`WEB_DIR`) e ne esegue il motore di sync da Node e due browser contro di esso. Su
`main`, che riceve solo i merge di release e hotfix, pubblica la versione: l'immagine
`ghcr.io/<owner>/pallino-cloud:X.Y.Z` (e `:latest`) e una **Release** "vX.Y.Z" del repository con la sezione di quella
versione del CHANGELOG come note. Si ferma se `internal/version` non dice `X.Y.Z` o se quel tag è già su un altro
commit, cioè una release senza versione nuova. Tag, Release e immagini restano tutti. Il server di sviluppo su Render
è costruito da `dev`, fuori da questa pipeline. Le release le porta sulla loro macchina doco-cd, che guarda `main` e
avvia `deploy/compose.yaml`, `migrate` prima della nuova API: [docs/DEPLOY.md](docs/DEPLOY.md).

### Branch, versioni e release

Il lavoro segue **GitFlow** (non trunk-based): `main` contiene solo versioni rilasciate, `dev` integra il lavoro
finito, ogni modifica nasce su `feature/<nome>` da `dev` e ci rientra con un merge `--no-ff`. Le versioni seguono
**Semantic Versioning** (`MAJOR.MINOR.PATCH`; finché la prima cifra è 0 il server non è dichiarato stabile) e sono
indipendenti da quelle dell'app: le due parti si accordano con `/v1/capabilities`. Le regole complete sono nelle skill
[`gitflow`](.claude/skills/gitflow/SKILL.md) e [`semver`](.claude/skills/semver/SKILL.md), che dicono anche che cosa
è una modifica incompatibile per il server (dati, API, sync con i telefoni, configurazione). Cosa porta ogni
versione è nel [CHANGELOG](CHANGELOG.md): ogni feature aggiunge le sue righe sotto `[Unreleased]` prima di entrare in
`dev`.

```bash
scripts/release.sh status        # ultima versione, cosa aspetta su dev, branch aperti
scripts/release.sh start 0.1.0   # release/0.1.0 da dev: internal/version e CHANGELOG aggiornati
scripts/release.sh finish        # gate: CI verde sul branch; poi merge in main, tag v0.1.0, merge in dev
scripts/release.sh publish       # push di main, dev e del tag insieme; segue la CI fino a immagine e Release
scripts/release.sh hotfix        # hotfix/0.1.1 da main, per un bug della versione rilasciata
scripts/dora.py                  # le quattro metriche DORA lette dai tag v*
```

Su GitHub `main` e `dev` non accettano force push né cancellazioni, e i tag `v*` non si spostano né si cancellano:
una versione pubblicata resta quella. Dependabot apre ogni settimana le pull request degli aggiornamenti di moduli
Go, GitHub Actions e immagine base del Dockerfile verso `dev`.

Le [API complete](docs/API.md) descrivono anche username, refresh, space e SSE. Lo username è univoco (3–40 caratteri,
lettere minuscole, numeri e underscore); il login accetta `username` oppure `email`.
Gli account esistenti ricevono uno username generato, modificabile dal profilo.

Ogni space appartiene a un server e all'account che lo crea, che ne è l'owner:
`GET/POST /v1/spaces` e `GET/PATCH/DELETE /v1/spaces/{id}`, con versione attesa
sulle modifiche. `POST /v1/spaces/sync` unisce lo stato di un dispositivo a quello
dell'account: per ogni space vince l'ultima modifica, anche per le eliminazioni,
e ciò che esiste solo sul dispositivo viene caricato. L'owner invita altri account
con un link monouso; i membri modificano il contenuto, non lo space. Space, progetti,
note e task si sincronizzano insieme, nella stessa transazione, con `POST /v1/sync`;
le immagini hanno route proprie. Vedere [API](docs/API.md).

Un account può creare **chiavi API** (`/v1/keys`, con la password) per un programma che agisce per lui, come un
server MCP: per ogni space si sceglie a quali tipi di contenuto accede (progetti, note, task) e, per ogni tipo, che
cosa può fare (leggere, creare, modificare, completare, rischedulare, eliminare…). La chiave usa solo le route
`/v1/agent/…`, e ciò che scrive arriva ai telefoni come una modifica dell'account. Vedere
[Chiavi API](docs/API.md#chiavi-api).

Con una chiave, un client di intelligenza artificiale usa Pallino attraverso il **server MCP**, `POST /mcp`. In Claude
Code:

```sh
claude mcp add --transport http pallino https://IL-TUO-SERVER/mcp --header "Authorization: Bearer pallino_…"
```

Su claude.ai si aggiunge un connettore personalizzato con lo stesso URL e la chiave in «Request headers», dove
l'account ha questa opzione. Vedere [Server MCP](docs/API.md#server-mcp). Il server MCP deriva da
[pallino-mcp](https://github.com/gorlix/pallino-mcp) di **Alessandro Gorla** ([gorlix](https://github.com/gorlix)), che
ha fatto il primo per Pallino: grazie! La sua licenza è in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Per struttura e scelte tecniche vedere [architettura](docs/architecture.md).

La [collezione Bruno](bruno/Pallino%20Cloud/README.md) contiene tutte le API utenti,
i controlli di salute e un flusso completo con token automatico, cambio password
e verifica della revoca delle sessioni. Aprire `bruno/Pallino Cloud` in Bruno,
selezionare l'ambiente **Local** ed eseguire **Local** per gli account oppure
**Spaces** per creazione, modifica ed eliminazione di uno space. Le due cartelle
sono indipendenti.


## Prova del server pubblicato

`scripts/smoke.py` prova un server online attraverso le sue API in circa 3 minuti: account, sessioni, space, sync, SSE
attraverso i proxy, concorrenza. Usa due account di prova che crea ed elimina da solo. Il server è `PALLINO_HOST`, di
default quello pubblico.

## FCM opzionale

Per abilitare le push configurare `FCM_CREDENTIALS_FILE` con il percorso del JSON del service account.
Senza questa variabile il backend funziona con le push disabilitate. Le credenziali non vanno inserite nel
repository o nell'immagine: `secrets/` è esclusa dalla build. Nel Compose il percorso è quello nel container,
per esempio `/run/secrets/firebase-dev.json`; il file può essere in `./secrets` oppure in una directory host
indicata da `FCM_CREDENTIALS_DIR`. Il container legge questa directory in sola lettura.
L'app Play richiede la configurazione client del medesimo progetto Firebase; vedere `docs/SYNC.md` nell'app.
Il mittente usa solo avvisi di cambiamento; note e task non sono contenuti nei messaggi Google.
