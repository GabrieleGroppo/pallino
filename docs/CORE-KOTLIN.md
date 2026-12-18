# Add, ricorrenze e abitudini con il core Kotlin

Android e web condividono il parser di Add e il calcolo delle ricorrenze nel modulo `:core` del repository `pallino`. Android usa la build JVM e il web può caricare quella Kotlin/JS su richiesta. La cartella `core/` contiene il modulo generato, i tipi, i casi di prova, la licenza e un [manifest](../core/manifest.json) con la revisione sorgente e le impronte SHA-256 dei file.

## Prova locale

Con Node.js 22 esegui `npm ci`, `npm run build` e `node scripts/serve.mjs 4398`. Apri [Pallino Web](http://localhost:4398/tasks). Il server statico non include Pallino Cloud. La porta dedicata separa i dati del browser dalla versione abituale.

1. Completa il benvenuto con **Start empty** o **Start with the demo**.
2. In Tasks premi **A**, oppure apri **Add** e seleziona **Task**.
3. Scrivi `Chiamare Luca domani alle 17 !!! #docs`.
4. Premi **Core · TypeScript**. **Compare** esegue entrambi i parser in memoria sullo stesso testo, con lo stesso orario e le stesse impostazioni. Mostra le differenze e il tempo medio indicativo per produrre una task. Non crea task e non cambia la selezione. Il salvataggio automatico delle bozze di Add resta invariato.
5. Seleziona **Kotlin/JS**. Modifica la frase o usa le scorciatoie e salva normalmente. Puoi cambiare core sulla bozza in corso. Il ricaricamento della scheda ripristina TypeScript e conserva le task salvate.

Per provare una ricorrenza scrivi `Routine 31/01/2027 every month` in Add con una data di prova precedente al 31 gennaio 2027. **Compare** mostra il 28 febbraio in **Next if on time**. Salva e completa la task. Prova **Undo**, completala di nuovo, cambiale titolo a febbraio e completala una seconda volta. Il giorno previsto torna al 31 marzo. La task conserva il suo identificativo.

## Cosa passa dal core

Il contratto `src/lib/logic/add/TaskCore.ts` riguarda la lettura del testo delle task, la riscrittura con le scorciatoie, le evidenziazioni e la conversione in una task da salvare. Include anche la prossima data, la serie visibile e il risultato del completamento con le regole per le sottoattività. I punti di ingresso per Add, calendario, note e Tidy usano `parseTask`. L'interfaccia Svelte, le primitive di calendario, la risoluzione di persone e progetti, la persistenza e la sincronizzazione restano nel web. Il modulo non richiede una JVM nel browser.

Android e Kotlin/JS compilano lo stesso parser per date con anno, orari, luoghi, scorciatoie, ricorrenze e promemoria. I 19 casi in `core/contracts/add.json` vengono esportati insieme al modulo e letti da JUnit e Vitest. Entrambi i parser web lasciano nel titolo i promemoria che superano il massimo numero di minuti salvabile da Android, per esempio `Test ;999999999d`.

`activeCore.svelte.ts` mantiene un solo core attivo per scheda. Se il caricamento fallisce, resta attivo il parser precedente. Se un parser sperimentale fallisce durante la lettura, la stessa bozza viene interpretata da TypeScript. Il pulsante indica l'errore. Il selettore e Kotlin hanno moduli separati, esclusi dalla cache iniziale della PWA. Per usare Kotlin offline, apri prima la pagina online, ricaricala dopo l'installazione del service worker e scegli Kotlin una volta su quella build.

Per una ricorrenza il calendario e il dettaglio usano lo stesso motore scelto per Add. `logic/tasks/completion.ts` calcola l’intero gruppo prima di scrivere. Se il calcolo fallisce, scarta i risultati parziali e riparte dai dati originali con TypeScript. `SqliteTaskRepository` invia una sola transazione al worker. Un errore SQLite annulla la transazione senza ripeterla. Il worker usa solo funzioni indipendenti dallo stato Svelte.

Per provare una terza implementazione aggiungi un adattatore che implementi `TaskCore`, registralo con un import dinamico in `coreOptions.ts` e aggiungi il nome del modulo opzionale a `vite.config.ts` e `src/service-worker.ts`. Esegui lo stesso contratto e la suite di `TaskLanguage.test.ts` anche sul nuovo adattatore, includendo i casi delle ricorrenze.

## Build e verifica

```sh
npm ci
npm run build
npm run check
npm run test:recurrence
npm test -- --maxWorkers=3 --minWorkers=1
npm run check:size
npx playwright test tests/core.spec.ts
npx playwright test tests/core-perf.spec.ts --project=chromium
```

Per i test browser occorrono Chromium e Firefox di Playwright. La build normale usa l’ultima esportazione verificata in `core/dist`. Il comando `npm run build:core` esegue `./gradlew :core:exportAdd` nel progetto `../pallino` e copia tutti gli artefatti. Dopo l’aggiornamento esegui le verifiche e ricompila il sito. Per un percorso diverso puoi usare uno dei comandi seguenti.

```sh
PALLINO_ROOT=/percorso/pallino npm run build:core
PALLINO_CORE_EXPORT=/percorso/pallino/core/build/web npm run build:core
```

La seconda opzione riceve una build già pronta. Imposta anche `PALLINO_CORE_REVISION` con il commit che l’ha prodotta se lo conosci. Quando il codice del modulo ha modifiche locali o manca la revisione di una build fornita, il manifest registra `null`. Per l’integrazione esporta da un commit pulito. `npm run check:core`, eseguito anche da `npm run build`, controlla i cinque file rispetto al manifest senza accesso al repository Android. Vedi [core/LICENSE](../core/LICENSE) per il codice condiviso e [LICENSE](../LICENSE) per il progetto web.

Il controllo SHA-256 verifica i file distribuiti insieme. Due compilazioni dello stesso commit possono dare impronte diverse per `add.mjs`. Nella verifica del 18 dicembre 2026 variava l’ordine delle interfacce nei metadati di sei classi delle collezioni Kotlin. Entrambe le esportazioni hanno superato i 96 test di `TaskCore` e `TaskLanguage`.

## Checkpoint delle ricorrenze · 18 dicembre 2026

Il [contratto delle ricorrenze](../core/contracts/recurrence.json) aggiunge 22 casi con risultati attesi. La revisione sorgente è registrata nel [manifest](../core/manifest.json). Il comando `npm run test:recurrence` esegue le prove di calendario, calcolo e persistenza nel database SQLite in memoria.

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
