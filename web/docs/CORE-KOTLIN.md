# Add, ricorrenze, abitudini, promemoria e scadenze con il core Kotlin

Il modulo [`:core`](../../core/README.md) di questo repository contiene il parser di Add, le regole per ricorrenze, abitudini, promemoria e scadenze e, dal 24 dicembre 2026, l’unione dei testi di una nota, gli elenchi numerati e i codici QR. Android usa la build JVM, il web la build Kotlin/JS: dal 20 dicembre 2026 è l'**unico motore** del web per queste parti, e il vecchio codice TypeScript (parser, ricorrenze, promemoria, il selettore per scheda e **Compare**) non c'è più. Il web lo compila dal sorgente: `npm run core` lo fa con Gradle in `../core/build/web` (modulo, tipi e casi di prova) e il codice lo importa come `$core`. Di generato non c’è niente nel repository.

Restano in TypeScript ciò che il core non copre ancora: **Tidy** (il protocollo, il confronto fra le letture e Gemini), l'interfaccia Svelte, le primitive di calendario, la risoluzione di persone e progetti, la persistenza e la sincronizzazione. I **luoghi** non ci sono più, né qui né in Android: una frase che il parser condiviso legge ancora come luogo resta nel titolo.

## Prova locale

Con Node.js 22 esegui `npm ci`, `npm run build` e `node scripts/serve.mjs 4398`. Apri [Pallino Web](http://localhost:4398/tasks). Il server statico non include Pallino Cloud. La porta dedicata separa i dati del browser dalla versione abituale.

1. Completa il benvenuto con **Start empty** o **Start with the demo**.
2. In Tasks premi **A**, oppure apri **Add** e seleziona **Task**.
3. Scrivi `Chiamare Luca domani alle 17 !!! #docs`: data, ora, priorità e tag li legge il core Kotlin, a ogni tasto.
4. Per una ricorrenza scrivi `Routine 31/01/2027 every month` con una data di prova precedente al 31 gennaio 2027. Salva e completa la task, prova **Undo**, completala di nuovo, cambiale titolo a febbraio e completala una seconda volta: il giorno previsto torna al 31 marzo e la task conserva il suo identificativo.
5. Per i promemoria scrivi `Call tomorrow at 10am by tomorrow at 7pm ;1h`: l'avviso è alle 9 di domani (l'anticipo si calcola rispetto alle 10) e la scadenza rimane alle 19.

## Cosa passa dal core

Il contratto `src/lib/logic/core/TaskCore.ts` riguarda la lettura del testo delle task, la riscrittura con le scorciatoie, le evidenziazioni e la conversione in una task da salvare. Include anche la prossima data, la serie visibile, il risultato del completamento con le regole per le sottoattività e i promemoria. L'adattatore è `logic/core/kotlinCore.ts`; i punti di ingresso per Add, calendario, note e Tidy usano `parseTask` di `logic/core/sharedCore.ts`. Il modulo non richiede una JVM nel browser.

`sharedCore.ts` carica il core una volta, come chunk a sé, **mentre si apre il database**: la cornice (`ShellViewModel`) aspetta entrambi prima di mostrare qualcosa, così nessuna schermata calcola senza core. Poi `taskCore()` lo usa in modo sincrono. Il service worker lo mette in cache con il resto dell'app, quindi funziona offline dalla seconda visita; se non si può scaricare (offline prima della cache) l'app lo dice invece di aprire schermate che non saprebbero calcolare, e un nuovo tentativo riprova. `npm run check:size` lo conta a parte, con la sua soglia di 40 KiB gzip, fuori dal budget di 200 KiB del JavaScript iniziale.

Android e Kotlin/JS compilano lo stesso parser per date con anno, orari, scorciatoie, ricorrenze e promemoria. I casi in `core/contracts/add.json` vengono esportati insieme al modulo e letti da JUnit e Vitest. I promemoria che superano il massimo numero di minuti salvabile da Android, per esempio `Test ;999999999d`, restano nel titolo.

Per una ricorrenza `logic/tasks/completion.ts` calcola l’intero gruppo prima di scrivere e, se il calcolo fallisce, scarta i risultati parziali. `SqliteTaskRepository` invia una sola transazione al worker; un errore SQLite annulla la transazione senza ripeterla.

Per i promemoria, `TaskCore.reminders` restituisce minuti locali distinti per task e verifica quando una scadenza è superata. La scheda leader controlla gli avvisi ogni 20 secondi se l’app è aperta e ha il permesso di mostrare le notifiche. `reminderWindow` ricalcola il piano al cambio di elenco o di anticipo automatico e converte gli orari nel fuso corrente a ogni controllo.

Per le note, `TaskCore.notes` unisce due versioni di un testo (`MergeText.kt`; con il titolo, per la sincronizzazione, `NoteWords.kt`: lì il worker del database carica il core solo quando due testi sono da unire), dice che cosa cambia in un editor e tiene il conto degli elenchi numerati (`NumberedList.kt`); `TaskCore.qr` fa il QR degli inviti (`QrCode.kt`). I file `logic/notes/mergeText.ts`, `logic/notes/numberedLists.ts` e `logic/sharing/qrCode.ts` ne sono solo i punti di ingresso. Le regole di Mistral e di Tidy sono nel modulo ma non nel pacchetto per il web, che non le usa.

I checkpoint qui sotto sono del periodo in cui TypeScript e Kotlin/JS convivevano: i confronti fra i due motori sono rimasti come misurati allora.

## Build e verifica

```sh
npm ci
npm run build
npm run check
npm run test:recurrence
npm run test:reminders
npm test -- --maxWorkers=3 --minWorkers=1
npm run check:size
npx playwright test tests/core.spec.ts tests/reminders.spec.ts
npx playwright test tests/core-perf.spec.ts --project=chromium
npx playwright test tests/reminders-perf.spec.ts
```

Per i test browser occorrono Chromium e Firefox di Playwright. `npm run core` esegue `./gradlew :core:exportAdd`, e lo eseguono prima di tutto `dev`, `check`, `test` e `build`: se il Kotlin non è cambiato Gradle non fa niente. Serve un JDK, non l’SDK Android. Con `PALLINO_CORE_READY=1` si usa il core già compilato, come fanno l’immagine e la CI, che lo compila e prova una volta sola.

Due compilazioni dello stesso commit possono dare impronte diverse per `add.mjs`: varia l’ordine delle interfacce nei metadati di sei classi delle collezioni Kotlin, e nient’altro (visto il 18 e il 24 dicembre 2026).

## Testi delle note, elenchi numerati e QR · 24 dicembre 2026

Le tre parti sono passate dal TypeScript al core. Confronto fra le due versioni nello stesso browser, mediane di 24 giri alternati, in millisecondi:

| | Chromium, TypeScript | Chromium, core | Firefox, TypeScript | Firefox, core |
| :--- | ---: | ---: | ---: | ---: |
| Unire una nota da 150 KB, 70 modifiche | 0,63 | 0,95 | 0,81 | 1,14 |
| Unire 50 righe cambiate da entrambe le parti | 0,55 | 1,10 | 0,68 | 1,86 |
| Portare 35 modifiche nell'editor, 150 KB | 0,28 | 0,49 | 0,31 | 0,52 |
| Invio in un elenco di 10 voci | 0,0020 | 0,0025 | 0,0020 | 0,0032 |
| Invio in un elenco di 1.000 voci | 0,20 | 0,28 | 0,25 | 0,32 |
| QR di un invito | 1,48 | 0,57 | 1,21 | 0,68 |
| QR più grande possibile (2.331 byte) | 32 | 10 | 26 | 12 |

- Stessi risultati su 30.000 testi a caso (unione, modifiche, elenchi) e 150 QR, nei due browser.
- Dividere un testo in righe con una `Regex` di Kotlin prendeva circa metà del tempo dell'unione di una nota lunga in Chromium e di più in Firefox: ora è `split('\n')`, con i ritorni a capo sistemati prima solo se ci sono.
- Peso: il core passa da 34,2 a 38,5 KB compressi (limite 40), senza gli adattatori di Mistral e Tidy, che il web non usa; con quelli sarebbe a 42,7. Il JavaScript iniziale scende da 187,6 a 186,4 KB.
- App intera (`perf.spec.ts` e `note-perf.spec.ts`, tre giri alternati prima e dopo, Chromium con la CPU rallentata 4 volte e Firefox): stessi tempi, entro la variabilità fra un giro e l'altro. Spuntare una casella in una nota pesante, in Chromium, prende a volte due fotogrammi invece di uno, con tutte e due le versioni (4 volte su 7 dopo, 1 su 7 prima): troppo pochi giri per dire se c'è una differenza.

## Checkpoint dei promemoria · 19 dicembre 2026

Il [contratto dei promemoria](../../core/contracts/reminders.json) contiene 22 casi comuni a TypeScript, Kotlin/JS e Android. I sei file esportati provengono da `pallino` al commit `44e064f`. Lo schema resta allineato a Room 16.

| Prova | Risultato atteso |
|---|---|
| Anticipo oltre la mezzanotte, 29 febbraio e passaggio d’anno | Il minuto locale rimane corretto anche prima del 1970 e con un anticipo di 2.147.483.647 minuti. |
| Completamento di una ricorrenza | L’anticipo segue la prossima data. Il promemoria assoluto scompare e la scadenza fissa rimane. |
| Scadenza nella lista | Se è indicata un’ora, la task aperta è in ritardo dal minuto successivo. Senza ora, il giorno intero è valido. |
| Cambio dell’ora a Roma | In primavera l’avviso delle 03:05 precede quello delle 02:30, che slitta alle 03:30. In autunno le 02:30 producono un solo avviso. |
| Cambio di fuso con l’elenco già caricato | Un avviso per le 10 segue l’ora locale passando da Roma a New York. |
| Cambio di scheda leader, revoca del permesso, riassegnazione e riavvio | Vengono inviati solo gli avvisi ancora dovuti. Un errore a metà del calcolo Kotlin lascia ripartire TypeScript prima di notificare. |

Per ripetere la suite mirata esegui `TZ=Europe/Rome npm run test:reminders` e sostituisci il fuso con `America/New_York`, `Australia/Lord_Howe` o `Pacific/Kiritimati`. In `tests/reminders.spec.ts` Playwright controlla l’orologio e simula l’API Notification in Chromium e Firefox. Sul Pixel 10 virtuale con API 37 la prova ha usato gli allarmi e le notifiche di Android, compreso il riavvio dell’app.

### Controllo periodico su 10.000 task

La prova `tests/reminders-perf.spec.ts` esegue entrambi i motori in memoria. Su 10.000 task, 5.000 sono aperte e destinate all’utente. Dei loro 8.333 avvisi distinti, 238 rientrano nei 20 secondi osservati. La prova verifica ogni volta gli ID e il loro ordine. Dopo cinque giri di riscaldamento misura 40 passaggi a ordine alternato. I tempi comprendono la conversione nel fuso corrente e la selezione delle task. Sono esclusi il caricamento del modulo, SQLite e la visualizzazione delle notifiche.

| Browser e motore | Ricalcolo, mediana / p95 in ms | Riuso, mediana / p95 in ms |
|---|---:|---:|
| Chromium, TypeScript | 2,8 / 3,0 | 1,4 / 1,5 |
| Chromium, Kotlin/JS | 8,0 / 8,5 | 1,5 / 1,6 |
| Firefox, TypeScript | 5 / 5 | 2 / 3 |
| Firefox, Kotlin/JS | 14 / 16 | 1 / 2 |

Con gli orari già calcolati i tempi sono simili. Il ricalcolo completo ha un costo maggiore in Kotlin/JS. TypeScript resta il motore predefinito. In Chromium la mediana per carattere nel campo Add è stata di 0,295 ms in TypeScript e 0,309 ms in Kotlin/JS. Il JavaScript iniziale occupa 198,1 KiB gzip su 200.

### Esito delle verifiche dei promemoria

- I 57 test mirati sono passati in ciascuno dei quattro fusi. La suite web ha superato 565 test. I 9 di sincronizzazione sono passati separatamente su Pallino Cloud locale `ad0b3ae` con PostgreSQL 18, insieme ai 5 test browser Cloud. Una bozza Kotlin con due promemoria è arrivata al client TypeScript con la scadenza corretta. Dopo il completamento sincronizzato, il client Kotlin ha escluso entrambi gli avvisi.
- Chromium ha superato 179 test e Firefox 174, con 7 prove saltate in totale. Android ha superato 1.360 test con 27 saltati e 21 avvisi lint, senza errori. Sono passati anche gli 11 test comuni sia su JVM sia su Node.

## Checkpoint delle ricorrenze · 18 dicembre 2026

Il [contratto delle ricorrenze](../../core/contracts/recurrence.json) aggiunge 22 casi con risultati attesi. Il comando `npm run test:recurrence` esegue le prove di calendario, calcolo e persistenza nel database SQLite in memoria.

| Prova | Risultato da verificare |
|---|---|
| 50.000 combinazioni Android | Il salto diretto alla prossima data coincide con il calcolo di un periodo alla volta tramite `java.time`. |
| 146.097 giorni dal 1800 al 2199 | TypeScript e Kotlin/JS rispettano fine mese e giorni lavorativi sull’intero ciclo gregoriano. |
| 10.000 attività e importazione con ciclo | Il calcolo produce una sola modifica per attività. La preparazione di Undo termina anche con collegamenti circolari. |
| Errore durante il calcolo e durante la scrittura | Il primo consente di ricalcolare. Il secondo lascia intatti anche i figli già aggiornati e i loro promemoria. |
| Genitore mensile, figlia ordinaria e figlia giornaliera | Si conservano ID, nota, progetto, scadenza e promemoria relativi. Undo ripristina anche i promemoria assoluti. |
| Data esplicita e giorno settimanale in conflitto | In `tomorrow morning every friday` la prima data resta domani e la cadenza rimane settimanale da quel giorno. La scelta di prodotto è ancora aperta. |

Per ripetere i controlli in fusi diversi esegui `TZ=Europe/Rome npm run test:recurrence`, poi usa `America/New_York` e `Pacific/Kiritimati`. Le date del core sono giorni locali. Queste prove non coprono la consegna di notifiche durante un cambio d’ora. Lo schema resta allineato a Room 16.

### Prova di persistenza con 10.000 attività

```sh
PALLINO_RECURRENCE_STRESS=1 npm run test:recurrence -- --maxWorkers=1 --minWorkers=1
```

La prova estesa prepara un gruppo con 9.999 figlie e promemoria in SQLite WASM. Per ogni motore verifica che il completamento richieda una sola transazione e Undo una seconda. Rilegge il database e confronta tutti i campi con lo stato iniziale. Il test di errore genera intenzionalmente `SQLITE_CONSTRAINT_TRIGGER` quando la prima sottoattività è già cambiata.

### Verifica della build

Nella prova del 18 dicembre il primo caricamento ha richiesto 198,6 KiB gzip su 200 KiB disponibili. Il test di Add su Chromium ha misurato una mediana per carattere di 0,338 ms con TypeScript e 0,351 ms con Kotlin/JS su 15 passaggi. La misura riguarda l’inserimento della frase e il layout. Il modulo opzionale resta separato. Nei test browser una task mensile mantiene il 31 dopo modifica e ricarica. Il test con una figlia ordinaria e una settimanale include **Complete all**, Undo e riapertura, anche offline in Chromium.

### Esito delle verifiche

- Il core provato proviene da `pallino` al commit `b656cae`. I cinque file esportati coincidono con l’esportazione prodotta dal modulo Kotlin. Gli 8 test comuni passano sia su JVM sia su Node.
- Android ha superato 1.356 test con 27 saltati. Lint ha restituito 21 avvisi e zero errori. Sull’AVD temporaneo Pixel 10 con API 37 e Play debug 0.29.0, la task giornaliera è rimasta corretta dopo due completamenti, Undo e riavvio.
- Sul web sono passati 512 test unitari. I 9 che richiedono un server Cloud sono rimasti esclusi. La prova Markdown con 12.000 aperture di grassetto ha impiegato 2,43 s con le suite parallele e 0,72 s nella suite isolata, con un limite di 2 s.
- La suite mirata ha superato 69 prove in ciascuno dei tre fusi e 71 con la verifica estesa di SQLite. La durata della prova estesa comprende la preparazione e la rilettura di tutti i dati.
- La suite browser ha superato 341 prove con 7 saltate. Dopo l’ottimizzazione di Undo, la nuova build ha superato 80 prove mirate con 6 saltate. Le nuove verifiche delle sottoattività sono passate in entrambi i browser. Sono passate anche le 32 prove su task e ricerca in `app.spec.ts`. I gruppi si sovrappongono.

## Misure locali del primo prototipo

Su Chromium con build di produzione, il primo caricamento ha richiesto 197,9 KiB di JavaScript gzip contro 197,1 KiB della base. La soglia del progetto è 200 KiB. Il modulo Kotlin separato pesa circa 30 kB gzip. Lo script di misura conteggia il JavaScript della pagina separatamente dai worker e da SQLite.

Per includere la base, avvia una build originale a parte e imposta `PALLINO_BASELINE=http://127.0.0.1:4397` per il test `core-perf`. Dopo tre giri di riscaldamento, il test alterna le build e misura 15 passaggi su due frasi, un carattere alla volta. Include la gestione dell'input sintetico, l'aggiornamento Svelte e il layout. Esclude il download, la tastiera fisica e la visualizzazione del fotogramma. In una seconda esecuzione le mediane erano 0,319 ms per la base, 0,325 ms con il selettore su TypeScript e 0,321 ms su Kotlin/JS. Le variazioni fra passaggi superano queste differenze. **Compare** isola invece il costo di lettura e conversione della frase corrente.
