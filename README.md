# pallino

A good looking task app.

## Prototipo Android (Kotlin + Jetpack Compose)

Prototipo nativo del design "Task app – Capture & Tasks". Nessun backend: i dati sono salvati
in un database SQLite locale sul telefono e restano anche chiudendo l'app.

### Cosa funziona

**Capture**
- Campo task con riconoscimento del linguaggio naturale (in inglese, come nel design):
  `tomorrow 5pm`, `by friday`, `p1`…`p4`, `#tag`, `@nome`, `at luogo`.
  I chip sotto il campo e i tile si accendono man mano che scrivi.
- Pulsante unico: con testo diventa invio e salva il task nella lista Tasks.
- **Date** e **Priority** aprono un menu: Today / Tomorrow / This weekend / Next week /
  Pick a date… (calendario), orari rapidi, P1–P4, e la rimozione. Il testo della task si aggiorna.
- Doppio tap per passare da task a nota; anche i pulsanti Task / Note.
- Swipe verticale per cambiare spazio (University / Personal / Rotaract), il colore cambia.
- Swipe verso destra (o tap sulla barra di ricerca) per aprire Search.
- Note in Markdown, scritte direttamente: `# titolo`, `- elenco`, `1. elenco`, `- [ ] to-do`, `> citazione`,
  `**grassetto**`, `_corsivo_`, `==evidenziato==`, e `#tag` ovunque nel testo (filtrabili in Notes). Con Invio su un elemento di lista non vuoto
  la riga successiva riparte con lo stesso prefisso; su un elemento vuoto la lista si chiude.
  L'unico controllo è **Preview** (to-do spuntabili).
- Barra sopra la tastiera per i task, in due varianti (A: riga scorrevole, B: tile in alto +
  suggerimenti). Si cambia dal pulsante **G** → Prototype settings.

**Riunione** (richiede Pallino Cloud, simulato): il telefono fa solo la trascrizione (Whisper, simulata);
a fine riunione il testo va all'AI remota che, in modo asincrono, estrae task e verbale (il verbale
non ripete le task: stanno nella loro sezione). Quando sono
pronti compare una scheda in **Focus** per rivederli e salvarli: il verbale diventa una nota e le
task vengono attaccate a quella nota. Con il cloud spento (Profilo) l'app è solo offline e il
pulsante Meeting sparisce.

**Focus** (stella): le task aperte raggruppate per importanza in *Do now*, *Up next* e *Later*,
ognuna con il motivo della scelta (priorità, scadenza, data, assegnatario). Nel prototipo la
"scelta dell'AI" è un punteggio a regole. **Review today** passa le task di oggi una alla volta,
in ordine di priorità, stile Tinder: swipe a destra = fatta, a sinistra = scarta, in su = domani
(o i tre pulsanti), con Annulla per l'ultima scelta.

**Subtask** (due livelli: task e subtask, una subtask non ha subtask): nella lista Tasks stanno rientrate
sotto il genitore, che mostra "2/3" e si può chiudere. Nella pagina della task: il genitore in alto, la
sezione *Subtasks* con *Add subtask* (capisce "tomorrow p1") e l'avviso quando sono tutte fatte. Ereditano
i tag; spazio e progetto partono da quelli del genitore. Alberi più profondi delle versioni precedenti
vengono appiattiti sotto la task principale. Completare un genitore con subtask aperte chiede se completarle
tutte; eliminarlo chiede se eliminarle o tenerle un livello sopra. Focus propone le subtask al posto
del genitore, con un'importanza vicina alla sua. Le to-do delle note non diventano subtask.

**Note ↔ task** (collegamento a senso unico): ogni nota ha un UUID e una task può appartenere a una
nota. Dalla pagina della task: *Attach to a note* (elenco delle note dello spazio), *Change*, *Remove*.
Dalla nota: **Extract tasks** propone le task dalle to-do aperte e dalle righe con una data o una
priorità ("call Luca tomorrow p1"), da scegliere prima di crearle; il pulsante **N tasks** apre Tasks
filtrata su quella nota. Le to-do della nota restano testo: non si sincronizzano con le task.

**Note simili e unione**: nella pagina della nota, *Similar notes* elenca le note dello stesso spazio
che si somigliano (coseno tra vettori di parole + tag in comune: un sostituto offline degli
embedding). *Open* la apre, *Merge* chiede quale tenere, mostra l'anteprima e unisce: le righe già
presenti non si ripetono, i tag si sommano, le task della nota assorbita passano a quella tenuta.

**Modifica delle task**: dalla pagina della task, *Edit* apre il modulo con titolo, descrizione,
spazio, data, ora, scadenza, priorità, assegnatario, tag e luogo.

**Tag delle note**: `#tag` scritti nel testo vengono spostati, al salvataggio, nella sezione *Tags*
sotto la nota.

**Export Markdown**: dalla nota (condividi o salva `.md`) e "Export all notes" (zip) dal Profilo:

```
---
Title: Charity dinner – menu
Tags: dinner
Tasks: Finalize charity dinner menu
---

- [x] Taste the starters with the caterer
- [ ] Choose the vegetarian main
```

**Notes**: griglia delle note per spazio, fissate in cima. Il dettaglio permette di spuntare i to-do,
modificare (Edit ↔ Preview), fissare ed eliminare.

**Spazi**: dal Profilo si toccano per aprirne le impostazioni, o si crea un *New space*. Per ogni spazio:
nome, colore (8 palette), **prompt** e progetti. Uno spazio vuoto si può eliminare.

**Prompt dello spazio**: si scrive cosa conta e cosa può aspettare ("The thesis comes first. Reading
groups can wait."). La schermata mostra cosa ha capito Pallino (parole "first" e "can wait") e le prime
task di Focus per quello spazio. Focus alza le task che parlano di ciò che conta (titolo, descrizione, tag,
progetto) e abbassa quelle che possono aspettare, spiegando il motivo. Nel prototipo è un confronto di
parole sul telefono (inglese e italiano); con Pallino Cloud il prompt andrà all'AI così com'è.

**Add**: sotto il campo ci sono i tile Date, Priority, Project (se lo spazio ha progetti) e
**Preview**, che mostra la task come verrà salvata (titolo pulito, data, scadenza, priorità, progetto,
tag, assegnatario, luogo; si tocca per tornare a scrivere), come il Preview delle note. Nel Profilo si
possono spegnere i tile delle task e quelli delle note, separatamente.

**Progetti**: dentro uno spazio, senza sottoprogetti. Task e note ne hanno al più uno: si sceglie
nell'editor della task, nella pagina della nota e su Add (tile *Project*, solo se lo spazio ha
progetti). Tasks e Notes hanno il filtro per progetto quando è scelto uno spazio. Spostare una task o una
nota in un altro spazio toglie il progetto; eliminare un progetto lascia task e note nello spazio.
L'export Markdown aggiunge la riga `Project:`, che l'import rilegge.

**Benvenuto**: al primo avvio (o dopo *Erase all data*), se nel database non c'è un utente, l'app chiede
nome e cognome e se partire con i dati d'esempio; da lì si può anche ripristinare un backup.

**Profilo** (pulsante con le iniziali): nome e cognome modificabili, numeri di task e note, riepilogo per
spazio, interruttori per nascondere i tile di task e note, scelta della barra A/B e **Reset demo data** per rimettere i dati d'esempio prima di una demo.
Sezione **Data**:
- *Export all notes*: zip di file Markdown;
- *Export backup*: un `.json` con tutte le task (subtask e link alle note compresi), le note, gli spazi con i loro prompt, i progetti e le preferenze;
- *Import*: un backup `.json` sostituisce tutto (dopo conferma); un `.md` o uno zip di note vengono aggiunti allo spazio corrente;
- *Erase all data*: cancella task, note e preferenze e riporta alla schermata di benvenuto.

Tutte le preferenze (utente, spazio, cloud, tile, barra, opzioni del meeting) sono salvate nel database.

**Voce (simulata)**: tieni premuto il microfono e rilascia, oppure scorri in su per
bloccarlo, o tocca una volta per la modalità mani libere. Viene inserita una frase di esempio.

**Search**: ricerca testuale su task e note (tocca una nota per aprirla), filtri Tutti/Task/Note e per spazio,
domande tipo "What's due this week?", "Rotaract tasks assigned to me".
Swipe a sinistra o il tasto indietro per tornare.

**Tasks**: elenco raggruppato per giorno, filtro per spazio, task spuntabili,
foglio Filtri (priorità, "Assigned to me", "Hide completed").

**Non implementato**: impostazioni spazio, account e sync, riconoscimento vocale e AI reali.
Quello che manca è in [docs/BACKLOG.md](docs/BACKLOG.md).

### Compilare l'APK

Serve JDK 17+ e l'Android SDK (API 35).

```bash
./gradlew testDebugUnitTest   # test: parser e database (Robolectric)
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Oppure, fai push del repository su GitHub: il workflow `.github/workflows/build-apk.yml`
compila l'APK e lo pubblica come artifact `pallino-prototype-apk` della run.

### Anteprime

Rese con Compose Desktop, quindi il font differisce leggermente da quello di Android.

| Nota | Preview | Riunione |
|---|---|---|
| ![](docs/preview/1_note_writing.png) | ![](docs/preview/2_note_preview.png) | ![](docs/preview/3_meeting_mode.png) |
| **Riunione in corso** | **Riepilogo** | **Notes** |
| ![](docs/preview/4_meeting_live.png) | ![](docs/preview/5_meeting_recap.png) | ![](docs/preview/6_notes.png) |
| **Focus** | **Review today** | **Profilo** |
| ![](docs/preview/8_focus.png) | ![](docs/preview/9_review.png) | ![](docs/preview/10_profile.png) |
