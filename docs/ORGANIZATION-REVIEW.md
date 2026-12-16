# Analisi dell'organizzazione di Pallino

Scritta da un altro agente (Codex) il 16 dicembre 2026 e conservata qui così com'è, da discutere. Partiva da questa
richiesta: prendere tutto l'aspetto dell'organizzazione degli elementi di Pallino, cioè la ricetta con cui gli utenti
fanno le cose (incluse le parti non ancora implementate che si trovano nei docs, come `docs/PROJECTS-PLAN.md`), e
trovarne punti di forza e di debolezza. L'attacco doveva essere costruttivo, e dire se l'organizzazione è già ottimale
o se si può fare meglio, e perché.

Le affermazioni qui sotto non sono ancora state verificate.

---

Secondo me Pallino ha una buona architettura organizzativa, ma non è ancora ottimale. Il piano dei progetti piccoli va
nella direzione giusta. Quello che metterei maggiormente in discussione è il modo in cui l'utente passa da un tipo di
elemento all'altro durante la vita di un'attività.

Ho recuperato anche il
[PROJECTS-PLAN.md su GitHub](https://github.com/GabrieleGroppo/pallino/blob/fede310bbd503f47b02a1a5cb968f79940f1d4bf/docs/PROJECTS-PLAN.md),
verificato il codice di Pallino 0.28.0 e provato alcuni scenari usando la logica dell'app e i dati demo.

Ho preparato un'analisi più approfondita, comprese le risposte alle sette domande aperte e tre prove da fare con gli
altri utenti. *Leggi l'analisi completa dell'organizzazione di Pallino* (il link non era nel testo incollato).

## 1. La ricetta che insegnerei agli utenti

Secondo me ogni elemento dovrebbe rispondere a una domanda precisa.

| Elemento | Domanda | Esempio |
|---|---|---|
| Spazio | In quale ambito della mia vita? | Rotaract |
| Progetto | Quale risultato voglio raggiungere? | Service Natale 2026 |
| Tag | Di cosa parla? | `#service` |
| Task | Quale azione devo compiere? | Prenotare la sala |
| Subtask | Quali passaggi servono per completarla? | Verificare disponibilità |
| Nota | Cosa devo sapere o ricordare? | Verbale della riunione |
| Checklist | Cosa devo controllare mentre consulto questa nota? | Materiale da portare |
| Bookmark | Quale risorsa voglio conservare? | Sito del fornitore |
| Habit | Quale comportamento voglio ripetere? | Controllare il saldo mensile |

Questa struttura mi convince. Aggiungerei però una regola fondamentale.

**Un progetto dovrebbe contenere ciò che ha senso archiviare insieme.**

È un criterio molto più pratico della dimensione del progetto. Una tesi può durare un anno ed essere un ottimo
progetto. Un'attività che richiede tre telefonate può tranquillamente restare una task con subtask.

## 2. Cosa funziona particolarmente bene

- **Gli spazi.** Sono una delle caratteristiche più riconoscibili di Pallino. Colori, pallini, navigazione e priorità
  permettono di separare ambiti della vita mantenendo una visione complessiva.
- **Add.** Poter organizzare qualcosa mentre la si scrive evita una seconda fase obbligatoria di catalogazione.
- **La distinzione tra giorno pianificato e scadenza.** È fondamentale per pianificare realisticamente.
- **Le task dentro le note.** Questa secondo me è una delle funzionalità con maggiore potenziale dell'intera
  applicazione.
- **I progetti facoltativi.** Posso ricordarmi di chiamare il dentista senza costruire un'organizzazione attorno a
  quella telefonata.
- **Focus, Tasks e Timeline.** Rispondono a tre esigenze diverse e sensate. Decidere cosa fare, controllare il lavoro e
  trovargli tempo.

Terrei anche il limite di profondità attuale. Non vedo ancora una ragione sufficiente per introdurre sottoprogetti,
cartelle annidate o regole avanzate.

## 3. Dove attaccherei Pallino oggi

### 🔴 Inbox ha due significati diversi

Questo è un problema concreto già presente.

| Dove | Cosa significa Inbox |
|---|---|
| Menu laterale | Elementi senza progetto |
| Lista Tasks | Task senza giorno pianificato |

Se scrivo `Prenotare sala &ServiceNatale`, posso trovarmi la task nella sezione Inbox di Tasks pur non trovandola nella
Inbox dello spazio.

Rinominerei le due cose in **No project** e **Unscheduled**.

C'è poi un problema più importante. Ho provato la task `Versare acconto entro oggi` in uno scenario isolato.

| Vista | Risultato attuale |
|---|---|
| Tasks → Today | Presente |
| Focus | Do now |
| Timeline | Anytime |
| Review today | Assente |
| Riepilogo serale | Nothing left for today |

L'app può quindi rassicurarmi che ho finito la giornata mentre ho ancora un pagamento in scadenza.

Questo lo correggerei prima di ampliare il modello organizzativo.

### 🔴 Le note possono generare lavoro duplicato

Nella demo ufficiale esiste già un esempio interessante.

*Choose the vegetarian main* compare come subtask e come casella da spuntare in due note differenti. Eseguendo
l'estrazione con le regole locali, entrambe le note propongono nuovamente quell'impegno.

Oggi convivono tre meccanismi.

- Checklist Markdown.
- Estrazione delle task.
- Blocchi collegati alle task reali.

Il terzo è particolarmente potente. Lo renderei il punto di arrivo naturale anche dell'estrazione, proponendo di
collegare una task esistente quando viene riconosciuta.

L'obiettivo sarebbe **un solo impegno, visibile e completabile da più posti**.

### 🔴 Search restituisce meno informazioni di quelle che organizzi

Ho provato il progetto *Charity dinner* della demo.

| Percorso | Task trovate | Note trovate |
|---|---|---|
| Progetto nel menu | 5 | 3 |
| Ricerca `&CharityDinner` | 0 | 0 |
| Ricerca `Charity dinner` | 1 | 1 |
| Ricerca `#dinner` | 4 | 3 |

Search oggi cerca nel testo e nei tag, senza utilizzare direttamente il nome del progetto.

Ho trovato anche un'incongruenza nel piano GitHub. Il filtro per tag di Tasks viene dato per esistente, ma su `dev`
`TaskFilters.kt` non lo contiene.

Fare in modo che la ricerca comprenda la stessa organizzazione utilizzata da Add è, secondo me, essenziale.

## 4. Il punto debole più importante del nuovo piano

### Trasformare una task in progetto può far perdere la sua importanza

Consideriamo il tuo esempio.

```
Service Natale !! entro oggi
 ├ Prenotare sala
 └ Chiamare relatore
```

Oggi Focus trasferisce alle subtask parte dell'importanza della task madre.

Ho simulato cosa succederebbe convertendole in task indipendenti di un progetto, mantenendo la logica attuale di Focus.

| Attività | Prima | Dopo la conversione simulata |
|---|---|---|
| Chiamare relatore | Do now · 75 | Later · 0 |
| Chapters 6–7, dalla demo | Do now · 75 | Up next · 45 |
| Past papers, dalla demo | Do now · 75 | Do now · 55 |

La conversione prevista elimina la task madre. Con essa rischiano di sparire la scadenza complessiva, il responsabile,
i promemoria e il significato della sua priorità.

**Un progetto deve poter conservare il risultato da raggiungere.**

Proporrei di mantenere la task madre come consegna finale quando contiene informazioni operative importanti, oppure
consentire una data obiettivo del progetto.

Eviterei di copiare indiscriminatamente quella scadenza su tutte le task.

## 5. Al progetto manca ancora la sua vera pagina

Questa è probabilmente la modifica di prodotto che farei con più convinzione.

Oggi il progetto è principalmente un filtro. Nel piano acquista configurazioni, ma manca ancora una rappresentazione
immediata dello stato del lavoro.

Immaginerei qualcosa del genere.

```
🔴 Rotaract

Service Natale 2026                  #service
20 dicembre · Mancano 4 giorni

─────────────────────────────────────

Prossima azione
○ Confermare la sala entro domani

Da fare                 3
In attesa di altri      2
Completate              8

─────────────────────────────────────

In attesa
○ Preventivo catering           Luca
○ Conferma relatore            Marta

Materiali
📌 Verbale organizzativo
   Preventivo sala
   2 bookmark

─────────────────────────────────────

Archivia progetto       Ripeti…
```

Gran parte delle informazioni necessarie esiste già.

Il valore aggiunto sarebbe poter aprire un progetto dopo una settimana e capire immediatamente cosa manca.

Soprattutto, avere zero task personali non significa che il progetto sia terminato. Potrebbe essere tutto nelle mani
di Luca e Marta.

## 6. Come migliorerei le cinque funzioni previste

| Funzione | Valutazione | Cosa cambierei |
|---|---|---|
| Archivio | Ottima priorità | Eviterei la riapertura automatica tramite `&nome`, soprattutto negli spazi condivisi. |
| Ripeti progetto | Molto promettente | Permetterei di scegliere anche la data dell'evento finale come riferimento. |
| Tag sui progetti | Necessari per il nuovo modello | Permetterei di visualizzare i progetti raggruppati per tag, oltre alle singole task. |
| Scheda e default | Potenzialmente distintivi | Anticiperei la scheda informativa. Manterrei facoltative le configurazioni avanzate. |
| Condivisione per progetto | Da validare | Studierei prima come cambiano realmente i membri dei gruppi. |

### Ripeti progetto merita un'attenzione particolare

Se organizzo un evento annuale, generalmente conosco già la data dell'evento successivo.

Potrei sapere che il Service Natale 2027 sarà il 18 dicembre, senza ricordare quando iniziai a organizzare quello
precedente.

Vorrei scegliere quella data e ottenere automaticamente il calendario delle attività precedenti e successive.

Questo renderebbe Ripeti progetto molto utile anche per esami, viaggi, conferenze e consegne universitarie.

Un'altra considerazione riguarda i default. Ho provato l'esempio del piano con il parser attuale.

- `!! @me ~1h by 20 december` lascia la scadenza vuota.
- `!! @me ~1h by 20/12` riconosce correttamente la scadenza.

Serve quindi anche una validazione dei default che evidenzi le parti non interpretate.

## 7. Il problema organizzativo che il piano trascura

Immagina un verbale del direttivo Rotaract.

```
Riunione del 16 dicembre

Service Natale
- Prenotare sala

Banco alimentare
- Contattare supermercato

Assemblea
- Preparare ordine del giorno
```

A quale progetto appartiene questa nota?

È un caso molto comune e mette in difficoltà una struttura rigidamente basata sui progetti.

Io terrei il verbale nello spazio Rotaract, eventualmente con `#direttivo`, e permetterei di distribuire le tre task
nei rispettivi progetti durante l'estrazione, mantenendo i collegamenti al verbale.

Lo stesso vale per fornitori, sponsor, regolamenti, appunti universitari e materiale permanente.

**La conoscenza spesso sopravvive al progetto che l'ha generata.**

Per questo eviterei anche di spostare automaticamente tutte le note collegate quando si usa *Trasforma in progetto*.

## 8. La mia priorità di intervento

Manterrei l'ordine generale concordato nel piano, affiancandogli alcuni interventi.

| Priorità | Intervento |
|---|---|
| P0 | Coerenza tra Inbox, scadenze, Review e riepiloghi |
| P0 | Controllo della visibilità dei contenuti quando cambiano destinazione, anche tramite AI |
| P1 | Archivio dei progetti e pagina riepilogativa minima |
| P1 | Ricerca per progetto e filtro tag in Tasks |
| P2 | Ripeti progetto con data di riferimento selezionabile |
| P2 | Trasformazione senza perdita degli impegni della task madre |
| P2 | Collegamento delle task esistenti durante Extract |
| P3 | Default, brief e contesto AI |
| Da validare | Migrazione completa alla condivisione per progetto |

## Il mio giudizio finale

La cosa più interessante di Pallino è che può accompagnare l'intero percorso di un'idea.

```
Appunto
   ↓
Impegno
   ↓
Progetto
   ↓
Organizzazione del lavoro
   ↓
Esecuzione
   ↓
Archivio
   ↓
Riutilizzo dell'esperienza
```

Hai già costruito buona parte di questo percorso. Le debolezze principali si trovano nei passaggi tra una fase e la
successiva.

Io investirei soprattutto nella continuità dell'organizzazione. Una persona dovrebbe poter partire scrivendo qualcosa
velocemente, strutturarlo quando diventa necessario, portarlo a termine e recuperarlo mesi dopo, senza doverlo
ricatalogare e senza perdere informazioni.

È qui che secondo me Pallino può diventare particolarmente convincente.

*La valutazione si basa sul codice, sulla documentazione, sulle schermate disponibili e su prove JVM con dati demo. La
conversione in progetto è stata simulata perché ancora da implementare. Non ho effettuato modifiche al repository, test
sull'emulatore o interviste agli utenti.*
