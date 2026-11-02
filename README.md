# Pallino Cloud

Bootstrap del backend Go di Pallino: account con email, nome, cognome e password.
PostgreSQL, HTTP con `net/http`, SQL esplicito e due sole dipendenze dirette:
`pgx/v5` e `golang.org/x/crypto/argon2`. Le passkey sono nel
[backlog](docs/BACKLOG.md). L'app Android non viene modificata in questa fase.

## Avvio con Docker Compose

```sh
cp .env.example .env
docker compose up --build -d --wait
curl http://localhost:8080/health/ready
```

Il Compose avvia PostgreSQL 18, esegue le migrazioni e poi avvia l'API su
`http://localhost:8080`. Database e API sono esposti solo su loopback. Il volume
`postgres_data` conserva i dati tra i riavvii. `docker compose down` li mantiene;
`docker compose down --volumes` li elimina.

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

Il comando `migrate` crea e aggiorna lo schema separatamente dal server HTTP.
I file SQL sono ordinati, applicati una sola volta, in transazione e con lock;
un checksum impedisce di modificare silenziosamente una migrazione già applicata.
Per evolvere lo schema aggiungere un nuovo file SQL numerato.

## API v1

Le richieste con body richiedono `Content-Type: application/json`, massimo 16 KiB.
Gli errori hanno forma `{"error":{"code":"...","message":"..."}}`.

| Metodo | Percorso | Autenticazione | Comportamento |
| --- | --- | --- | --- |
| POST | `/v1/auth/register` | No | Crea utente; risposta `201`, poi eseguire login |
| POST | `/v1/auth/login` | No | Restituisce token Bearer, scadenza e profilo |
| POST | `/v1/auth/logout` | Bearer | Revoca la sessione corrente; `204` |
| GET | `/v1/users/me` | Bearer | Restituisce il proprio profilo |
| PATCH | `/v1/users/me` | Bearer | Aggiorna nome e cognome, entrambi obbligatori |
| POST | `/v1/users/me/password` | Bearer | Cambia password e revoca tutte le sessioni; `204` |
| GET | `/health/live` | No | Verifica il processo |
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
  "token_type": "Bearer",
  "expires_at": "2026-11-03T12:00:00Z",
  "user": {
    "id": "uuid",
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
conserva solo il digest SHA-256 del token casuale a 256 bit. Ogni sessione dura
24 ore; non è previsto refresh automatico. Il processo elimina ogni ora le
sessioni scadute, che sono comunque rifiutate immediatamente alla scadenza.

Nome e cognome richiedono 1–100 caratteri. La mail viene normalizzata in minuscolo
e resta univoca anche per registrazioni con maiuscole differenti (`409` sui
duplicati). Il login restituisce lo stesso errore `401` per account inesistente
e password errata. La registrazione rende invece riconoscibili gli indirizzi già
registrati. Reset e verifica email sono rinviati all'integrazione del mail server;
la proprietà dell'indirizzo non viene ancora verificata. Il cambio email verrà
aggiunto con la verifica dell'indirizzo.

Per cambiare nome usare `{"first_name":"Ada","last_name":"Byron"}`. Per cambiare
password usare `{"current_password":"...","new_password":"..."}`; dopo il `204`
serve un nuovo login su tutti i dispositivi.

Registrazione, login e cambio password condividono un limite di 20 richieste al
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
idempotenti e controllo checksum.

La [GitHub Action dev](.github/workflows/dev.yml) viene eseguita sui push e sulle
PR verso `dev`: formattazione, moduli, vet, test con race detector e PostgreSQL
reale, compilazione, build e smoke test dell'intero Compose. Il deploy resta
nel backlog finché non vengono definiti host e credenziali.

Per struttura e scelte tecniche vedere [architettura](docs/architecture.md).

La [collezione Bruno](bruno/Pallino%20Cloud/README.md) contiene tutte le API utenti,
i controlli di salute e un flusso completo con token automatico, cambio password
e verifica della revoca delle sessioni. Aprire `bruno/Pallino Cloud` in Bruno,
selezionare l'ambiente **Local** ed eseguire la cartella **Local** in ordine.
