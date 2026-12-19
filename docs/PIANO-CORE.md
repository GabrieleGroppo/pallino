# Piano di migrazione del core di Pallino

Piano del 17 dicembre 2026, aggiornato il 19 dicembre dopo la migrazione di Add, ricorrenze, promemoria, scadenze e Tidy.

Il prossimo passo proposto riguarda le task nelle note. Sul web Kotlin/JS rimane facoltativo. Prima di cambiare il motore predefinito vanno verificati il primo uso offline e i tempi sulle liste grandi.

## Punto di partenza

Il [modulo Kotlin Multiplatform](../core/README.md) compila lo stesso parser per Android tramite JVM e per il browser tramite Kotlin/JS. Android lo usa direttamente. Nel client Svelte, TypeScript è il predefinito e **Core → Kotlin/JS** attiva il modulo per la scheda. **Compare** esegue entrambi solo su richiesta. Il [contratto di Add](../core/contracts/add.json) raccoglie 19 casi confrontati su Android e sui due parser web.

Il client web usa l'ultima esportazione. Una modifica Kotlin raggiunge il browser dopo una nuova esportazione e una nuova build web. Il target iOS è ancora da configurare. Per ora bastano i repository esistenti, con il modulo in `pallino`, Svelte in `pallino-web` e il server in `pallino-cloud`.

## Checkpoint della fase 1 · 18 dicembre 2026

Il [contratto delle ricorrenze](../core/contracts/recurrence.json) definisce 22 esempi per Android, Kotlin/JS e TypeScript. La regola condivisa calcola data, serie, record e spostamento delle figlie senza ricorrenza propria. L’interfaccia web usa il motore selezionato anche per il calendario e per il completamento. Ogni client applica il risultato in un’unica operazione e gestisce Undo. Restano invariati schema Room 16, backup e protocollo di sincronizzazione.

Oltre agli esempi comuni, i test confrontano 50.000 combinazioni con `java.time`, verificano sul web fine mese e giorni lavorativi per un ciclo gregoriano di 400 anni e simulano un errore a metà della scrittura SQLite. Su Android la prova con Room verifica due riaperture e il ripristino di task, collegamenti e promemoria. Vedi anche [la prova sul dispositivo](MVVM.md#ricorrenze-e-abitudini-condivise-18-dicembre-2026).

## Checkpoint della fase 2 · 18 dicembre 2026

Il [contratto dei promemoria](../core/contracts/reminders.json) definisce 22 esempi per Android, Kotlin/JS e TypeScript. Una task delle 10 con scadenza alle 19 e anticipo di un’ora genera un avviso alle 9. Gli avvisi coincidenti per la stessa task contano una volta sola. Le prove includono tutti i minuti del giorno, 50.000 confronti con `java.time` e 10.000 task nel web.

Il core calcola i minuti locali. I client li convertono in istanti prima di ordinare e consegnare gli avvisi. A Roma, quando si salta dalle 2 alle 3, le 02:30 diventano le 03:30 e l’avviso delle 03:05 arriva per primo. Quando l’ora si ripete, l’avviso delle 02:30 arriva solo la prima volta. Entrambi i casi sono coperti su Android e nei due browser. Vedi anche [la prova di riavvio](MVVM.md#promemoria-e-scadenze-condivisi-18-dicembre-2026).

**Bilancio.** Le regole comuni hanno permesso di verificare le stesse scelte su entrambi i client e di individuare un errore nell’ordine di consegna. Ricalcolare via Kotlin/JS tutti gli orari di 10.000 task ha un costo visibile. Il web riusa gli orari finché elenco, anticipo e motore rimangono invariati e verifica il fuso a ogni controllo. Per i prossimi incrementi privilegiare operazioni circoscritte come la revisione di una sola bozza.

## Checkpoint della fase 3 · 19 dicembre 2026

Il [contratto di Tidy](../core/contracts/tidy.json) riproduce 20 risposte sintetiche del protocollo v2 senza chiamare servizi esterni. Dopo la validazione della risposta, il core confronta otto campi, applica la preferenza in caso di disaccordo e ricostruisce il testo modificabile. Il parser di Add verifica la collocazione delle parole prima di proporre l’anteprima. Le 256 combinazioni dei campi sono coperte su JVM e JS.

I client conservano la gestione dei provider, gli identificativi, il salvataggio e il ripristino del testo. Android mantiene i modelli locali e il cloud. Nel browser il profilo offre solo *Off* e *Cloud*. Una risposta già ottenuta può essere riutilizzata senza inviare di nuovo la bozza.

## Caso ancora da decidere

Una task contiene sia `tomorrow morning` sia `every friday`, una scadenza per domani alle 19 e un promemoria `;1h`. Con le impostazioni predefinite, i due parser web concordano. Il confronto in Add ora mostra anche la seconda data prevista se la task viene completata in tempo. Simulando il completamento nel giorno previsto con la funzione web `completeOccurrence`, si ottiene quanto segue.

| Giorno di inserimento | Prima occorrenza | Dopo il completamento | Scadenza |
|---|---|---|---|
| Gio 17 dicembre 2026 | Ven 18 alle 10 | Ven 25 alle 10 | 18 dicembre alle 19 |
| Ven 18 dicembre 2026 | Sab 19 alle 10 | Sab 26 alle 10 | 19 dicembre alle 19 |
| Sab 19 dicembre 2026 | Dom 20 alle 10 | Dom 27 alle 10 | 20 dicembre alle 19 |

La data esplicita prevale sul giorno della ricorrenza. La regola salvata contiene solo un intervallo settimanale. Di conseguenza il venerdì si perde quando domani è un altro giorno. La scadenza fissa segue invece la regola documentata per l'intera task in [FEATURES.md](FEATURES.md). Il promemoria relativo viene calcolato alle 9 a partire dall'orario della task. L'invio effettivo dipende anche dall'assegnatario.

**Scelta proposta da validare prima di cambiare il comportamento.** Se la data iniziale e il giorno settimanale entrano in conflitto, mostrare in anteprima il giorno effettivo e la seconda occorrenza. Offrire di partire dal primo venerdì utile o di mantenere la data scritta e ripetere da quel giorno. Se la prima data supera la scadenza, segnalarlo. Conservare il comportamento delle task già salvate. Separare questa decisione dalla migrazione tecnica e valutarla secondo le regole SemVer di Add. Il confronto deve verificare anche un esito atteso indipendente dai due parser.

## Sequenza di lavoro

Una riga può richiedere più branch brevi `feature/*` da `dev`. Ogni passaggio deve lasciare entrambi i client utilizzabili. Le fasi 4–6 sono selettive.

| Fase | Cosa condividere | Prova per chiudere la fase |
|---|---|---|
| 0 · Consolidare Add | Identificare la revisione del core, produrre JS, tipi e casi assieme. Verificare anche la task salvata, le azioni sulle date, gli intervalli di testo e l'assegnatario risolto. | Riprodurre i tre giorni sopra. Coprire la scelta di prodotto concordata e i promemoria fuori intervallo. Salvare da Add, calendario e note, riaprire offline e annullare una volta. |
| 1 · Ricorrenze e abitudini | Estrarre prima il calcolo della prossima data e della serie da `data/Recurrence.kt` e `logic/tasks/recurrence.ts`. Poi estrarre le modifiche a task e figli da `DataEditor.completeOccurrence` e `logic/tasks/completion.ts`. | Confrontare 31 gennaio → febbraio → 31 marzo, 29 febbraio, weekend, anticipi e ritardi, cadenza fissa e dal completamento, figlie indipendenti, serie e record. Stesso ID, stessi collegamenti, una sola transazione e annullamento completo. |
| 2 · Promemoria e scadenze | Condividere il calcolo degli istanti locali, gli anticipi, i destinatari e la deduplicazione. Distinguere il promemoria relativo da quello assoluto. | Su task alle 10 con scadenza alle 19, `;1h` vale le 9. Verificare task altrui, nessun assegnatario, mezzanotte, ora legale e riavvio. I sistemi operativi e il browser gestiscono la consegna. |
| 3 · Tidy | Condividere il confronto tra testo, regole e risposta AI già ricevuta, oltre alla ricostruzione delle parole di Add. | Riprodurre risposte registrate senza richieste reali. Confrontare conflitti, progetto, data, scadenza, anteprima e ripristino del testo originale. |
| 4 · Task nelle note e liste | Prima riferimenti alle task e testo delle checklist, poi riordino, tag, titoli e template. Lasciare l'editor e il disegno dei blocchi al client. | Una nota con collegamenti mantiene ID, ordine e testo dopo spunta, spostamento, annullamento e riapertura. Provare note da 150 KB e caratteri Unicode. |
| 5 · Filtri, ricerca e pianificazione | Portare definizioni di stato, appartenenza ai filtri e regole del piano giornaliero. Mantenere indici FTS, query, virtualizzazione, layout e trascinamento nel web. | Con 10.000 task e 2.000 note confrontare gli ID ordinati, il tempo del filtro e i blocchi del thread principale. Misurare il costo di preparare e trasferire i dati. |
| 6 · Sincronizzazione | Iniziare dalle decisioni sui conflitti di spazio in `SpaceMerge`. Condividere solo funzioni deterministiche su dati di prova. | Riprodurre modifiche concorrenti, cancellazioni, riconnessione, ripetizione dello stesso evento e versioni miste dei client. Richiedere convergenza, nessuna perdita e nessun duplicato. Rete, code e transazioni restano nei client. |

**iOS in parallelo.** Dopo la fase 1, con macOS e Xcode, configurare il target per simulatore e verificare gli stessi casi su Kotlin/Native. Provare subito date, regex, accenti e indici UTF-16. Valutare il target per dispositivo dopo il primo percorso completo da bozza a task. I risultati JVM e JS non coprono iOS.

## Come rendere reversibile ogni passaggio

1. Scrivere casi con input, orologio, impostazioni e risultato atteso. Separare il comportamento osservato dalle modifiche intenzionali. Allineare il contratto prima di eliminare una delle vecchie implementazioni.
2. Estrarre una funzione pura. Per il completamento riceve la task, i figli pertinenti e il giorno corrente. Restituisce le modifiche previste. Il repository le applica in un'unica transazione, conservando i dati necessari all'annullamento. Nessun accesso a Room, SQLite, DOM o rete nel core.
3. Collegare Android e web con adattatori piccoli. Tenere un'interfaccia per operazione o dominio, ad esempio lettura di Add e completamento. Risolvere la scelta del core una volta per azione. Durante una comparazione entrambi calcolano in memoria, solo quello attivo può produrre il risultato da salvare. Niente scritture, notifiche o chiamate AI doppie.
4. Su errore prima della scrittura mantenere la bozza e tornare al percorso stabile. Dopo una scrittura dall'esito incerto verificare prima lo stato nel repository. Non ripetere automaticamente la mutazione con il secondo core.
5. Distribuire l'esportazione web con revisione sorgente, impronta del contenuto e casi corrispondenti. In CI verificarla con una build riproducibile, eseguire le prove comuni e aprire una PR di aggiornamento web. Nessuna dipendenza obbligatoria da cartelle sorelle nella build ordinaria.
6. Dopo un ciclo di rilascio senza divergenze inspiegate, valutare la rimozione della vecchia implementazione per quel dominio. Per confronti futuri usare due versioni del core caricate a richiesta. Conservare i casi di regressione e l'ultima versione verificata per il ripristino.

## Prestazioni e criteri di passaggio

Misure locali del 17 dicembre con la frase lunga di Add. Il confronto manuale ha dato 0,054 ms in TypeScript e 0,198 ms in Kotlin/JS. Il pulsante chiama direttamente ogni parser e `toTask` per al massimo 100 iterazioni o circa 8 ms per motore. I 41 giri Kotlin sono la conseguenza di questo limite. Download, salvataggio e aggiornamento della pagina sono esclusi.

| Misura sulla stessa frase, ms | TypeScript | Kotlin/JS | Differenza |
|---|---:|---:|---:|
| Parser e conversione a caldo, Chromium | 0,0120 | 0,0192 | +0,0072 |
| Parser e conversione a caldo, Firefox | 0,024 | 0,028 | +0,004 |
| Aggiornamento del campo Svelte per carattere, Chromium | 0,3179 | 0,3304 | +0,0125 |
| Stesso campo con CPU rallentata 4× | 1,246 | 1,346 | +0,100 |

Per il parser isolato sono state usate 25 serie di 250 letture dopo 5 serie di riscaldamento, con ordine alternato. Il tempo include le conversioni dell'adattatore Kotlin/JS per Svelte. Per il campo sono state usate le build di produzione, con 18 passaggi dopo 3 di riscaldamento, alternando l'ordine delle tre configurazioni. Il web originale ha misurato 0,326 ms e 1,262 ms rispettivamente. Le cifre sono mediane dei tempi medi per serie. La prova del campo usa eventi sintetici, aggiornamento Svelte e calcolo del layout. Esclude la visualizzazione del fotogramma, la tastiera fisica e il primo caricamento. I due tipi di misura hanno carichi diversi.

Una prova separata ha coperto sette combinazioni di testo e luoghi salvati, con 4 serie di riscaldamento e 16 serie da 300 letture a ordine alternato per combinazione. In Chromium la mediana di Kotlin/JS era più alta in tutti e sette i casi. In Firefox era più alta in due, uguale in tre e più bassa in due. Su intervalli così brevi incide anche la risoluzione del timer. I dati descrivono queste implementazioni nei browser provati.

**Criteri proposti per ogni dominio**

- Bloccare il passaggio se si perdono dati, cambia un risultato senza una decisione esplicita, si duplica un effetto o si rompe il percorso offline. Non cambiare schema Room, protocollo di sincronizzazione o formati dei backup come effetto collaterale.
- Rispettare il limite web di 200 KiB gzip di JS iniziale. La build sperimentale misura 197,9 KiB, con circa 30 kB gzip di Kotlin a richiesta. Misurare anche il primo uso a freddo e il totale scaricato. Prima di attivare Kotlin per impostazione predefinita, dimostrare che Add resta disponibile offline dal primo avvio della PWA installata.
- Ripetere le prove con ordine alternato, stessa macchina e stessi dati. Registrare mediana, 95° percentile delle interazioni reali, memoria e blocchi lunghi. Indagare una regressione ripetibile superiore al 10% nel percorso completo. Per Add usare come ulteriore segnale un aumento di oltre 0,2 ms per carattere in condizioni normali. Questi due valori sono proposte da tarare.
- Applicare gli obiettivi web esistenti per lista pronta da cache sotto 1 secondo, filtro sotto 100 ms e intervalli fra frame durante la scrittura entro 50 ms. Se la versione attuale supera una soglia, registrare il dato e isolare la causa prima di promuovere il nuovo core. Su liste grandi passare solo i campi necessari e confrontare elaborazione in blocco e worker.
- Prima della promozione provare l'app su `Pixel_10`, con screenshot e controllo crash. Per la fase 1 è stato usato un AVD temporaneo con il profilo ufficiale Pixel 10. Le prove automatiche JVM e browser non coprono questa verifica.

## Prossimo incremento consigliato

Valutare la fase 4 a partire dai riferimenti alle task dentro le note e dal testo delle checklist. Confrontare ID, ordine e testo dopo spunta, spostamento, annullamento e riapertura, includendo emoji e note da 150 KB. Mantenere editor e rendering nei client.
