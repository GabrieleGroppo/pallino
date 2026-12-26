# Deploy delle release

Una macchina con Docker esegue l'ultima release di Pallino Cloud. Chi ce la porta è
[doco-cd](https://github.com/kimdre/doco-cd), un solo container senza database: ogni due minuti guarda `main` e,
quando arriva una release, avvia `deploy/compose.yaml` con l'immagine di quella versione. Prima `migrate` e la build
dell'app web, poi la nuova API, e solo se le due sono andate bene. L'API serve anche l'app web, dalla stessa origine.

doco-cd non sta in questo repository e non dipende dalle sue release. È installato con
l'[opzione A](https://doco.cd/latest/Getting-Started/) della sua guida (self-updating) e si aggiorna da solo dal suo
repository infra, `GabrieleGroppo/doco-cd`. Lì il `POLL_CONFIG` ha una voce per questo repository, `pallino`. Qui ci sono
solo i file della release. I percorsi di questa pagina partono da `cloud/`, quando non dicono altro.

Il database non sta sulla macchina: è un PostgreSQL su [Neon](https://neon.tech), solo per la release e diverso da
quello del server di sviluppo. Sulla macchina girano `migrate`, `web` e l'API; le immagini delle note e la build
dell'app web restano in due volumi.

## Come arriva una release

1. `scripts/release.sh start cloud X.Y.Z` (nella root) scrive la versione in `internal/version` e nelle due immagini di
   `deploy/compose.yaml` (`x-image` e `x-web-image`). La CI controlla che le tre coincidano.
2. `scripts/release.sh publish` porta la release su `main`. La CI prova lo stack sulle due immagini, poi pubblica
   `ghcr.io/gabrielegroppo/pallino/cloud:X.Y.Z` e `ghcr.io/gabrielegroppo/pallino/web:X.Y.Z`.
3. doco-cd vede il commit nuovo di `main`, legge `.doco-cd.yml` (nella root) e fa il deploy: Compose esegue `migrate` e `web` e
   avvia l'API quando tutti e due sono usciti con 0. doco-cd aspetta l'healthcheck dell'API (`/health/ready`).
4. Finché la CI non ha pubblicato le immagini, il deploy fallisce perché non ci sono, e doco-cd lo riprova a
   ogni controllo. I container della versione prima restano accesi.

Una release della sola app Android arriva anche lei su `main`, ma non cambia lo stack: doco-cd vede il commit, non trova
niente di diverso e lascia i container come sono.

Non serve aprire niente verso la macchina: doco-cd si collega a GitHub, non il contrario. GitHub non conserva
nessun segreto della macchina.

## I file

| File | Dove serve | Che cosa fa |
| --- | --- | --- |
| `.doco-cd.yml` (nella root del repository) | letto da doco-cd su `main` | Il deploy: nome del progetto, `cloud/deploy` come cartella, il file d'ambiente della macchina, il timeout |
| `deploy/compose.yaml` | eseguito da doco-cd | Lo stack della release: `migrate` e l'API con l'immagine della versione, sul database di Neon, e `web` con quella di Pallino Web della stessa versione. Non compila niente |
| `doco-cd/compose.yaml` | nel repository infra | doco-cd stesso: la voce di pallino nel `POLL_CONFIG`, il token, il login a ghcr.io, il file d'ambiente |
| `deploy/pallino.env.example` | `/etc/pallino/pallino.env` sulla macchina | I valori fuori da git: le due stringhe di Neon, `PUBLIC_URL`, `REGISTRATION_MODE`, FCM, email |
| `.github/release-db.compose.yaml` (nella root) | solo in CI | Un PostgreSQL per provare `deploy/compose.yaml` senza Neon. doco-cd non lo legge |

Il progetto Compose si chiama `pallino-cloud-release`, diverso da quello di `compose.yaml` (`pallino-cloud`): sulla
stessa macchina non condividono i volumi. Il nome non va cambiato: i volumi con le immagini delle note sono i suoi. Usano però tutti e due la porta 8080 di `127.0.0.1`.

La CI prova `deploy/compose.yaml` a ogni modifica del server con un PostgreSQL suo al posto di Neon
(`.github/release-db.compose.yaml`): lo stack è lo stesso, cambia solo `DATABASE_URL`.

## Preparare la macchina

Serve Docker Engine con il plugin Compose. I comandi partono dalla cartella `cloud/` di una copia del repository (per i file di
`deploy/`) e sono da root (`sudo`): i file con i segreti restano leggibili solo da root, e doco-cd gira come root. doco-cd è
già sulla macchina, avviato una volta con il `bootstrap.sh` del repository infra.

1. **La configurazione di Pallino Cloud.**

   ```bash
   sudo install -d -m 700 /etc/pallino /etc/pallino/secrets
   sudo install -m 600 deploy/pallino.env.example /etc/pallino/pallino.env
   sudoedit /etc/pallino/pallino.env
   ```

   Imposta `DATABASE_URL`, `DIRECT_DATABASE_URL`, `PUBLIC_URL` e `REGISTRATION_MODE`. Le due stringhe vengono dal
   pannello di Neon, «Connect», sul database della release: `DATABASE_URL` con *Connection pooling* acceso (l'host
   ha `-pooler`), `DIRECT_DATABASE_URL` con il pooling spento. La seconda serve alle migrazioni e a
   `LISTEN/NOTIFY`, che il pooler non fa passare: senza, i telefoni non ricevono gli avvisi delle modifiche. Per FCM
   metti il JSON in `/etc/pallino/secrets` e imposta `FCM_CREDENTIALS_FILE=/run/secrets/<nome>.json`. Per le email
   vedi «Email».

   Il database della release non è quello del server di sviluppo: `dev` riceve le migrazioni prima di una release,
   gli account di prova finirebbero fra quelli veri, e le immagini delle note di un server non sono sul disco
   dell'altro. Su Neon basta un database o un branch a parte.

2. **L'accesso al repository.** `pallino` è pubblico: il token di doco-cd, `/opt/doco-cd/git-access-token`, serve solo
   per il repository infra.

3. **L'accesso a ghcr.io.** GitHub crea privato ogni pacchetto nuovo, anche in un repository pubblico, e ghcr.io accetta solo token *classic*: creane uno con il
   solo permesso `read:packages`, poi fai il login in una configurazione Docker solo per doco-cd:

   ```bash
   sudo docker --config /opt/doco-cd/docker login ghcr.io -u GabrieleGroppo   # il token come password
   ```

   Lo stesso login scarica tutte e due le immagini: `read:packages` vale per tutti i pacchetti dell'account. Se li rendi
   pubblici (GitHub → Packages → Package settings), il login non serve più.

4. **La voce di pallino nel repository infra**, in `doco-cd/compose.yaml`:

   ```yaml
       environment:
         POLL_CONFIG: |
           - url: https://github.com/GabrieleGroppo/doco-cd.git       # doco-cd stesso
             reference: main
             interval: 300
           - url: https://github.com/GabrieleGroppo/pallino.git
             reference: refs/heads/main
             interval: 120
       volumes:
         - /var/run/docker.sock:/var/run/docker.sock
         - data:/data
         - /opt/doco-cd/docker/config.json:/root/.docker/config.json:ro
         - /etc/pallino/pallino.env:/etc/pallino/pallino.env:ro
   ```

   Fai push solo dopo i passi 1 e 3. doco-cd esegue il suo compose da una copia del repository, quindi i percorsi
   sono assoluti, e un file che sulla macchina manca diventa una cartella vuota creata da Docker. Al push doco-cd
   vede il commit e si sostituisce con la configurazione nuova.

Il primo deploy arriva con la prima release che contiene questi file. Fino ad allora `main` non ha `.doco-cd.yml`,
e doco-cd scrive nei log a ogni controllo che non lo trova.

## App web

L'API serve Pallino Web dalla propria origine (`WEB_DIR`, README «App web»): ogni percorso che non è `/v1/…` né
`/health/…` è l'app, e il link di un invito aperto in un browser la apre.

- **Da dove arriva.** Pallino Web è la cartella `web/` di questo repository. Esce con il server, sotto la sua versione: la
  CI di una release costruisce le due immagini dallo stesso commit, le prova insieme e le pubblica. Quella del web è
  `ghcr.io/gabrielegroppo/pallino/web:X.Y.Z`: la build e un programma che la copia (`web/README.md`, «Immagine»).
- **Come entra nello stack.** Il servizio `web` di `deploy/compose.yaml` esegue quell'immagine prima dell'API: mette la
  build nel volume `pallino-cloud-release_web_app` ed esce. L'API monta il volume in sola lettura e lo serve con
  `WEB_DIR`. Una build già nel volume è sostituita file per file mentre l'API la serve, senza riavviarla; i file con
  l'hash delle build precedenti restano 30 giorni, per le schede ancora aperte.
- **Quale versione.** Quella di `x-web-image`, sempre uguale a quella del server: la CI rifiuta due numeri diversi. Fino alla
  0.27.0 il web era nominato per commit (`pallino/web:sha-<commit>`, e fino alla 0.25.0 nel pacchetto `pallino-web`): quei
  pacchetti vanno tenuti, come `pallino-cloud`, per poter tornare a una di quelle versioni.
- **Aggiornarla.** Una novità del web arriva sulla macchina con una release di `cloud`, anche se il server non è cambiato (o
  con un hotfix, se non può aspettare).
- **Se l'immagine non c'è** (CI non ancora finita), `web` non parte, il deploy fallisce
  e doco-cd lo riprova a ogni controllo, con la versione prima ancora accesa.
- **HTTPS.** Fuori da `localhost` un browser dà all'app la sua memoria e il service worker solo su HTTPS: senza, l'app
  si apre ma dice che non può tenere i dati. Serve il reverse proxy di «Che cosa resta fuori», come per i telefoni.

## Email

Il server manda un solo tipo di messaggio, il link di chi ha dimenticato la password (API.md, «Password dimenticata»), da
un indirizzo a cui non si risponde. Lo consegna via SMTP a un servizio di invio: le variabili `SMTP_…` e `MAIL_FROM` di
`/etc/pallino/pallino.env`. Senza `SMTP_HOST` non manda nulla: il web non offre il recupero, e l'app Android risponde che il
server non può mandare email.

Mandarlo direttamente dalla macchina, senza un servizio, non conviene: gli indirizzi domestici e di molti hosting hanno
la porta 25 chiusa o sono in lista nera, e Gmail o Outlook scartano i messaggi.

**Con Resend**, la scelta consigliata: il piano gratuito basta, con 3.000 messaggi al mese e al più 100 al giorno, SMTP
compreso ([Pricing](https://resend.com/pricing), letta il 26 dicembre 2026).

1. Nel pannello di Resend aggiungi il dominio. Se il suo DNS è su Cloudflare, «Sign in to Cloudflare» inserisce i record da
   sé: SPF e rimbalzi sul sottodominio `send`, DKIM su `resend._domainkey`
   ([Cloudflare](https://resend.com/docs/dashboard/domains/cloudflare)). La posta che il dominio ha già non cambia.
2. Lascia spento il tracciamento dei clic, com'è all'inizio: riscrive i link dei messaggi, e il segreto di chi cambia la
   password passerebbe da lì ([Tracking](https://resend.com/docs/dashboard/domains/tracking)).
3. Crea una chiave API. In `/etc/pallino/pallino.env` ([SMTP](https://resend.com/docs/send-with-smtp)):

   ```bash
   SMTP_HOST=smtp.resend.com
   SMTP_PORT=465                      # TLS dal primo byte: il server lo sceglie da sé su questa porta
   SMTP_USERNAME=resend               # proprio questa parola
   SMTP_PASSWORD=<la chiave API>
   MAIL_FROM="Pallino <no-reply@example.com>"   # un indirizzo del dominio verificato
   ```

**Con Cloudflare** ([Email Service](https://developers.cloudflare.com/email-service/)), a pagamento, se il dominio è già lì:

1. Nel pannello attiva *Email Sending* per il dominio. Cloudflare aggiunge da sé i record DNS per SPF, DKIM e rimbalzi, sul
   sottodominio `cf-bounce` ([Domains](https://developers.cloudflare.com/email-service/configuration/domains/)).
2. Crea un token API dell'account con il solo permesso `Email Sending: Edit`
   ([SMTP](https://developers.cloudflare.com/email-service/api/send-emails/smtp/)).
3. In `/etc/pallino/pallino.env`:

   ```bash
   SMTP_HOST=smtp.mx.cloudflare.net
   SMTP_PORT=465                      # la sola porta che offre
   SMTP_USERNAME=api_token            # proprio questa parola
   SMTP_PASSWORD=<il token>
   MAIL_FROM="Pallino <no-reply@example.com>"   # un indirizzo del dominio attivato
   ```

Che cosa sapere prima (documentazione letta il 25 dicembre 2026):

- Serve il piano **Workers Paid**: con quello gratuito si scrive solo a indirizzi verificati nell'account, non a chi usa
  Pallino. Costa almeno 5 $ al mese ([Workers](https://developers.cloudflare.com/workers/platform/pricing/)) e comprende
  3.000 messaggi al mese ([Pricing](https://developers.cloudflare.com/email-service/platform/pricing/)).
- Il servizio è in **beta**, e un account nuovo ha un limite al giorno prudente, di cui non è scritto il valore
  ([Limits](https://developers.cloudflare.com/email-service/platform/limits/)).
- Se il dominio non ha un record DMARC, Cloudflare ne aggiunge uno con `p=reject`. Se dallo stesso dominio scrive anche
  altro (la posta personale, una newsletter), controlla prima che abbia SPF o DKIM a posto: altrimenti i suoi messaggi
  verranno rifiutati. Un DMARC che c'è già non viene toccato.

**Con un altro servizio** (Mailgun, Amazon SES, Brevo, o la casella del dominio) cambiano solo host, porta e credenziali,
quelle che il suo pannello chiama SMTP. `SMTP_SECURITY` si imposta solo se la porta non dice già tutto: `starttls` è il
default, `tls` quello di 465 e 2465.

Il proxy o il tunnel di Cloudflare davanti al server non c'entra: riguarda le richieste che arrivano, mentre la mail esce
dalla macchina verso la porta del servizio, che il firewall deve lasciar passare.

Dopo aver scritto le variabili riavvia doco-cd («Cambiare `pallino.env`»): il deploy che segue le porta al server, e
`/v1/capabilities` risponde `"password_reset":true`. Per provare: «Forgot password?» nell'app con il proprio account. Se
non arriva niente, il log dell'API dice a che passo il server SMTP ha rifiutato (`password reset not sent`), senza
indirizzi né link; se il log tace, il messaggio è stato accettato, e la risposta sta nel pannello del servizio o nello
spam.

Il link apre `/reset` dell'app web: `x-web-image` deve nominare un'immagine che ha quella pagina («App web»), o si apre
l'app senza poter scegliere la password. **Le due cose vanno nella stessa release.**

## Cambiare `pallino.env`

I valori arrivano al server solo con un deploy, e doco-cd può non vedere il file nuovo. Lo ha montato da solo, non con la
sua cartella: un editor che lo sostituisce invece di riscriverlo lascia nel container quello di prima, senza errori. È
successo con la 0.27.0, partita senza le variabili `SMTP_…`. Quindi, dopo ogni modifica:

```bash
C=$(sudo docker compose -p doco-cd ps -q | head -1)
sudo docker restart "$C"
```

Il riavvio non tocca il server. Quella volta doco-cd ha poi rifatto il deploy da sé, in pochi minuti e senza un commit
nuovo. Per sapere se il container vede il file della macchina, senza mostrare i valori (le due impronte devono essere uguali):

```bash
P=$(sudo docker inspect -f '{{.State.Pid}}' "$C")
sudo sha256sum /etc/pallino/pallino.env /proc/$P/root/etc/pallino/pallino.env
```

## Seguire un deploy

```bash
sudo docker compose -p doco-cd logs -f                        # i controlli di main e i deploy
sudo docker compose -p pallino-cloud-release ps -a            # migrate uscito con 0, api healthy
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
migrate, contract»). Se si può, nel repository infra metti `reference: refs/tags/cloud-vX.Y.Z` nella voce di pallino
del `POLL_CONFIG` e fai push: doco-cd si aggiorna e fa il deploy di quel tag. Rimetti `refs/heads/main` quando
l'hotfix è uscito. Vale dalla 0.28.0: i tag di prima hanno i file dov'erano nel loro repository, `pallino-cloud`, e per
tornare a una di quelle versioni serve la voce di allora, con il suo URL.

## Aggiornare doco-cd

doco-cd si aggiorna dal suo repository infra, senza aspettare una release di Pallino Cloud. Lì l'immagine è fissata
con tag e digest. doco-cd è in 0.x e cambia anche in modo incompatibile fra una minor e l'altra: leggi le
[note di rilascio](https://github.com/kimdre/doco-cd/releases) prima di cambiare tag e digest in
`doco-cd/compose.yaml`, poi fai push. doco-cd avvia la versione nuova accanto alla vecchia e la tiene solo se diventa
healthy.

## Che cosa resta fuori

- **Dominio e TLS.** L'API ascolta su `127.0.0.1:8080`: per i telefoni e per l'app web serve davanti un reverse proxy
  con HTTPS su `PUBLIC_URL` (backlog, punto 4).
- **Backup.** Il database ha la point-in-time restore di Neon, per quanto la tiene il piano. Le immagini delle note
  sono nel volume `pallino-cloud-release_blob_data`, e nessuno ne fa una copia.
