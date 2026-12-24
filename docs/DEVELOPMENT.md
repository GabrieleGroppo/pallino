# Sviluppare Pallino

Come si compila, si prova e si pubblica l'app Android. Pallino Web è nello stesso repository, in
[`web/`](../web/README.md), e usa le regole comuni di [`core/`](../core/README.md). L'architettura è in [MVVM.md](MVVM.md), la sincronizzazione in
[SYNC.md](SYNC.md), le prestazioni in [PERFORMANCE.md](PERFORMANCE.md).

## Compilare e provare


`scripts/check.sh` fa test e lint e li riassume in una riga (`--install` installa anche la build di debug
sull'emulatore).

## Branch, versioni e release

Il lavoro segue **GitFlow** (non trunk-based): `main` contiene solo versioni rilasciate, `dev` integra il lavoro
finito, ogni modifica nasce su `feature/<nome>` da `dev` e ci rientra con un merge `--no-ff`. Le versioni seguono
**Semantic Versioning** (`MAJOR.MINOR.PATCH`; finché la prima cifra è 0 l'app è in beta). Le regole complete sono nelle
skill [`gitflow`](../.claude/skills/gitflow/SKILL.md) e [`semver`](../.claude/skills/semver/SKILL.md). Cosa porta ogni
versione è nel [CHANGELOG](../CHANGELOG.md): ogni feature aggiunge le sue righe sotto `[Unreleased]` prima di entrare in `dev`.

```bash
scripts/release.sh status        # ultima versione, cosa aspetta su dev, branch aperti
scripts/release.sh start 0.15.0  # release/0.15.0 da dev: versionName, versionCode e CHANGELOG aggiornati
scripts/release.sh finish        # gate: CI verde sul branch; poi merge in main, tag v0.15.0, merge in dev
scripts/release.sh publish       # push di main, dev e del tag insieme; segue la CI fino alla Release
scripts/release.sh hotfix        # hotfix/0.15.1 da main, per un bug della versione rilasciata
scripts/dora.py                  # le quattro metriche DORA lette dai tag v*
```

Su GitHub `main` e `dev` non accettano force push né cancellazioni, e i tag `v*` non si spostano né si cancellano:
una versione pubblicata resta quella. Dependabot apre ogni settimana le pull request degli aggiornamenti delle
dipendenze verso `dev`.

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
./gradlew assemblePlayRelease     # APK: app/build/outputs/apk/play/release/app-play-release.apk
```

**Scaricare l'ultima versione**: a ogni push su un branch il workflow `.github/workflows/build-apk.yml` cerca
segreti finiti nei commit (gitleaks) e compila l'APK firmato; test e lint li fa solo dove nasce una versione, su
`main`, `release/*` e `hotfix/*` (su `dev` e sui feature branch li fa `scripts/check.sh` prima del merge). Se uno di
questi passi fallisce non si pubblica niente. Su `main`, che riceve solo i merge di release e hotfix, pubblica l'APK in una **Release** "vX.Y.Z" del
repository, pubblica, con la sezione di quella versione del CHANGELOG come note. Si
ferma se `versionName` non è `X.Y.Z` o se quel tag è già su un altro commit, cioè una release senza versione nuova.
Restano le ultime 5 Release, ma i tag `v*` restano tutti. Su `dev` pubblica una prerelease "dev build N". Un push che
tocca solo `web/` non compila né pubblica un APK: di Pallino Web si occupa `.github/workflows/web.yml`.
Dal telefono, da github.com loggato: *Releases → Latest* (`/releases/latest`) e si scarica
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
