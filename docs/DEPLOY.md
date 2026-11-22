# Deploy delle release

Una macchina con Docker esegue l'ultima release di Pallino Cloud. Chi ce la porta è
[doco-cd](https://github.com/kimdre/doco-cd), un solo container senza database: ogni due minuti guarda `main` e,
quando arriva una release, avvia `deploy/compose.yaml` con l'immagine di quella versione. Prima `migrate`, poi la
nuova API, e solo se le migrazioni sono andate bene.

## Come arriva una release

1. `scripts/release.sh start X.Y.Z` scrive la versione in `internal/version` e nell'immagine di
   `deploy/compose.yaml` (`x-image`). La CI controlla su ogni branch che le due coincidano.
2. `scripts/release.sh publish` porta la release su `main`. La CI pubblica `ghcr.io/gabrielegroppo/pallino-cloud:X.Y.Z`.
3. doco-cd vede il commit nuovo di `main`, legge `.doco-cd.yml` e fa il deploy: Compose esegue `migrate` e avvia
   l'API quando `migrate` è uscito con 0. doco-cd aspetta l'healthcheck dell'API (`/health/ready`).
4. Finché la CI non ha pubblicato l'immagine, il deploy fallisce perché l'immagine non c'è, e doco-cd lo riprova a
   ogni controllo. I container della versione prima restano accesi. Di solito i tentativi a vuoto sono pochi.

Non serve aprire niente verso la macchina: doco-cd si collega a GitHub, non il contrario. GitHub non conserva
nessun segreto della macchina.

## I file

| File | Dove serve | Che cosa fa |
| --- | --- | --- |
| `.doco-cd.yml` | letto da doco-cd su `main` | Il deploy: nome del progetto, `deploy/` come cartella, il file d'ambiente della macchina, il timeout |
| `deploy/compose.yaml` | eseguito da doco-cd | Lo stack della release: PostgreSQL, `migrate`, l'API con l'immagine della versione. Non compila niente |
| `deploy/doco-cd/compose.yaml` | `/opt/doco-cd/compose.yaml` sulla macchina | doco-cd stesso: il repository da guardare, il token, il login a ghcr.io |
| `deploy/pallino.env.example` | `/etc/pallino/pallino.env` sulla macchina | I valori fuori da git: password del database, `PUBLIC_URL`, `REGISTRATION_MODE`, FCM |

Il progetto Compose si chiama `pallino-cloud-release`, diverso da quello di `compose.yaml` (`pallino-cloud`): sulla
stessa macchina non condividono i volumi. Usano però tutti e due la porta 8080 di `127.0.0.1`.

## Preparare la macchina

Serve Docker Engine con il plugin Compose. I comandi partono da una copia del repository (per i file di `deploy/`)
e sono da root (`sudo`): i file con i segreti restano leggibili solo da root, e doco-cd gira come root senza
capability.

1. **La configurazione di Pallino Cloud.**

   ```bash
   sudo install -d -m 700 /etc/pallino /etc/pallino/secrets
   sudo install -m 600 deploy/pallino.env.example /etc/pallino/pallino.env
   sudoedit /etc/pallino/pallino.env
   ```

   Imposta `POSTGRES_PASSWORD` (URL-safe: `openssl rand -hex 24`), `PUBLIC_URL` e `REGISTRATION_MODE`. Per FCM metti
   il JSON in `/etc/pallino/secrets` e imposta `FCM_CREDENTIALS_FILE=/run/secrets/<nome>.json`.

2. **L'accesso al repository.** Il repository è privato. Crea un token *fine-grained* con accesso solo a
   `pallino-cloud` e i permessi `Contents` e `Metadata` in sola lettura, poi salvalo:

   ```bash
   sudo install -d -m 700 /opt/doco-cd
   sudo sh -c 'umask 077; cat > /opt/doco-cd/git-token'   # incolla il token, poi Ctrl-D
   ```

3. **L'accesso a ghcr.io.** Anche l'immagine è privata, e ghcr.io accetta solo token *classic*: creane uno con il
   solo permesso `read:packages`, poi fai il login in una configurazione Docker solo per doco-cd. Il file
   `config.json` deve esistere prima di avviare doco-cd, altrimenti Docker monta al suo posto una cartella vuota.

   ```bash
   sudo docker --config /opt/doco-cd/docker login ghcr.io -u GabrieleGroppo   # il token come password
   ```

4. **doco-cd.**

   ```bash
   sudo install -m 644 deploy/doco-cd/compose.yaml /opt/doco-cd/compose.yaml
   sudo docker compose -f /opt/doco-cd/compose.yaml up -d
   sudo docker logs -f doco-cd
   ```

Il primo deploy arriva con la prima release che contiene questi file. Fino ad allora `main` non ha `.doco-cd.yml`,
e doco-cd non fa niente.

## Seguire un deploy

```bash
sudo docker logs -f doco-cd                                   # i controlli di main e i deploy
sudo docker compose -p pallino-cloud-release ps -a            # migrate uscito con 0, api e db healthy
curl -s http://127.0.0.1:8080/health/live                     # la versione che risponde
```

I comandi del server si danno nel container dell'API, che ha già `DATABASE_URL`:

```bash
sudo docker exec -i pallino-cloud-release-api-1 create-user -username admin -email admin@example.com \
  -first-name Nome -last-name Cognome < /percorso/password-protetta   # la password da stdin, come nel README
sudo docker exec pallino-cloud-release-api-1 migrate rotate-epochs
```

## Tornare indietro

Da una release sbagliata si esce in avanti, con un hotfix (skill gitflow). Tornare alla release prima funziona solo
se lo schema è ancora uno su cui quella versione gira: le migrazioni non tornano indietro (skill semver, «expand,
migrate, contract»). Se si può, in `/opt/doco-cd/compose.yaml` metti in `POLL_CONFIG` `reference: refs/tags/vX.Y.Z`
e riavvia doco-cd (`docker compose up -d`). Rimetti `refs/heads/main` quando l'hotfix è uscito. Vale solo per i
tag che hanno `.doco-cd.yml`.

## Aggiornare doco-cd

L'immagine di doco-cd è fissata a una versione. doco-cd è in 0.x e cambia anche in modo incompatibile fra una minor
e l'altra: leggi le [note di rilascio](https://github.com/kimdre/doco-cd/releases) prima di cambiare il tag in
`deploy/doco-cd/compose.yaml`, poi ricopia il file sulla macchina.

## Che cosa resta fuori

- **Dominio e TLS.** L'API ascolta su `127.0.0.1:8080`: per i telefoni serve davanti un reverse proxy con HTTPS su
  `PUBLIC_URL` (backlog, punto 4).
- **Backup.** I dati sono nei volumi `pallino-cloud-release_postgres_data` e `pallino-cloud-release_blob_data`.
