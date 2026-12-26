# Prestazioni: piano di lavoro punto per punto

Analisi del 2026-11-10 su `main` al commit `3cd775e`. Questo documento è scritto per essere eseguito **un punto alla
volta, nell'ordine in cui sono scritti**: prima i punti bloccanti, poi gli altri. Ogni punto dice dove mettere le
mani, cosa fare, cosa non fare, come provarlo e quando è finito, senza bisogno di leggere gli altri.

## Come usare questo documento

1. Prendi il primo punto con stato `[ ]` nell'indice. Leggi solo quel punto e i file che nomina.
2. Prima di toccare classi Kotlin leggi `AGENTS.md` e `.claude/skills/architecture/SKILL.md` con il riferimento che
   serve (`references/screen.md` per ViewModel e schermate, `references/room.md` per entità, DAO e migrazioni,
   `references/repository.md` per i contratti).
3. Fai solo ciò che il punto chiede. Se trovi altro da sistemare, aggiungilo al punto 14, non farlo ora.
4. Verifica: i test del punto, poi `scripts/check.sh` (test e lint). Se il punto cambia comportamento o interfaccia,
   prova il flusso sul Pixel 10 (AVD `Pixel_10`) con la skill `test-devices`, come chiede `AGENTS.md`.
5. Un commit per punto, nello stile del repository: una frase in inglese che dice cosa cambia per chi usa l'app.
6. Segna il punto come fatto qui sotto (`[x]`) nello stesso commit e, se hai misurato dei tempi, scrivili nella
   tabella "Misure sul dispositivo".

**Bloccante** qui vuol dire una di due cose: finché il punto non è fatto l'app resta in difficoltà con una nota
pesante, oppure altri punti non possono partire. I punti non bloccanti sono miglioramenti indipendenti.

## Indice

| # | Punto | Bloccante | Dipende da | Sforzo | Stato |
|---|-------|-----------|------------|--------|-------|
| 1 | Nota di prova e misure di riferimento | Sì: serve a verificare tutti gli altri | — | Piccolo | [x] |
| 2 | Note simili calcolate una volta, fuori dal thread principale | Sì: blocca la pagina della nota a ogni tasto | 1 | Piccolo | [x] |
| 3 | Salvataggio con attesa, titolo e tag al commit | Sì: due letture del database per tasto | 1 | Piccolo | [x] |
| 4 | Parser senza cicli quadratici | Sì: Invio e tag lenti con molte formule | 1 | Piccolo | [x] |
| 5 | Calcoli dei ViewModel fuori dal thread principale, card senza parsing | Sì: blocca l'apertura di Notes | 1, 4 | Medio | [x] |
| 6 | Griglia lazy in Notes | Sì: tutte le card composte subito | 5 | Medio | [x] |
| 7 | Anteprima lazy e misuratore di formule condiviso | Sì: tutte le formule misurate all'apertura | 4 | Medio | [x] |
| 8 | Schema 8: anteprima salvata, intestazioni, lettura e scrittura mirate | Sì: sblocca immagini e sync delle note | 3, 5 | Grande | [x] |
| 9 | Letture più leggere: cestino, impostazioni, riparazioni, prima lettura condivisa | No | — | Medio | [x] |
| 10 | Avvio fuori dal thread principale | No | — | Piccolo | [x] |
| 11 | Chiave d'ordine sparsa al posto di `position` | No | 8 | Medio | [x] |
| 12 | Testo in `note_bodies` e chiavi esterne | No | 8, 11 | Medio | [x] (1 e 2; il 3 no, deciso dal proprietario) |
| 13 | R8, Baseline Profile, Macrobenchmark | No | 1 | Medio | [x] (misure di release da raccogliere: android/benchmark/BENCHMARK.md) |
| 14 | Riuso e code smells | No | — | Grande, a pezzi | [ ] (metà: vedi lo stato nel punto) |
| 15 | Immagini nelle note | No | 6, 7, 8 | Grande | [x] (fasi 1, 2 e parte della 3; il sync con la fase 4) |
| 16 | Contratto comune delle formule con la versione Svelte | No | — | Medio | [x] (metà Android) |

## Contesto in breve

Tre scelte fanno crescere i tempi con tutto il testo salvato invece che con ciò che è a schermo:

1. **Lo strato dati carica sempre tutto.** `RoomStore.read()` ed `edit()` (`data/local/RoomStore.kt`) costruiscono a
   ogni lettura e a ogni scrittura un `DataEditor` con task, note con il testo intero, space, progetti, luoghi,
   impostazioni e cestino decodificato: circa 55 query. Ogni `observe { }` parte con una lettura sua.
2. **Le liste non sono lazy.** La griglia di Notes e l'anteprima di una nota sono `Column.verticalScroll`: compongono
   tutto subito.
3. **Il lavoro pesante gira sul thread principale.** I `combine` dei ViewModel girano su `Dispatchers.Main`; il
   parsing gira dentro `remember` in composizione; le formule si misurano in modo sincrono.

Il motore delle formule (`io.github.huarangmeng:latex-renderer`) non è il colpevole principale e resta: va cambiato
il modo in cui è usato (punto 7).

### Misure di partenza (solo parser, JVM desktop)

Fatte con una copia di `logic/notes/Markdown*.kt` su note sintetiche. Sul telefono i tempi sono più alti:
`docs/MARKDOWN.md` riporta fino a 2,2 s sul Pixel_10 per una nota di 154 KB con stili annidati.

| Cosa | Nota normale 1 KB | Prosa 150 KB | Formule 150 KB (289 blocchi `$$`) | Formule 500 KB (955 blocchi) |
|------|-------------------|--------------|-----------------------------------|------------------------------|
| `parseBlocks` | 0,0 ms | 6,0 ms | 2,8 ms | 8,0 ms |
| `noteTags` (`proseOnly`, usato da `filterTags`) | 0,2 ms | 33,0 ms | 24,6 ms | 90,4 ms |
| `fencedLines` (`NoteStats`, Invio in `continueLists`) | 0,0 ms | 0,7 ms | 61,4 ms | 646,6 ms |
| `inlineSegments` su tutti i blocchi (anteprima) | 0,2 ms | 31,5 ms | 18,2 ms | 59,0 ms |
| `noteVector` (una volta) | 0,3 ms | 34,0 ms | 26,0 ms | 83,6 ms |

| Scenario | Tempo |
|----------|-------|
| Parsing per le card di 50 note normali | 1,5 ms |
| Parsing per le card di 50 note normali più una da 150 KB con formule | 24,2 ms |
| `similarNotes` com'è oggi: nota da 150 KB, 30 altre note nello space | 894,5 ms |
| Lo stesso con il vettore della nota calcolato una volta | 25,5 ms |

### Misure sul dispositivo

Da compilare al punto 1 e aggiornare dopo ogni punto bloccante. Build di release quando c'è (punto 13), altrimenti
debug dichiarato come tale.

| Dopo il punto | Build e dispositivo | Apertura di Notes | Apertura della nota in anteprima | Ritardo per tasto in modifica |
|---------------|---------------------|-------------------|----------------------------------|-------------------------------|
| 0 (partenza) | Debug `3cd775e`, emulatore Pixel_10a (Android 17) | circa 7 s (*) | circa 12 s (*), la pagina ferma | ANR "Pallino isn't responding", 9.990 frame saltati |
| 1–8, 9.4 | Debug, stesso emulatore, stessi dati migrati da Room 7 | 99° percentile dei frame 117–150 ms | nota a schermo in circa 1 s; 99° percentile 150–200 ms | 99° percentile 18–61 ms, nessun frame saltato |
| 13 (Macrobenchmark) | Release con R8 e Baseline Profile, emulatore Pixel_10a, mediane di 5 | avvio a freddo 615 ms (643 senza profilo); Notes: frame CPU P50 41 ms, P99 65 ms | — | frame CPU P50 152 ms, P99 252 ms (nota da 150 KB) |

(*) Tempi presi leggendo lo schermo con uiautomator, che da solo costa circa 2 s per lettura: grossolani. Le righe dopo il
punto 8 sono frame misurati con `dumpsys gfxinfo` e screenshot a intervalli. Su emulatore e in debug i calcoli sul testo
sono molto più lenti che sulla JVM: per la nota da 150 KB il titolo automatico costa circa 1,3 s, i tag scritti 0,3 s, le
note simili 7,8 s. Per questo, oltre a quanto chiedono i punti 2 e 3, la pagina di una nota lunga (sopra 8 KB) mostra la
nota subito e calcola titolo automatico, tag scritti e riga del titolo subito dopo, e cerca le note simili solo dopo che
la nota è a schermo (`NoteViewModel`).

---

# Punti bloccanti

## 1 · Nota di prova e misure di riferimento

- **Bloccante:** sì. Senza una nota pesante uguale per tutti non si può dire se un punto ha funzionato.
- **Dipende da:** niente. **Sblocca:** la verifica di tutti i punti.
- **File nuovi:** `android/app/src/test/java/me/pallino/logic/notes/HeavyNotes.kt`, `android/demo/pallino-heavy.json`.

**Cosa fare.**

1. In `HeavyNotes.kt` metti due generatori deterministici, usati dai test dei punti successivi:

   ```kotlin
   /** Appunti lunghi: titoli, to-do con stili e tag, voci con link, righe di testo. */
   fun heavyProse(kb: Int): String = buildString {
       var i = 0
       while (length < kb * 1024) {
           i++
           when {
               i % 40 == 0 -> append("## Sezione $i\n")
               i % 9 == 0 -> append("- [ ] controllare il punto $i con **attenzione** e *calma* #studio\n")
               i % 7 == 0 -> append("- voce dell'elenco numero $i, con un [link](https://example.org/p/$i) dentro\n")
               else -> append("Questa è la riga $i di una nota lunga, scritta come appunti di una lezione qualunque.\n")
           }
       }
   }

   /** Appunti di matematica: un blocco $$ ogni cinque righe, due formule in linea nelle altre. */
   fun heavyMath(kb: Int): String = buildString {
       var i = 0
       while (length < kb * 1024) {
           i++
           when {
               i % 40 == 0 -> append("## Teorema $i\n")
               i % 5 == 0 -> append("\$\$\n\\int_0^{\\infty} e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2} + \\sum_{k=1}^{n} a_k x^k\n\$\$\n")
               else -> append("Sia \$x_$i \\in \\mathbb{R}\$ tale che \$f(x_$i) = \\frac{a}{b}\$, allora vale la tesi per ogni caso.\n")
           }
       }
   }
   ```

2. Crea `android/demo/pallino-heavy.json`: un backup nel formato corrente (`data/Backup.kt`, stessa forma di
   `android/demo/pallino-demo.json`, senza impostazioni) con uno space "Prova", 30 note normali di circa 1 KB e due note
   pesanti nello stesso space: `heavyMath(150)` e `heavyProse(150)`. Generalo da un test, come fa `DemoFileTest` con
   `WRITE_DEMO=1` (`Backup.write`), e committa il file; lo stesso test lo rilegge con `Backup.read`.
3. Importa il file sull'emulatore (Profilo → Import) e compila la riga "0 (partenza)" della tabella "Misure sul
   dispositivo": apertura di Notes sullo space "Prova", apertura della nota di matematica, scrittura di dieci
   caratteri in fondo alla nota. Bastano tempi a occhio con cronometro o `adb logcat` dei frame saltati
   (`Choreographer: Skipped N frames`); gli strumenti veri arrivano al punto 13.

**Non fare.** Non aggiungere ancora test sui tempi: arrivano con i punti che sistemano ciascuna funzione.

**Fatto quando.**

- [ ] I due generatori esistono e sono usati almeno dal test del file demo.
- [ ] `android/demo/pallino-heavy.json` si importa su un'installazione pulita senza errori.
- [ ] La riga di partenza della tabella è compilata, con build e dispositivo.

## 2 · Note simili calcolate una volta, fuori dal thread principale

- **Bloccante:** sì. È il blocco più grosso nella pagina della nota: gira a ogni emissione dello stato, quindi a
  ogni tasto.
- **Dipende da:** 1. **Sblocca:** niente, ma rende misurabili i punti 3 e 7.
- **File:** `logic/Similarity.kt`, `ui/notes/NoteViewModel.kt`, `ui/notes/NotesScreen.kt` (menu e foglio di unione).

**Problema.** `NoteViewModel.uiState` chiama `similarNotes(note, all, limit = 50)` dentro il `combine`, sul thread
principale. `similarity(a, b)` chiama `noteVector(a)` per ogni candidata: il vettore della nota aperta, che passa
tutto il testo dal parser in linea, viene ricalcolato per ogni altra nota dello space. Nello stesso stato,
`templates = all.filter { it.id != id }` contiene tutte le note di tutti gli space (il filtro `isTemplate` è in
`NoteShortcuts`) e `pallino` è una copia del testo ricostruita a ogni emissione, usata solo dall'esportazione.

**Cosa fare.**

1. In `logic/Similarity.kt`, `similarNotes` calcola una volta il vettore e l'insieme dei tag di `note` e li riusa per
   tutte le candidate. Tieni `similarity(a, b)` com'è per chi la chiama già. La `Regex` dentro `words()` diventa una
   costante del file.
2. In `NoteViewModel` togli `similar` dal `combine` principale. Calcolala in un flusso suo: parti da
   `notes.observeNotes()`, tieni la nota aperta e le candidate dello stesso space, `distinctUntilChanged()`, poi
   `mapLatest { similarNotes(...) }` con `flowOn` sul dispatcher di calcolo. Entra nel `combine` come un'altra
   sorgente con valore iniziale `emptyList()`: lo stato esce subito e le note simili arrivano dopo.
3. Il dispatcher di calcolo è un parametro del costruttore (`Dispatchers.Default` in `factory`), come chiede
   `references/screen.md`; i test passano il loro.
4. `templates` contiene solo i template (`it.isTemplate && it.id != id`).
5. Togli `pallino` da `NoteUiState`: il ViewModel offre una funzione che lo costruisce quando si esporta
   (`NotesScreen.kt`, voce "Save as Pallino note").

**Non fare.** Non cambiare la formula della somiglianza né `SIMILAR_THRESHOLD`: i risultati devono restare gli
stessi.

**Test.** Un test in `android/app/src/test/.../logic` con `heavyMath(150)` più 30 note piccole nello stesso space:
`similarNotes` dà lo stesso elenco di prima e finisce in meno di 300 ms su JVM (oggi circa 900). I test esistenti di
`NoteViewModel` e dell'unione restano verdi.

**Fatto quando.**

- [ ] `noteVector` della nota aperta è calcolato una volta per chiamata di `similarNotes`.
- [ ] Nessun calcolo di somiglianza sul thread principale.
- [ ] `NoteUiState` non contiene più `pallino`, e `templates` contiene solo template.
- [ ] Sull'emulatore: menu "Merge…" e foglio di unione funzionano come prima sulla nota di prova.

## 3 · Salvataggio con attesa, titolo e tag al commit

- **Bloccante:** sì. Ogni tasto oggi carica l'intero database due volte e ricalcola titolo e tag dal testo intero.
- **Dipende da:** 1. **Sblocca:** il punto 8 (scrittura mirata).
- **File:** `ui/notes/NoteViewModel.kt`, `ui/notes/NotesScreen.kt` (`NoteDetailScreen`).

**Problema.** `onValueChange` chiama `save()`, che manda `NoteAction.Edited` a ogni carattere. Il ViewModel calcola
sul thread principale `autoTitle` (due `proseOnly` e un `parseBlocks` del testo intero, quando il titolo è lasciato
vuoto) e `writtenTags` (un altro `proseOnly`), poi `notes.update`: `RoomStore.edit` carica tutto in un `DataEditor`,
scrive la riga, e l'invalidazione fa rileggere tutto a `read()`. Ogni tasto lancia una coroutine sua, che parte da
`uiState.value.note`: con salvataggi lenti si accodano. In più il segnaposto del titolo chiama
`autoTitle(note.type, body.text)` nel `decorationBox`, in composizione.

**Cosa fare.**

1. `NoteAction.Edited` non salva: mette titolo e testo in una bozza tenuta dal ViewModel (un `MutableStateFlow`).
2. Un solo collettore salva la bozza dopo 300 ms senza tasti, come fa già `CaptureViewModel` con `DRAFT_PAUSE_MS`.
   Titolo automatico e tag si calcolano lì, sul dispatcher di calcolo, non sul thread principale.
3. La bozza si salva subito, senza attesa, in questi casi: `FinishedEditing`; prima di ogni altra azione che parte
   dalla nota (`TogglePin`, `Archive`, `ProjectPicked`, `TodoToggled`, `ClearDone`, `Delete`, `ExtractTasks`,
   `merge`, `saveAsTemplate`); in `onCleared`; quando l'activity va in `ON_STOP` (la schermata manda un'azione di
   scarico da un `LifecycleEventEffect`). Lo scarico gira in `appScope`, perché deve finire anche se la pagina si
   chiude.
4. Le azioni che modificano la nota partono dalla nota con la bozza applicata, non da `uiState.value.note`.
5. Il segnaposto del titolo viene dallo stato (un campo calcolato con la bozza, dopo l'attesa), non da una chiamata
   in composizione.

**Non fare.** Non cambiare cosa viene salvato: stesso titolo automatico, stessi tag, stesso `commit` alla fine. Non
tenere il testo solo in memoria oltre i casi elencati: chiudere l'app non deve perdere più di 300 ms di scrittura.

**Test.** `NoteViewModel` con un repository finto e tempo virtuale: dieci `Edited` in fila fanno una sola `update`;
`FinishedEditing` subito dopo un `Edited` salva prima di `commit`; `TogglePin` dopo un `Edited` non perde il testo;
`onCleared` scarica la bozza.

**Fatto quando.**

- [ ] Scrivendo dieci caratteri di seguito il repository riceve una sola `update`.
- [ ] Nessun `autoTitle` o `writtenTags` sul thread principale mentre si scrive.
- [ ] Sull'emulatore, sulla nota di prova: scrivere, uscire con Indietro, rientrare; scrivere e mandare l'app in
      background; scrivere e ruotare. Il testo c'è sempre tutto.

## 4 · Parser senza cicli quadratici

- **Bloccante:** sì. Con centinaia di formule o blocchi di codice, Invio e lettura dei tag costano centinaia di
  millisecondi.
- **Dipende da:** 1. **Sblocca:** 5 e 7.
- **File:** `logic/notes/MarkdownBlocks.kt`, `MarkdownRegions.kt`, `MarkdownTables.kt`.

**Problema e rimedio, funzione per funzione.**

| Funzione | Cosa fa oggi | Cosa deve fare |
|----------|--------------|----------------|
| `fencedLines` | `flatMap { it.open..minOf(it.close, text.count { c -> c == '\n' }) }`: riconta gli a capo di tutto il testo per ogni blocco | Divide il testo una volta e usa `lines.lastIndex` |
| `proseOnly` | `lines.indices.filter { i -> fences.any { i in it } \|\| … }`: per ogni riga scorre tutti i blocchi | Costruisce una volta l'insieme (o un `BooleanArray`) delle righe dentro i blocchi |
| `withoutMarkdownComments` | Lo stesso `fenced.any { i in it }` per ogni riga | Lo stesso insieme |
| `tableCells` | `formulas.any { i in it }` per ogni carattere della riga | Scorre gli intervalli ordinati con un indice |
| `fencesIn` | Compila una `Regex` nuova per la chiusura di ogni blocco | Confronta carattere e lunghezza a mano, o riusa la regex per (segno, lunghezza) |

**Non fare.** Non cambiare ciò che il parser riconosce: tutti i test `Markdown*Test` restano verdi senza modifiche.

**Test.** In `MarkdownGeneralTest`, accanto al test dei tempi che c'è già: su `heavyMath(500)` `fencedLines`,
`proseOnly` e `parseBlocks` finiscono ciascuna in meno di 300 ms su JVM (oggi `fencedLines` ne impiega circa 650).
Un test di uguaglianza: per `heavyMath(20)` e `heavyProse(20)` i risultati delle cinque funzioni sono identici a
quelli della versione di prima (calcolali una volta e fissali, o confronta con una copia locale della vecchia
implementazione dentro il test).

**Fatto quando.**

- [ ] Nessuna delle cinque funzioni ha un ciclo sui blocchi dentro un ciclo sulle righe o sui caratteri.
- [ ] I test dei tempi passano; i test del parser esistenti passano senza modifiche.

## 5 · Calcoli dei ViewModel fuori dal thread principale, card senza parsing

- **Bloccante:** sì. Aprire Notes oggi analizza sul thread principale il testo intero di ogni nota dello space, due
  volte.
- **Dipende da:** 1, 4. **Sblocca:** 6 e 8.
- **File:** `ui/notes/NotesViewModel.kt`, `ui/NoteViews.kt` (`NoteCard`, `NoteGrid`), `ui/search/SearchViewModel.kt` e
  `SearchScreen.kt` (usano `NoteGrid`), nuovo `logic/notes/NotePreviewSource.kt`, nuovo `ui/notes/NoteCardUi.kt`.

**Problema.** `NotesViewModel.state()` gira su `Dispatchers.Main` e chiama `filterTags()` (un `proseOnly` del testo
intero) per ogni nota in vista. Poi ogni `NoteCard` rifà in composizione `parseBlocks(n.body)` per tenerne 6 blocchi,
`noteReferences(n.body)`, di nuovo `filterTags()` e, per le liste, `NoteStats(n.body)`. `remember(n)` confronta
l'intera `Note`, testo compreso, a ogni ricomposizione.

**Cosa fare.**

1. `logic/notes/NotePreviewSource.kt`: una funzione pura `previewSource(body: String): String` che restituisce
   l'inizio del testo che basta a mostrare 6 blocchi, al massimo circa 2000 caratteri. Regole:
   - è un prefisso del testo tagliato a fine riga, così i numeri di riga restano quelli del testo;
   - se il taglio cade dentro un blocco di codice o una formula `$$`, aggiunge la riga che lo chiude;
   - aggiunge in fondo le righe di definizione dei link (`[id]: url`) che il prefisso usa e che stanno più avanti nel
     testo;
   - si ferma appena ha abbastanza blocchi: non legge tutto il testo.
2. `ui/notes/NoteCardUi.kt`: ciò che una card mostra, già pronto. Intestazione della nota (id, space, titolo, tipo,
   pin, archivio), i blocchi (al massimo 6, già filtrati come fa oggi `NoteCard`: niente righe di soli tag, niente
   riga del titolo), i riferimenti, i tag, l'avanzamento di una lista, l'anteprima di
   un bookmark. Una funzione sola costruisce una `NoteCardUi` da una `Note`, usando `previewSource`.
3. `NotesViewModel`: il `combine` costruisce le `NoteCardUi` e l'elenco dei tag; prima di `stateIn` c'è
   `flowOn(dispatcher di calcolo)`, con il dispatcher nel costruttore. Le card si riusano tra un'emissione e l'altra:
   una mappa per id che tiene la `Note` da cui la card è nata, e la ricalcola solo se la nota è cambiata. L'elenco
   dei tag viene dai tag delle card, non da un secondo `filterTags`.
4. `NoteCard` riceve una `NoteCardUi` e non chiama più il parser. `NoteGrid` non cerca lo space per ogni card
   scorrendo la lista: riceve una mappa.
5. `SearchViewModel` usa la stessa funzione per i risultati e ha lo stesso `flowOn`.
6. Lo stesso `flowOn` in `NoteViewModel` e `TasksViewModel` se il loro `combine` fa più che scegliere campi.

**Non fare.** Non cambiare ciò che la card mostra. I tag di una nota restano tutti quelli scritti nel testo
(`filterTags`), non solo i tre di `note.tags`: il conteggio completo dei to-do e i tag oltre il prefisso per ora si
leggono ancora dal testo intero, ma nel ViewModel e una volta sola; li toglie il punto 8.

**Test.** Proprietà di `previewSource`: per ogni nota dei test esistenti del parser e per `heavyMath(150)`, i primi 6
blocchi mostrati da una card calcolati da `previewSource(body)` sono uguali a quelli calcolati dal testo intero.
Casi dedicati: taglio dentro un blocco di codice, dentro `$$`, riferimento definito in fondo, nota più corta del
limite (torna il testo com'è). `NotesViewModelTest` con il dispatcher di prova.

**Fatto quando.**

- [ ] `NoteCard` non importa più `parseBlocks`, `noteReferences`, `filterTags`, `NoteStats`.
- [ ] `NotesViewModel` e `SearchViewModel` calcolano fuori dal thread principale.
- [ ] Sull'emulatore le card dello space "Prova" sono identiche a prima (confronto di screenshot).

## 6 · Griglia lazy in Notes

- **Bloccante:** sì. Tutte le card dello space vengono composte all'apertura e di nuovo a ogni ritorno da una nota.
- **Dipende da:** 5. **Sblocca:** 15.
- **File:** `ui/notes/NotesScreen.kt` (`NotesScreen`), `ui/NoteViews.kt` (`NoteGrid`), `ui/common/CollapsingHeader.kt`.

**Problema.** Il contenuto di Notes è `Column(Modifier.verticalScroll(...))` con dentro due `NoteGrid` (fissate e
altre); `NoteGrid` è due `Column` affiancate. `ScreenSwitch` è un `AnimatedContent`: tornando da una nota la
schermata si ricompone da zero e perde la posizione.

**Cosa fare.**

1. Una sola `LazyVerticalStaggeredGrid` a due colonne: voce "Pinned" a tutta larghezza, le card fissate, voce
   "Others", le altre card, il testo di lista vuota. `key = id della nota`, `contentType` diverso per titoli e card.
2. Lo stato della griglia (`LazyStaggeredGridState`) sopravvive al passaggio a un'altra schermata: tienilo dove vive
   il ViewModel di Notes, o con `rememberSaveable` a un livello che `ScreenSwitch` non butta.
3. L'intestazione che si ritira (`rememberCollapsingHeaderState`, `nestedScroll`) deve continuare a funzionare con
   la griglia.
4. `NoteGrid` resta com'è per Search, se i risultati sono pochi, oppure Search passa alla stessa griglia: decidi
   guardando quanti risultati può mostrare e scrivilo nel commit. **Deciso:** Search tiene `NoteGrid`. Le sue card non
   leggono più testo (punto 5) e la pagina è una colonna con task e note insieme: renderla lazy è un cambiamento della
   schermata intera, da fare quando i risultati non avranno più un limite pratico.

**Attenzione.** Oggi le card alternano le colonne per indice (`i % 2`); una griglia sfalsata mette ogni card nella
colonna più corta. L'ordine di lettura può cambiare leggermente: guardalo sull'emulatore e, se non convince, tieni
l'assegnazione per indice con due `LazyColumn` sincronizzate solo come ultima scelta. I test Compose di Notes
(`NotesSelectionScreenTest`, `NotesTestScreens`) cercano card che ora possono non essere composte: usa
`performScrollToNode` o liste corte.

**Fatto quando.**

- [ ] Con 200 note nello space, all'apertura si compongono solo le card a schermo più il margine della griglia.
- [ ] Tornando da una nota la griglia è dov'era.
- [ ] Selezione multipla, filtri, intestazione che si ritira e barra in basso funzionano come prima sull'emulatore.

## 7 · Anteprima lazy e misuratore di formule condiviso

- **Bloccante:** sì. Aprire in lettura una nota con molte formule le misura tutte prima del primo frame: 1–5 ms
  l'una secondo `docs/MARKDOWN.md`, quindi 0,3–1,5 s per 300 formule.
- **Dipende da:** 4. **Sblocca:** 15.
- **File:** `ui/notes/NotePreview.kt`, `ui/notes/NoteMath.kt`, `ui/notes/CalloutBlock.kt`; chi chiama `NotePreview`:
  `ui/notes/NotesScreen.kt` (pagina, bookmark, foglio di unione) e `ui/capture/CaptureScreen.kt`.

**Problema.** `NotePreview` è un `Column.verticalScroll` che compone tutti i blocchi. `parseBlocks(body)` gira in
composizione. `md(b.text)` (`markdownText`, le regex in linea) non è dentro un `remember`. `rememberFormulas` chiama
`rememberLatexMeasurer(config)` dentro ogni `NoteLine`, `MathBlock` e `CardFormula`: ognuno ha il suo parser e la sua
cache da 128 voci, e uscendo dalla pagina si perde tutto. I font KaTeX arrivano in modo asincrono alla prima
formula: quando arrivano il misuratore viene ricreato e le formule a schermo si misurano di nuovo.

**Cosa fare.**

1. Con `scrollable = true`, `NotePreview` è una `LazyColumn` sui blocchi, `key = b.line`, `contentType = b.kind`. Con `scrollable = false` (dentro un'altra lista) resta una `Column`.
2. Il parsing esce dalla composizione: per testi sopra una soglia (per esempio 8 KB) `produceState` su
   `Dispatchers.Default`, mostrando intanto i blocchi di prima o niente; sotto la soglia resta sincrono, così le
   note normali non lampeggiano e i test Compose esistenti restano sincroni.
3. In ogni blocco il testo in linea è ricordato: `remember(b.text, refs, openLink) { … }`.
4. Un solo misuratore per schermata: creato in alto (`NotePreview`, griglia di Notes) e passato con un
   `CompositionLocal` dichiarato in `NoteMath.kt`; `rememberFormulas` usa quello e ne crea uno suo solo se manca. La
   configurazione (colore, dimensione) continua a passare per chiamata: è già nella chiave di cache della libreria.
5. Verifica sull'API pubblica della libreria se i font KaTeX si possono caricare all'avvio o passare in
   `LatexConfig.fontFamilies`. Se sì, fallo; se no, scrivi qui sotto cosa hai trovato e lascia com'è.

**Trovato (2026-11-10).** La libreria carica i font KaTeX una volta per processo, in background, la prima volta che si
crea un misuratore (`rememberLatexMeasurer`); non c'è un'API pubblica per caricarli prima o per passarli in
`LatexConfig.fontFamilies` (il caricatore è `internal`). `StartFormulaFonts()` crea un misuratore alla radice dell'app,
così il caricamento parte all'avvio; quando i font arrivano il misuratore della schermata si rifà e si rimisurano solo le
formule a schermo, una volta.

**Non fare.** Non togliere le tre difese di `NoteMath.kt` (`formulaFits`, `runCatching`, limite di 8000 px). Non usare
il composable `Latex` della libreria: legge la formula in una coroutine sua, dove un errore non si vede. Solo
`NoteMath.kt` importa `com.hrm.latex`.

**Test.** `MarkdownPreviewTest` aggiornato per la lista lazy. Un test Compose: con `heavyMath(150)` in anteprima, le
formule misurate dopo il primo frame sono quelle dei blocchi composti, non tutte (conta le chiamate con un misuratore
finto passato dal `CompositionLocal`, o conta i nodi).

**Fatto quando.**

- [ ] All'apertura della nota di prova si compongono solo i blocchi a schermo.
- [ ] Spuntare un to-do non ricompone i blocchi che non sono cambiati.
- [ ] Una formula ripetuta su più righe si misura una volta per schermata.
- [ ] Sull'emulatore: scorrere tutta la nota di matematica, Modifica ↔ Anteprima, callout richiudibili, tabelle,
      link, copia da un blocco di codice.

## 8 · Schema 8: anteprima salvata, intestazioni, lettura e scrittura mirate

- **Bloccante:** sì. Finché la lista legge i testi, una nota pesante pesa sullo space; e immagini e sync delle note
  hanno bisogno di queste colonne.
- **Dipende da:** 3, 5. **Sblocca:** 11, 12, 15.
- **File:** `data/local/Entities.kt`, `PallinoDatabase.kt`, `DataDao.kt`, `Mappers.kt`, `RoomPersistence.kt`,
  `RoomStore.kt`, `data/notes/NoteRepository.kt`, `data/notes/local/RoomNoteRepository.kt`, `data/DataEditor.kt`
  (`fit`, `updateNote`), `ui/notes/NotesViewModel.kt`, `ui/notes/NoteViewModel.kt`, `logic/NoteFilters.kt`.

È grande: fallo in quattro commit, in quest'ordine. Leggi prima `references/room.md` e `references/repository.md`.

**8a · Colonne derivate.** Versione 8 con `AutoMigration(7, 8)` e test con `MigrationTestHelper`, come le altre.

| Colonna su `notes` | Tipo | Contenuto |
|--------------------|------|-----------|
| `preview` | `TEXT NOT NULL DEFAULT ''` | `previewSource(body)` del punto 5 |
| `preview_version` | `INTEGER NOT NULL DEFAULT 0` | Versione della regola di taglio; 0 = da calcolare |
| `todo_total`, `todo_done` | `INTEGER NOT NULL DEFAULT 0` | I conteggi di `NoteStats` |
| `updated_at` | `TEXT` | Istante ISO-8601 dell'ultima modifica al contenuto; null per le note di prima |

Più una tabella `note_filter_tags(note_id, position, tag)` con tutti i tag scritti nel testo: `note_tags` ne tiene al
massimo tre (`capTags`), mentre chip e filtri li mostrano tutti (`filterTags`).

I valori derivati si calcolano in `RoomPersistence.saveNotes`, solo per le righe cambiate: così valgono per ogni
strada che scrive note (editor, import, ripristino, cestino, importer legacy), come fa già `markChanged` per gli
space. Il confronto che decide quali righe sono cambiate non deve includere i derivati. `updated_at` cambia solo se
cambiano titolo, testo, tag, progetto, tipo, pin o archivio: non quando cambia soltanto `position`. Dopo la
migrazione, un lavoro in `appScope` su `Dispatchers.IO` calcola a blocchi le righe con `preview_version` vecchia.

Sono dati derivati: non entrano nel backup JSON, nei `.pallino`, nel cestino né nel sync.

**8b · Lettura mirata.** In `data/notes`: un modello `NoteHeader` (tutto ciò che c'è in `Note` tranne `body`, più
`preview`, i tag per i filtri, i conteggi e `updatedAt`) e, in `NoteRepository`:

```kotlin
fun observeNoteHeaders(): Flow<List<NoteHeader>>
fun observeNote(id: NoteId): Flow<Note?>
suspend fun getNote(id: NoteId): Note?
```

Implementate con query proprie nel DAO (un `SELECT` senza `body` per le intestazioni; una nota per id), non con
`RoomStore.observe`. I test di contratto del repository coprono le tre funzioni, compreso "ciò che si legge subito
dopo una scrittura la vede già".

**8c · Schermate.** `NotesViewModel` usa `observeNoteHeaders()` e costruisce le card da `preview`; `NoteContent`
filtra con i conteggi, non con `NoteStats(note.body)`. `NoteViewModel` usa `observeNote(id)` per la nota e le
intestazioni per template e candidate all'unione (le note simili leggono i testi solo quando servono). Dove oggi si
legge una nota con `observeNotes().first()` si usa `getNote(id)`.

**8d · Scrittura mirata.** Salvare il testo di una nota non carica più tutto: una transazione legge quella nota,
applica le stesse regole di `DataEditor.updateNote` e scrive la riga, i tag e i derivati. Le regole (`fit`,
`titleFollowingText`) vanno in una funzione pura condivisa tra `DataEditor` e la nuova strada: non copiarle.

**Non fare.** Nessun fallback distruttivo. `observeNotes()` resta per chi ha davvero bisogno dei testi (Search,
backup, Extract tasks): non toglierlo in questo punto. I file `.pallino` e i backup vecchi devono importarsi come
prima (`BackupTest`, `LegacyImporterTest`, `DemoFileTest`).

**Fatto quando.**

- [ ] Migrazione 7→8 provata; dopo l'aggiornamento le card sono identiche a prima.
- [x] Aprire Notes non esegue nessuna query che legge `notes.body`. Chiuso dopo il punto 9: spazi, progetti e
      impostazioni si osservano ancora con `RoomStore.observe`, ma `DataEditor` legge task e note solo quando servono
      (`NoteTextReadsTest` registra le query).
- [ ] Scrivere in una nota esegue una lettura e una scrittura di quella nota, non `RoomStore.edit`.
- [ ] Modificare la fine di una nota lunga non riscrive `preview`.
- [ ] Import, ripristino, cestino e importer legacy riempiono le colonne derivate.
- [ ] Sull'emulatore, sopra i dati esistenti: Notes, filtri per tag e per checklist, archivio, template, unione,
      eliminazione e ripristino dal cestino.
- [ ] `docs/MVVM.md` ha il resoconto del punto, come le fasi precedenti.

---

# Punti non bloccanti

## 9 · Letture più leggere

- **Bloccante:** no. **Dipende da:** niente. **Sforzo:** medio.
- **File:** `data/local/RoomStore.kt`, `RoomPersistence.kt`, `data/DataEditor.kt` (`init`, `loadSettings`).

Ogni `DataEditor` costruito paga cose che quasi nessuna operazione usa. Ciascuna voce è un commit a sé.

1. **Cestino.** `loadTrash()` decodifica `trash.data` (oggetti interi, testi compresi) a ogni lettura e scrittura.
   Caricalo solo quando un'operazione lo tocca: eliminazioni, ripristino, svuotamento, pagina del cestino.
   `purgeTrash` gira una volta all'avvio, non a ogni caricamento.
2. **Impostazioni.** `loadSettings` fa circa 40 `SELECT` di una chiave: usa una sola lettura della tabella
   (`allSettings()`).
3. **Riparazioni.** `setSpaces`, `peopleOfTasks`, `mergeSameNameProjects`, `flattenSubtasks` correggono dati vecchi
   ma girano a ogni caricamento, con ricerche lineari dentro cicli. Falle girare in `RoomStore.prepare()` e dopo
   import e ripristino, non in `init`.
4. **Prima lettura condivisa.** Ogni `observe { }` parte con una `read()` sua: una schermata che combina quattro
   osservazioni legge tutto quattro volte. Fai condividere la prima lettura a chi parte mentre quella in cache è
   ancora valida (un contatore delle invalidazioni dice se lo è). Deve restare vero ciò che dice il commento di
   `observe`: una lettura fatta subito dopo una scrittura la vede già (`RoomRepositoriesTest`).
5. **Letture puntuali.** Le 24 `observeX().first()` (in `ReminderAlarms`, `SyncProfile`, `ExtractNoteTasks`,
   `MainActivity`, vari ViewModel) diventano funzioni `suspend` dei repository.

**Fatto (11 novembre 2026).** Un commit per voce, la 4 con il punto 8.

- 9.1: `DataEditor.trash` si legge la prima volta che serve; ciò che ha più di 30 giorni resta fuori dalla lettura e si
  toglie dal database all'avvio (`RoomStore.prepare` → `DataEditor.startUp`) o al salvataggio successivo del cestino. Le
  proiezioni di `RoomStore.observe` girano sul dispatcher di I/O, perché possono leggere il cestino.
- 9.2: `loadSettings` legge la tabella una volta (`allSettings`), compreso il nome di prima della 0.9.
- 9.3: `DataEditor.repair` (space per ogni elemento, nomi unici, persone delle task, progetti con lo stesso nome,
  sotto-task di sotto-task) gira in `startUp`; import, sostituzione con un backup e ripristino dal cestino continuano a
  sistemare ciò che portano (il ripristino ora anche le sotto-task). Un caricamento prende i dati come sono salvati.
- 9.5: `getTasks`, `getTask`, `getNotes`, `getSpaces`, `getProjects`, `getSettings` su `RoomStore.get`. Restano
  osservazioni l'account e la data di oggi, che non leggono il database.
- In più, per chiudere ciò che il punto 8 lasciava aperto: con lo stesso meccanismo del cestino `DataEditor` legge task e
  note solo quando un'operazione o una proiezione li usa, ognuna in una transazione sua (`RoomPersistence`). Una lettura
  costa spazi, progetti, luoghi e impostazioni; Notes, le preferenze, rinominare uno space o aggiungere una persona non
  leggono più i testi, e un'operazione sulle task non legge le note.

Misura sulla JVM (Robolectric, database in memoria, i dati demo più le note di `android/demo/pallino-heavy.json`, media di 20):

| Operazione | `1a1c426` (punti 1–8, 9.4) | Dopo il punto 9 |
|------------|---------------------------|-----------------|
| Cambiare una preferenza e rileggere gli space | 23,3 ms | 8,6 ms |
| Spuntare una task | 10,7 ms | 6,5 ms |
| Una preferenza, poi space, progetti e preferenze di Notes | 9,5 ms | 7,1 ms |

Sul telefono, dove leggere e decodificare 300 KB di testo costa di più, la differenza è maggiore; misure di release con
il punto 13.

## 10 · Avvio fuori dal thread principale

- **Bloccante:** no. **Dipende da:** niente. **Sforzo:** piccolo.
- **File:** `PallinoApp.kt`, `data/local/PallinoDatabase.kt`, `ui/App.kt`, `MainActivity.kt`.

`PallinoApp.container` nasce alla prima composizione: `LegacyImporter.importIfNeeded()` e `RoomStore.prepare()`
caricano l'intero database sul thread principale, grazie a `allowMainThreadQueries()`. Fai nascere il contenitore su
`Dispatchers.IO` e mostra intanto lo stato di caricamento che l'interfaccia ha già (`app.isLoading`); poi togli
`allowMainThreadQueries()` da `PallinoDatabase.open`. I receiver e gli allarmi che usano il contenitore devono
aspettarlo. Prova sull'emulatore: avvio a freddo, avvio da notifica, primo avvio con il database legacy da importare.

**Fatto (11 novembre 2026).** Il contenitore nasce subito e non tocca il database; `PallinoApp.open` gira su
`Dispatchers.IO` (importer legacy, migrazioni di Room, `RoomStore.prepare`) e completa `opened`. `RoomStore` aspetta
`opened` prima di ogni lettura e scrittura, e solo allora aggiunge l'osservatore del tracker di Room (aggiungerlo apre
il database sul thread che lo chiama): receiver, allarmi, worker e schermate aspettano da soli, e intanto l'app mostra
lo stato di caricamento che aveva già. `PallinoDatabase.open` non permette più query sul thread principale; i test
Robolectric girano con `TestPallinoApp` (`src/test/resources/robolectric.properties`), che le permette per preparare i
dati. Sull'emulatore, 5 avvii a freddo prima e dopo: primo frame circa 1,25 s in entrambi (lo domina la composizione,
non il database, già leggero dopo il punto 9); avvio da notifica su Tasks; primo avvio su un `pallino.db` legacy:
importato, file vecchio tenuto come `pallino-legacy.db`.

## 11 · Chiave d'ordine sparsa al posto di `position`

- **Bloccante:** no. **Dipende da:** 8. **Sforzo:** medio.
- **File:** `data/local/Entities.kt`, `Mappers.kt`, `RoomPersistence.kt`, migrazione.

`position` è l'indice nella lista. Una nota nuova entra in posizione 0 (`notes.add(0, n)`), tutte le altre cambiano
indice, `saveNotes` le vede cambiate e le riscrive tutte, testi compresi; lo stesso per le task. Sostituisci l'indice
con una chiave d'ordine che lascia spazio tra una riga e l'altra (un numero con passi larghi, o una stringa
ordinabile): inserire o spostare scrive una riga. Serve anche al sync, dove oggi uno spostamento sembrerebbe una
modifica di tutto. Test: creare una nota scrive una riga di `notes`; l'ordine mostrato non cambia; backup e import
conservano l'ordine.

**Fatto (11 novembre 2026).** `notes.position` e `tasks.position` restano le stesse colonne, ora `Long` e chiavi
d'ordine (`data/local/OrderKeys.kt`): al salvataggio la sequenza più lunga di righe ancora in ordine tiene le sue
chiavi (sottosequenza crescente più lunga), le altre ne prendono una tra i vicini; senza spazio tra due vicini (dopo
circa venti inserimenti nello stesso punto) le chiavi si ridanno tutte, a passi di 2^20. Room 9: `AutoMigration(8, 9)`
con `SpreadOrderKeys`, che moltiplica gli indici per il passo; lo schema non cambia. Space, progetti e luoghi, liste
brevi, tengono l'indice. Test: `OrderKeysTest` (un inserimento o uno spostamento cambia una chiave; 2000 modifiche a
caso tengono l'ordine), `RowsWrittenTest` (una nota o una task nuova scrive una riga; l'ordine sopravvive a un backup),
la migrazione 8→9. Sull'emulatore, sopra i dati della versione 8: ordine uguale, chiavi distanziate, una nota nuova
in cima con chiave −2^20 e nessun'altra riga riscritta.

## 12 · Testo in `note_bodies` e chiavi esterne

- **Bloccante:** no. **Dipende da:** 8, 11. **Sforzo:** medio. È la migrazione con ricostruzione delle tabelle già
  prevista in `docs/MVVM.md`.

1. `note_bodies(note_id, body)` separata da `notes`: in SQLite le colonne dopo un testo lungo si leggono
   attraversando le sue pagine di overflow, quindi anche una query senza `body` paga il testo se `body` sta in mezzo
   alla riga.
2. Chiavi esterne con le regole dell'app: `SET NULL` per `tasks.note_id`, `tasks.parent_id` secondo ciò che fa
   `deleteKeepingSubtasks`, `CASCADE` per tag, promemoria e `note_bodies`.
3. Nella stessa ricostruzione, se si decide di farli: `people.id` con `tasks.assignee_id` al posto del nome in
   `tasks.who`; `tasks.place_id` al posto del nome in `tasks.location`; orari come minuti dalla mezzanotte al posto
   di `"5:00 PM"`. Ognuno cambia modelli e formati di scambio: chiedi prima al proprietario.

**Fatto (11 novembre 2026), voci 1 e 2.** Il proprietario ha scelto di non fare la 3. Room 10, `MIGRATION_9_10` scritta a
mano (`data/local/Migrations.kt`): Room avrebbe tolto `notes.body` con il suo contenuto. Prima toglie ciò che le chiavi
rifiuterebbero e nessuno vede (tag e promemoria di righe che non ci sono, collegamenti di task a note o genitori
spariti, svuotati), poi copia i testi in `note_bodies` e rifà `notes`, `note_tags`, `note_filter_tags`, `tasks`,
`task_tags` e `task_reminders` con le chiavi, a chiavi spente (Room le accende in `onOpen`), e controlla con
`PRAGMA foreign_key_check`. Chiavi differite: le righe di una modifica si scrivono in qualunque ordine. Prima che una
transazione di `RoomStore` finisca, `settleLinks` svuota un collegamento a niente, come farebbe `SET NULL`: un backup
vecchio con un collegamento rotto si ripristina invece di fallire; l'importer legacy li svuota prima di scrivere, perché
confronta ciò che rilegge. `replaceAll` e `importBackup` salvano le note prima delle task. Un testo si scrive solo se è
cambiato: fissare o spostare una nota lunga non lo riscrive. Misura sulla JVM (340 note, 40 da 40 KB): leggere le
intestazioni della lista da 14,3 a 6,2 ms. Sull'emulatore, sopra i dati della versione 9: migrazione, testi al loro
posto, scrittura in una nota, eliminazione (il testo va via con la nota) e ripristino dal cestino.

## 13 · R8, Baseline Profile, Macrobenchmark

- **Bloccante:** no. **Dipende da:** 1. **Sforzo:** medio.
- **File:** `android/app/build.gradle.kts`, regole ProGuard nuove, un modulo di benchmark.

La release ha `isMinifyEnabled = false` e nessun Baseline Profile: Compose parte e scorre più lentamente del
necessario. Attiva R8 con regole provate (Room, kotlinx.serialization, Firebase nel flavor `play`),
aggiungi un Baseline Profile per avvio e apertura di Notes, e un Macrobenchmark con tre percorsi sulla nota di prova:
avvio a freddo, apertura di Notes, scrittura in una nota. Da qui in poi la tabella "Misure sul dispositivo" si
compila con questi numeri, su build di release.

## 14 · Riuso e code smells

- **Bloccante:** no. **Sforzo:** grande, ma ogni voce è un commit indipendente. Prendine una per volta.

| Voce | Dove | Cosa fare |
|------|------|-----------|
| Un solo documento Markdown | `logic/notes` | `parseBlocks`, `proseOnly`, `noteReferences`, `fencedLines`, `structuredLines`, `NoteStats` rifanno ciascuna `split('\n')` e la ricerca dei blocchi. Un oggetto calcolato una volta (righe, blocchi di codice, riferimenti; blocchi su richiesta) usato da tutti: è l'API `Markino.parse(text)` di `docs/BACKLOG.md`. |
| `DataEditor` diviso | `data/DataEditor.kt`, 1.692 righe | Per dominio: impostazioni, space e persone, progetti, task, note, cestino, import. Le operazioni tra domini restano in un coordinatore. |
| Tabella delle impostazioni | `DataEditor`, `RoomSettingsRepository` | Ogni preferenza compare in cinque punti (proprietà con `setSetting`, `loadSettings`, `settingsSnapshot`, `AppSettings`, i 24 `if` di `updateSettings`). Una tabella di chiavi tipizzate: nome, default, codifica. |
| Salvataggio per differenza | `RoomPersistence` | Sei `save*` con lo stesso schema e la marcatura del sync scritta due volte: una funzione generica. |
| Testo di un bookmark | `filterTags`, `withTagsWritten`, `commitNote`, `NoteViewModel` | `Note.writtenText` e `Note.writtenTitle` in un posto solo. |
| Sostituzione per id | `DataEditor` | 25 `indexOfFirst { it.id == id }` seguiti da una sostituzione: una funzione sulle liste. |
| Regex come costanti | `logic/TaskLanguage.kt` (15), `logic/Speech.kt` (12), `logic/Reminders.kt` (9), altri | 83 `Regex(...)` costruite dentro funzioni: costanti del file. |
| Composable enormi | `CaptureScreen` (circa 1.000 righe in una funzione), `SpaceScreen`, `ProfileScreen`, `NoteDetailScreen`, `TaskScreen` | Spezzare per sezione, con lo stato che sale nel ViewModel. |
| Scheletro delle schermate | Notes, Tasks, Focus, Profilo, pagina di uno space | Intestazione che si ritira, chip, superficie arrotondata, barra in basso: un contenitore comune. |
| `continueLists` nella UI | `logic/NoteLanguage.kt` | Importa `TextFieldValue` di Compose, unica eccezione in `ArchitectureTest`: va con l'editor in `ui/notes`. |
| Tipi al posto di stringhe | `logic/search/Search.kt` (`type: String`), `Task.who` (`"me"`), `NO_PROJECT`, `NO_TAG` | Enum o tipi sigillati. |
| `!!` sulle regex | `MarkdownBlocks.kt`, `MarkdownInline.kt` | Dove due regex devono concordare, gestire il caso che non concordino invece di cadere in composizione. |
| Errori ingoiati | 50 `runCatching`, molti con `getOrNull()` | Registrare l'errore prima di scartarlo. |
| Un solo JSON | `org.json` in 11 file | kotlinx.serialization ovunque, come previsto in `docs/IOS.md`. |
| Un solo canale di messaggi | `Messages`, `Toaster`, `Toast.makeText` | Solo `Messages`. |
| Stato globale | `Appearance` (34 usi), `ProfilePhoto` | `CompositionLocal` per il tema, un repository per la foto. |
| Tempo dal `Clock` | `LocalDateTime.now()` in `extractTasks`, `NoteShortcuts`; `Instant.now()` in `Backup.write` | Passare il `Clock` del contenitore. |
| Pulizie | Vari | 57 import con `*`; KDoc doppio prima di `mergeSameNameProjects`, troncato in `RoomSettingsRepository`, senza funzione in `ui/App.kt`; `RoomNoteRepository` dice che scrive sul thread principale; `ui/TaskEditor.kt`, `ui/NoteViews.kt`, `ui/ListEditor.kt` nei pacchetti di dominio. |

**Stato (11 novembre 2026).**

| Voce | Stato |
|------|-------|
| Un solo documento Markdown | Fatto: `MarkdownText` (−27% sul salvataggio della nota di formule) |
| Salvataggio per differenza | Fatto: `diff()`; la marcatura del sync di space e progetti resta scritta due volte |
| Testo di un bookmark | Fatto: `Note.writtenText`, `Note.writtenTitle` |
| Sostituzione per id | Fatto dove l'indice serviva solo a sostituire (`changeFirst`) |
| Regex come costanti | Fatto nei file chiamati a ogni tasto; restano quelle dinamiche di `Speech.kt` |
| `continueLists` nella UI | Fatto: `ui/notes/NoteTextField.kt`, nessuna eccezione in `ArchitectureTest` |
| Tipi al posto di stringhe | `SearchType` fatto; `Task.who` e `NO_PROJECT`/`NO_TAG` restano: sono nei formati di scambio e nelle preferenze salvate |
| `!!` sulle regex | Fatto |
| Errori ingoiati | Fatto per i fallimenti inattesi (`logProblem`, `orNullLogged`); quelli attesi restano muti |
| Un solo canale di messaggi | In parte: niente più toast di sistema nell'app (`LocalMessages`); i composable postano ancora sul `Toaster` |
| Tempo dal `Clock` | Fatto: `LocalClock`, `LocalToday`, `Backup.write` |
| Pulizie | KDoc sistemati, `TaskEditor`, `NoteViews`, `ListEditor` nei pacchetti di dominio; restano gli import con `*` |
| `DataEditor` diviso, tabella delle impostazioni, composable enormi, scheletro delle schermate, un solo JSON, `Appearance` come `CompositionLocal` | Da fare: rifacimenti di struttura senza guadagno di prestazioni, da rivedere insieme prima |

## 15 · Immagini nelle note

- **Bloccante:** no. **Dipende da:** 6, 7, 8: con griglia e anteprima non lazy ogni immagine verrebbe caricata
  subito, anche fuori schermo. **Sforzo:** grande. Riprende la traccia di `docs/MARKDOWN.md` (sezione Decisioni).

**Decisioni.**

| Tema | Scelta | Motivo |
|------|--------|--------|
| Riferimento nel testo | `![alt](img/<hash>.webp)`, percorso relativo | Resta Markdown normale: esportando la nota con la cartella `img/` qualunque app la mostra. Il testo non cresce. |
| File | `filesDir/img/<hash>.<ext>`, hash SHA-256 dei byte salvati | La stessa immagine in due note è un file solo. Un file non cambia mai: cache senza scadenza, sync idempotente. |
| Miniature | `filesDir/img/thumb/<hash>.webp`, lato lungo circa 320 px, create all'inserimento | Le card non decodificano mai l'originale. |
| Inserimento | Photo Picker di sistema (`PickVisualMedia`), nessun permesso | Poi fotocamera, condivisione verso Pallino, incolla. |
| Riduzione | `ImageDecoder` a dimensione obiettivo, lato lungo massimo 2048 px, ricodifica WebP | Toglie EXIF e posizione. La logica c'è già in `ProfilePhoto.decode`: estrarla e riusarla. |
| Metadati | Tabelle `attachments(hash, mime, width, height, bytes, created_at)` e `note_attachments(note_id, hash)` | Larghezza e altezza riservano lo spazio prima del caricamento; i collegamenti servono a pulizia e sync. |
| Resa | Un'immagine sola sulla riga è un blocco `Image`; dentro una frase resta un link, come oggi | Coil è già una dipendenza. |
| Immagini da web | `![](https://…)` resta un link da toccare; solo i bookmark caricano l'anteprima | Nessuna richiesta di rete aprendo una nota. |
| Pulizia | Un file si elimina quando nessuna nota e nessuna voce del cestino lo cita, dopo un margine di giorni; lavoro periodico con WorkManager | Ripristinare una nota dal cestino deve ritrovare le sue immagini. |

**Trasferimento.** I formati esistenti restano leggibili, come chiede `AGENTS.md`.

| Formato | Con le immagini |
|---------|-----------------|
| `.pallino` di una nota | Resta valido: contiene solo riferimenti. Una nota con immagini si esporta come zip con il `.pallino` e `img/`. |
| Zip di note | `notesFromZip` legge anche le voci `img/`; gli zip vecchi si importano come prima. |
| Backup completo | Diventa uno zip con `backup.json` e `img/`. Il lettore accetta il JSON nudo delle versioni 1–8 e lo zip. Niente base64 nel JSON. |
| Backup automatico interno | Resta solo JSON: le immagini sono già nei file dell'app. |
| Backup di Android | Escludere `img/` da `cloud-backup` e tenerlo in `device-transfer`: il backup cloud ha un limite di 25 MB per app. |

**Fasi**, un commit o più ciascuna:

1. Solo locale: archivio dei file per hash, Photo Picker, blocco `Image` nel parser (`![` dentro codice e formule
   resta testo), resa con Coil, miniature, tabelle nuove, pulizia.
2. Trasferimento: zip per le note con immagini, backup come zip, regole del backup di Android.
3. Rifiniture: copertina nella card (`cover_hash` accanto a `preview`), visore a tutto schermo, fotocamera,
   miniatura salvata per i bookmark.
4. Sync: i file come blob per hash su Pallino Cloud, caricati se mancanti e scaricati quando servono.

**Protezioni.** Mai decodificare un originale a piena risoluzione né sul thread principale; leggere prima le
dimensioni e rifiutare ciò che è fuori limite. Il testo inviato a Extract tasks non contiene i riferimenti alle
immagini. Test di andata e ritorno su export e import, sui backup vecchi, sulla pulizia con una nota nel cestino.

**Fatto (11 novembre 2026).** Scelte del proprietario: file per hash (`img/<sha256>.webp`), didascalia dal testo
alternativo di un'immagine da sola sulla riga.
- Fase 1: `logic/notes/NoteImages.kt` (riferimenti, riga di un'immagine, testo senza immagini per l'AI); blocco
  `BlockKind.Image` nel parser (solo file locali da soli sulla riga; nel codice, in una frase, in una lista o dal web
  resta quello che era). Room 11, `AutoMigration(10, 11)`: `attachments(hash, mime, width, height, bytes, created_at)` e
  `note_attachments(note_id, hash)`, scritta come i tag dei filtri quando cambia il testo. `AttachmentRepository` e
  `LocalAttachmentRepository`: decodifica con `ImageDecoder` alla misura (lato lungo 2048, oltre 200 MP rifiuta),
  WebP 85, miniatura 320 px, scrittura atomica, `ImageReduction` condiviso con la foto del profilo. Pulsante
  **Picture** nell'editor (Photo Picker). Anteprima: `NotePicture` con Coil, spazio tenuto dalle misure in
  `NoteUiState.pictures`, didascalia, visore a schermo intero con zoom. Pulizia giornaliera
  (`AttachmentCleanupWorker`): via ciò che nessuna nota e nessuna voce del cestino mostra, dopo 3 giorni.
- Fase 2: zip della nota (`.md` o `.pallino` con `img/`), "Export all notes" con `img/`, backup come zip
  (`backup.json` e `img/`) solo quando ci sono immagini, altrimenti il JSON di sempre; l'import legge tutti e tre,
  controllando che ogni file sia il suo hash. Backup di Android: `img/` fuori dal cloud, dentro il trasferimento.
- Fase 3, in parte: la miniatura nelle card quando l'immagine è tra i primi blocchi, il visore. Restano la colonna
  `cover_hash` (una copertina anche quando l'immagine è più in basso), la fotocamera, la miniatura dei bookmark.
- Fase 4 (sync dei file su Pallino Cloud): con il server, che non è in questo repository.
- Test: `NoteImagesTest`, `AttachmentsTest` (hash, misure, pulizia con la nota nel cestino e dopo), migrazione 10→11.
  Sull'emulatore: foto scelta (912×2048, 29 KB, miniatura 3,5 KB), anteprima, visore, `note_attachments`, zip della
  nota con `img/`, import dello zip con la foto ritrovata.

## 16 · Contratto comune delle formule con la versione Svelte

- **Bloccante:** no. **Sforzo:** medio. Da fare insieme alla versione Svelte.

Stessa resa non richiede lo stesso motore: KaTeX sul web, la libreria attuale su Android (usa già font e metriche di
KaTeX), legati da un contratto.

1. **Riconoscimento delle formule condiviso.** Le regole di `MarkdownInline.kt` (`MATH`) e i blocchi `$$` di
   `MarkdownBlocks.kt` decidono cosa è una formula e cosa è un prezzo. Con Markino multipiattaforma lo stesso codice
   esce anche come pacchetto JavaScript.
2. **Sottoinsieme di LaTeX garantito**: l'elenco scritto dei comandi che entrambi i motori disegnano. Fuori
   dall'elenco la formula si mostra com'è scritta, su entrambe.
3. **Limiti uguali**: `formulaFits` (4000 caratteri, 100 livelli, 500 comandi) replicato sul web; in KaTeX
   `throwOnError: false`, `trust: false`, `maxSize`, `maxExpand`.
4. **Stile uguale**: in linea `\textstyle`, blocco in stile display, stessa scala rispetto al testo (oggi 1,1).
5. **Corpus di prova**: un file con un paio di centinaia di formule (da `MarkdownMathTest` e da note vere). Su
   Android ognuna si misura senza errori; sul web `katex.renderToString` non fallisce.

Alternative scartate: KaTeX in una WebView su Android (non entra in una riga di testo Compose); gli artefatti `js` e
`wasm-js` della libreria Kotlin (disegnano con Compose su canvas, non nel DOM). Piano B se servisse una resa
identica: MathJax in SVG su entrambe, con i file SVG in cache per hash.

**Fatto, metà Android (11 novembre 2026).** La versione Svelte non è in questo repository: il contratto è scritto in
`docs/FORMULAS.md` (riconoscimento, sottoinsieme, limiti, stile) e il corpus è
`android/app/src/test/resources/formulas/corpus.tex`, 187 formule. `FormulaCorpusTest` prova che ognuna, scritta tra `$`, è una
formula, rientra in `formulaFits` e il parser del motore Android la legge senza errori né comandi sconosciuti. Restano
alla versione web: le stesse regole di riconoscimento (o Markino multipiattaforma) e il corpus passato a KaTeX.
