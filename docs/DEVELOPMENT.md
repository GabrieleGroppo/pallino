# Sviluppare Pallino

Come è fatto il repository, come si lavora e si pubblica, e come si compila e si prova l'app Android. L'architettura
dell'app è in [MVVM.md](MVVM.md), la sincronizzazione in [SYNC.md](SYNC.md), le prestazioni in [PERFORMANCE.md](PERFORMANCE.md).

## Il repository

| Cartella | Che cosa contiene | Da dove partire |
| --- | --- | --- |
| `android/` | L'app Android (`app/`, `benchmark/`, i dati della demo) | questa pagina |
| `core/` | Le regole in Kotlin comuni all'app e al web | [core/README.md](../core/README.md) |
| `web/` | Pallino Web, la PWA in Svelte | [web/README.md](../web/README.md) |
| `cloud/` | Pallino Cloud, il server in Go, e il suo deploy | [cloud/README.md](../cloud/README.md), [DEPLOY.md](../cloud/docs/DEPLOY.md) |
| `site/` | Il sito [pallino.me](https://pallino.me) | [site/README.md](../site/README.md) |
| `docs/` | La documentazione dell'app e del progetto, l'icona, le schermate | |
| `scripts/` | Release, controlli, emulatore, metriche | |

Gradle sta nella root perché compila sia `android/` (i moduli `:app` e `:benchmark`) sia `core/`. Fino a dicembre 2026
`web/`, `cloud/` e `site/` erano repository a parte: sono entrati con la loro storia.

## Compilare e provare

Questa pagina, da qui, è sull'app Android. Gli altri hanno i loro comandi nel loro README.

`scripts/check.sh` fa test e lint e li riassume in una riga (`--install` installa anche la build di debug
sull'emulatore).

## Branch, versioni e release

Vale per tutto il repository. Il lavoro segue **GitFlow** (non trunk-based): `main` contiene solo versioni rilasciate, `dev`
integra il lavoro finito, ogni modifica nasce su `feature/<nome>` da `dev` e ci rientra con un merge `--no-ff`. Le versioni
seguono **Semantic Versioning** (`MAJOR.MINOR.PATCH`; finché la prima cifra è 0 è una beta) e sono due, indipendenti:

| Parte | Tag | CHANGELOG | Che cosa esce |
| --- | --- | --- | --- |
| `android` | `vX.Y.Z` | [android](../android/CHANGELOG.md) | l'APK, nella Release e su Firebase App Distribution |
| `cloud`, con il web | `cloud-vX.Y.Z` | [cloud](../cloud/CHANGELOG.md), [web](../web/CHANGELOG.md) | le due immagini, che la macchina della release avvia da sola |

Il sito non ha versioni: esce quando la sua cartella cambia su `main`. Le regole complete sono nelle skill
[`gitflow`](../.claude/skills/gitflow/SKILL.md) e [`semver`](../.claude/skills/semver/SKILL.md). Ogni feature aggiunge le sue
righe sotto `[Unreleased]`, nel CHANGELOG della parte che cambia, prima di entrare in `dev`.

```bash
scripts/release.sh status                               # ultime versioni, cosa aspetta su dev, branch aperti
scripts/release.sh start android 0.33.0 cloud 0.28.0    # il branch di release da dev, di una parte o di tutte e due
scripts/release.sh finish                               # gate: CI verde sul branch; poi merge in main, tag, merge in dev
scripts/release.sh publish                              # push di main, dev e dei tag insieme; segue la CI fino alle Release
scripts/release.sh hotfix android                       # hotfix/android-0.33.1 da main, per un bug della versione rilasciata
scripts/dora.py cloud                                   # le quattro metriche DORA di una parte, lette dai suoi tag
```

Su GitHub `main` e `dev` non accettano force push né cancellazioni, e i tag non si spostano né si cancellano:
una versione pubblicata resta quella. Dependabot apre ogni settimana le pull request degli aggiornamenti delle
dipendenze verso `dev`.

## La CI

A ogni push su un branch parte [`ci.yml`](../.github/workflows/ci.yml): cerca segreti finiti nei commit (gitleaks), poi esegue
solo i controlli delle parti cambiate. Le regole sono in [`scripts/changed.sh`](../scripts/changed.sh), che si può lanciare anche
qui (`scripts/changed.sh dev`):

- **su `dev` e sui feature branch** confronta con l'ultimo commit del branch con la CI verde (un branch nuovo, con il punto in
  cui è partito da `dev`): quello che una run fallita o sostituita ha lasciato indietro non si perde;
- **su `main`, `release/*` e `hotfix/*`** confronta ogni parte con la sua ultima versione: quella che esce di nuovo è
  controllata per intero, quella ferma è lasciata stare;
- `core/`, i file di Gradle e `ci.yml` valgono per l'app e per il web. Una modifica solo a documenti o skill si ferma alla
  ricerca dei segreti. *Run workflow* controlla tutto.

| Se cambia | Che cosa gira |
| --- | --- |
| `android/`, `core/` | [`android.yml`](../.github/workflows/android.yml): l'APK firmato. Test e lint solo dove nasce una versione, su `main`, `release/*` e `hotfix/*`; prima di un merge in `dev` li fa `scripts/check.sh` |
| `web/`, `core/` | [`web.yml`](../.github/workflows/web.yml): test del core e del web, Chromium e Firefox, l'immagine, il sync con il server |
| `cloud/` | [`cloud.yml`](../.github/workflows/cloud.yml): lint, test su PostgreSQL, i due Compose; e da `web.yml` il sync con il web |
| una versione nuova del server, su `main` | [`cloud-release.yml`](../.github/workflows/cloud-release.yml): lo stack della macchina sulle due immagini provate, poi la pubblicazione |
| `site/`, su `main` | [`site.yml`](../.github/workflows/site.yml): GitHub Pages |

Se uno di questi passi fallisce non si pubblica niente.

## Strumenti e identità

**Analisi statica (SonarQube)**: `scripts/sonar.sh` avvia (se serve) un SonarQube Community locale in podman
(container `pallino-sonar`, solo su `127.0.0.1:9000`: il codice non esce dal PC), fa test con copertura (JaCoCo,
anche delle classi caricate da Robolectric), lint e analisi, e riassume in poche righe quality gate, misure, regole
e file con più problemi. Il profilo Kotlin del progetto è *Sonar way comprehensive*. Token e login stanno in
`~/.sonar/` (fuori dal repo). Prima volta su un altro PC: `podman run -d --name pallino-sonar -p
127.0.0.1:9000:9000 -e SONAR_ES_BOOTSTRAP_CHECKS_DISABLE=true docker.io/library/sonarqube:community`, poi un token
utente in `~/.sonar/pallino-token`. Le versioni delle dipendenze sono in `gradle/libs.versions.toml`.

Serve un JDK 25 (quello di Android Studio, che usano anche gli script e la CI) e l'Android SDK (API 35, build tools 36).

L'identità Android (`applicationId`) è **`it.gabrielegroppo.pallino`**: usare questo package nella registrazione
Android di Firebase. Il codice Kotlin e il namespace sono `me.pallino`. Le vecchie build
`com.gabriele.taskapp` e `com.gabriele.pallino` sono app distinte: per trasferire task, note e preferenze esportare
un backup dalla vecchia app e ripristinarlo nella nuova. Le installazioni possono coesistere; la nuova non legge
automaticamente i dati privati delle precedenti.

```bash
./gradlew :core:jvmTest testPlayDebugUnitTest   # test: regole comuni, database, promemoria (Robolectric)
./gradlew assemblePlayRelease     # APK: android/app/build/outputs/apk/play/release/app-play-release.apk
```

**Scaricare l'ultima versione**: su `main` una versione nuova dell'app diventa una **Release** "vX.Y.Z" del repository,
pubblica, con l'APK e la sezione di quella versione del CHANGELOG come note. È sempre lei la *latest*, mai quelle del server.
Si ferma se `versionName` non è `X.Y.Z`. Restano le ultime 5 Release dell'app, ma i tag `v*` restano tutti. Su `dev` esce una
prerelease "dev build N". Dal telefono, da github.com: *Releases → Latest* (`/releases/latest`) e si scarica
`pallino-<versione>-build<N>.apk`. Si installa sopra la versione precedente e tiene i dati. Sugli altri branch
l'APK è solo un artifact della run.

**Firebase App Distribution**: lo stesso APK firmato va anche ai tester, che ricevono gli aggiornamenti per email. Le release di
`main` vanno al gruppo indicato nella variabile `PALLINO_DISTRIBUTION_GROUP_RELEASE`, le dev build di `dev` a quello in
`PALLINO_DISTRIBUTION_GROUP_DEV`, con le stesse note (oggi entrambe `test-a`). Il tester accetta l'invito
via email e installa e aggiorna Pallino dall'app *Firebase App Tester*; le build lì scadono dopo 150 giorni. Servono
due secret: `PALLINO_DISTRIBUTION_APP_ID` (l'App ID Firebase dell'app `it.gabrielegroppo.pallino`,
`1:…:android:…`) e `PALLINO_DISTRIBUTION_SA_JSON` (la chiave JSON di un service account con il ruolo *Firebase App
Distribution Admin*). Senza, il passo si salta e il resto della pipeline non cambia; lo stesso se manca il gruppo del
branch. I gruppi si creano nella console, in *App Distribution → Testers & Groups*: le variabili (GitHub → Settings →
Secrets and variables → Variables) vogliono il loro alias, scritto sotto il nome.

**Firma**: tutti gli APK di release sono firmati con la stessa chiave, così ognuno aggiorna il precedente. La chiave
non è nel repo: sul PC è in `~/.android/pallino-release.jks` con la password in
`~/.android/pallino-release.properties` (Gradle la usa da sola per `assembleRelease`); su GitHub è nei secret
`PALLINO_KEYSTORE_BASE64`, `PALLINO_KEYSTORE_PASSWORD`, `PALLINO_KEY_ALIAS`. **Va conservata** (copia dei due file in
un posto sicuro): senza, nessun aggiornamento si potrà installare sopra l'app. Senza chiave la build di release
usa quella di debug, e la pipeline su `main` si ferma invece di pubblicare.

Le build di debug (Android Studio, `assembleDebug`) hanno la chiave di debug: non si installano sopra una
release, e viceversa, senza disinstallare.

## Sync di space e progetti


Pallino Cloud sincronizza progetti, note (con le immagini) e task con un cursore incrementale.
La variante `play` include push FCM opzionali: per una build con il progetto Firebase configurato passare
`-PfirebaseConfig=/percorso/google-services.json` oppure la variabile PALLINO_FIREBASE_CONFIG. La configurazione
client deve riferire it.gabrielegroppo.pallino. La variante `foss` non include Firebase. Il controllo periodico (ogni
30 minuti) vale per entrambe, anche con le push.
Il backend rimane utilizzabile su un proprio server. Dettagli e limiti: [SYNC.md](SYNC.md).
