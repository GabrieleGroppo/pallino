# Pallino Web con il parser di Add in Kotlin

Android e web condividono il parser di Add nel modulo `:core` del repository `pallino`. Android usa la build JVM e il web può caricare quella Kotlin/JS su richiesta. La cartella `core/` contiene il modulo generato, i tipi, i casi di prova, la licenza e un [manifest](../core/manifest.json) con la revisione sorgente e le impronte SHA-256 dei file.

## Prova locale

Con Node.js 22 esegui `npm ci`, `npm run build` e `node scripts/serve.mjs 4398`. Apri [Pallino Web](http://localhost:4398/tasks). Il server statico non include Pallino Cloud. La porta dedicata separa i dati del browser dalla versione abituale.

1. Completa il benvenuto con **Start empty** o **Start with the demo**.
2. In Tasks premi **A**, oppure apri **Add** e seleziona **Task**.
3. Scrivi `Chiamare Luca domani alle 17 !!! #docs`.
4. Premi **Core · TypeScript**. **Compare** esegue entrambi i parser in memoria sullo stesso testo, con lo stesso orario e le stesse impostazioni. Mostra le differenze e il tempo medio indicativo per produrre una task. Non crea task e non cambia la selezione. Il salvataggio automatico delle bozze di Add resta invariato.
5. Seleziona **Kotlin/JS**. Modifica la frase o usa le scorciatoie e salva normalmente. Puoi cambiare core sulla bozza in corso. Il ricaricamento della scheda ripristina TypeScript e conserva le task salvate.

## Cosa passa dal core

Il contratto `src/lib/logic/add/TaskCore.ts` riguarda la lettura del testo delle task, la riscrittura con le scorciatoie, le evidenziazioni e la conversione in una task da salvare. I punti di ingresso per Add, calendario, note e Tidy usano `parseTask`. L'interfaccia Svelte, le primitive di calendario, la risoluzione di persone e progetti, la persistenza e la sincronizzazione restano nel web. Il modulo non richiede una JVM nel browser.

Android e Kotlin/JS compilano lo stesso parser per date con anno, orari, luoghi, scorciatoie, ricorrenze e promemoria. I 19 casi in `core/contracts/add.json` vengono esportati insieme al modulo e letti da JUnit e Vitest. Entrambi i parser web lasciano nel titolo i promemoria che superano il massimo numero di minuti salvabile da Android, per esempio `Test ;999999999d`.

`activeCore.svelte.ts` mantiene un solo parser attivo per scheda. Se il caricamento fallisce, resta attivo il parser precedente. Se un parser sperimentale fallisce durante la lettura, la stessa bozza viene interpretata da TypeScript. Il pulsante indica l'errore. Il selettore e Kotlin hanno moduli separati, esclusi dalla cache iniziale della PWA. Per usare Kotlin offline, apri prima la pagina online, ricaricala dopo l'installazione del service worker e scegli Kotlin una volta su quella build.

Per provare una terza implementazione aggiungi un adattatore che implementi `TaskCore`, registralo con un import dinamico in `coreOptions.ts` e aggiungi il nome del modulo opzionale a `vite.config.ts` e `src/service-worker.ts`. Esegui lo stesso contratto e la suite di `TaskLanguage.test.ts` anche sul nuovo adattatore.

## Build e verifica

```sh
npm ci
npm run build
npm run check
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

La seconda opzione riceve una build già pronta. Imposta anche `PALLINO_CORE_REVISION` con il commit che l’ha prodotta se lo conosci. Quando il codice del modulo ha modifiche locali o manca la revisione di una build fornita, il manifest registra `null`. Per l’integrazione esporta da un commit pulito. `npm run check:core`, eseguito anche da `npm run build`, controlla i quattro file rispetto al manifest senza accesso al repository Android. Vedi [core/LICENSE](../core/LICENSE) per il codice condiviso e [LICENSE](../LICENSE) per il progetto web.

Il controllo SHA-256 verifica i file distribuiti insieme. Due compilazioni dello stesso commit possono dare impronte diverse per `add.mjs`. Nella verifica del 18 dicembre 2026 variava l’ordine delle interfacce nei metadati di sei classi delle collezioni Kotlin. Entrambe le esportazioni hanno superato i 96 test di `TaskCore` e `TaskLanguage`.

## Misure locali del primo prototipo

Su Chromium con build di produzione, il primo caricamento ha richiesto 197,9 KiB di JavaScript gzip contro 197,1 KiB della base. La soglia del progetto è 200 KiB. Il modulo Kotlin separato pesa circa 30 kB gzip. Lo script di misura conteggia il JavaScript della pagina separatamente dai worker e da SQLite.

Per includere la base, avvia una build originale a parte e imposta `PALLINO_BASELINE=http://127.0.0.1:4397` per il test `core-perf`. Dopo tre giri di riscaldamento, il test alterna le build e misura 15 passaggi su due frasi, un carattere alla volta. Include la gestione dell'input sintetico, l'aggiornamento Svelte e il layout. Esclude il download, la tastiera fisica e la visualizzazione del fotogramma. In una seconda esecuzione le mediane erano 0,319 ms per la base, 0,325 ms con il selettore su TypeScript e 0,321 ms su Kotlin/JS. Le variazioni fra passaggi superano queste differenze. **Compare** isola invece il costo di lettura e conversione della frase corrente.
