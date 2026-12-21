# Pallino sul Play Store

Cosa manca per pubblicare Pallino sul Play Store, a partire dalla 0.19.0 (30 novembre 2026). Si spunta man mano.

Il tempo lo decide il test chiuso: un account personale deve tenere almeno 12 tester per 14 giorni di fila prima di
chiedere la produzione. Conviene farlo partire il prima possibile, quindi l'ordine è:

1. le due decisioni;
2. l'app: `targetSdk` 36 e il bundle AAB;
3. i moduli di Play Console e la scheda dello store;
4. test interno, poi test chiuso con i tester;
5. produzione, dopo i 14 giorni.

Il lavoro sul server va in parallelo e non blocca niente.

## Due decisioni da prendere subito

- [ ] **Tipo di account Play Console.** Un account personale creato dopo il 13 novembre 2023 deve fare il test chiuso
  (12 tester, 14 giorni). Un account organizzazione ne è esente, ma chiede un numero D-U-N-S. I gruppi di tester di
  Firebase App Distribution (`PALLINO_DISTRIBUTION_GROUP_RELEASE`) possono diventare i tester del test chiuso.
- [ ] **Chiave di firma.** Non si cambia più dopo il primo caricamento. Consigliato: dare a Play App Signing la chiave
  di oggi (`~/.android/pallino-release.properties`, la stessa degli APK su GitHub).

| Scelta | APK di GitHub e Play Store | `assetlinks.json` | Verifica sviluppatore (2027) |
| --- | --- | --- | --- |
| Chiave di oggi (consigliata) | si aggiornano a vicenda | un'impronta sola, si fa subito | una chiave per entrambi i canali |
| Chiave nuova generata da Google | chi passa a Play disinstalla: senza Cloud o backup perde i dati | l'impronta di Google, nota solo dopo il primo caricamento | due chiavi da registrare |

## L'app

- [x] **`targetSdk` da 35 a 36.** Obbligatorio per app nuove e aggiornamenti dal 31 agosto 2026. Android 16 cambia il
  gesto Indietro (anteprima predefinita), rende obbligatorio il layout a tutto schermo e ignora i blocchi di
  orientamento sugli schermi grandi. Fatto il 30 novembre 2026: l'app era già a tutto schermo, non blocca
  l'orientamento e usa solo i `BackHandler` di Compose, che reggono l'Indietro predittivo. I test di Robolectric restano
  su API 35 (`robolectric.properties`): la sua API 36 non gira su JDK 25. Il lint segnala ancora *OldTargetApi* perché
  esiste già la 37, che il Play Store non chiede ancora.
- [ ] **Bundle AAB.** Il Play Store vuole un AAB: `./gradlew :app:bundlePlayRelease`, flavor `play`. Oggi
  `build-apk.yml` e `scripts/release.sh` producono solo l'APK.
- [ ] **Sveglie esatte.** L'app già controlla `canScheduleExactAlarms()` e chiede il permesso
  (`notify/ReminderAlarms.kt`). Da riprovare su un'installazione pulita: da Android 14 `SCHEDULE_EXACT_ALARM` è negato
  finché l'utente non lo concede.
- [ ] **AI.** La policy sui contenuti generati dall'AI chiede una segnalazione nell'app, ma per ora esclude le app di
  produttività che usano l'AI per migliorare una funzione che hanno già. Estrarre attività e leggere il testo da una
  foto (Gemini o Mistral con la chiave dell'utente, modelli locali da Hugging Face) dovrebbe rientrarci: da confermare nel
  modulo.

## Il server

- [ ] **`/.well-known/assetlinks.json` su `cloud.pallino.me`** (oggi 404). Con la chiave di oggi si fa subito.
  Proposta: servirlo da una variabile di pallino-cloud, non come file dell'app web, così un server in self-hosting non
  dichiara l'app ufficiale. Non è un requisito: senza, il link d'invito si apre nel browser (Join dell'app web); il QR
  code apre l'app comunque.
- [ ] **Notifiche push.** `cloud.pallino.me` le ha spente: `push_project_id` è vuoto in `/v1/capabilities`, cioè manca
  `FCM_CREDENTIALS_FILE`. Le modifiche da un altro dispositivo arrivano solo alla sincronizzazione successiva. Decidere
  se attivarle.
- [ ] **Vecchio dominio** `pallino-cloud.gabrielegroppo.it`: tenerlo acceso fino al 7 dicembre 2026, quando scadono gli
  inviti mandati prima della correzione, poi spegnerlo. Chi si era collegato a quell'indirizzo fa logout e login.

## I moduli di Play Console

- [ ] **Privacy policy** a un indirizzo pubblico, per esempio `pallino.me/privacy`. La sezione «Privacy» del sito è una
  presentazione, non una policy. Deve coprire:
    - i dati sul telefono;
    - Pallino Cloud: email, nome, note, attività, foto;
    - Firebase Cloud Messaging per le notifiche;
    - Gemini e Mistral, con la chiave dell'utente;
    - i modelli scaricati da Hugging Face;
    - le anteprime dei segnalibri, che aprono le pagine salvate;
    - il calendario, letto solo sul telefono;
    - la dettatura vocale.
- [ ] **Sicurezza dei dati**: si ricava dalla privacy policy.
- [ ] **Eliminazione dell'account**: c'è nell'app (Profilo) e nell'app web. Serve un indirizzo pubblico che spieghi come
  farla.
- [ ] **Accesso all'app** per i revisori: un account Pallino Cloud di prova.
- [ ] **Classificazione dei contenuti, pubblico di destinazione** (non per bambini) **e pubblicità** (nessuna).
- [ ] **Scheda dello store**: descrizione breve (80 caratteri) e lunga, icona 512×512, immagine in evidenza 1024×500,
  almeno 2 screenshot. Su pallino.me c'è materiale da riusare.

## Pubblicazione

- [ ] Test interno: il primo AAB, caricato a mano.
- [ ] Test chiuso: almeno 12 tester iscritti per 14 giorni di fila.
- [ ] Richiesta di accesso alla produzione, poi produzione.
- [ ] `scripts/release.sh` e la CI producono anche l'AAB, e lo caricano se si decide di automatizzare.
- [ ] **Verifica sviluppatore per gli APK fuori dal Play Store.** Da Play Console si registrano il pacchetto e la
  chiave degli APK di GitHub. Obbligatoria in Brasile, Indonesia, Singapore e Thailandia dal 30 settembre 2026, nel
  resto del mondo dal 2027.

## Già verificato il 30 novembre 2026

| Cosa | Esito |
| --- | --- |
| Link d'invito | Il server aveva ancora `PUBLIC_URL=https://pallino-cloud.gabrielegroppo.it`. L'API è stata ricreata alle 10:37 UTC e ora dà `https://cloud.pallino.me`, anche nell'anteprima (provato con un account usa e getta, poi cancellato). |
| QR code | Porta `pallino://invite#<segreto>`, senza dominio: apre l'app su qualunque server. |
| Link incollato in Join | Conta solo il segreto, mandato al server dell'account di chi entra. |
| Logout | Cancella sessione e server; il login propone `cloud.pallino.me`. Una sessione scaduta propone il server su cui era (voluto, 0.15.1). |
| `targetSdk` 36 | Emulatore Pixel 10a, Android 17, build di debug: avvio, Indietro (anche a metà gesto) sulla pagina di una task, il menù laterale, i filtri, Add e la prima pagina, che esce mostrando la Home. Nessun crash. |
| Pagine da 16 KB | Le librerie native dell'APK (LiteRT-LM, DataStore, graphics-path) hanno i segmenti allineati a 16 KB e lo zip passa `zipalign -P 16`: il requisito di Google Play per `targetSdk` 35 e oltre è già rispettato. |
| Self-hosting | Funziona senza `assetlinks.json`: QR code, o il link incollato in Join. Chi invita e chi entra devono essere sullo stesso server. |

## Fonti

- [Requisito del target API level](https://support.google.com/googleplay/android-developer/answer/11926878) e
  [Target SDK](https://developer.android.com/google/play/requirements/target-sdk)
- [Test chiuso per i nuovi account personali](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Android developer verification](https://android-developers.googleblog.com/2026/03/android-developer-verification.html)
  e [Understanding Android developer verification](https://support.google.com/android-developer-console/answer/16561738)
- [Policy sui contenuti generati dall'AI](https://support.google.com/googleplay/android-developer/answer/14094294)
- [Sveglie esatte da Android 14](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms)
