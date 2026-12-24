# Markdown nelle note

> **Dalla 0.31 le note di Android si fermano a CommonMark con le to-do**: titoli, grassetto, corsivo (`*x*` e `_x_`),
> codice, citazioni, elenchi, `- [ ]`, linee, link (anche gli indirizzi scritti così come sono), immagini e `#tag`.
> Sottolineato, `==evidenziato==`, `~~barrato~~`, callout, tabelle, formule e diagrammi restano testo com'è scritto; il web
> li disegna ancora. Non c'è più nemmeno *Modifica* ↔ *Anteprima*: la nota si scrive dove si legge. Il testo salvato, i
> backup, i `.pallino` e il sync non cambiano. Quello che segue è il piano di prima, per chi deve sapere perché è fatto
> così: le fasi 1, 3, 4 e 8 e le regole sui commenti e sui segni valgono ancora.

Piano deciso il 2026-11-05. Branch `markdown`, da `dev`; i bookmark (`experiment/bookmarks`) si integrano dopo
(sezione in fondo).

**Stato (2026-11-06):** fatte tutte le fasi, un commit ciascuna, con test e prova sul Pixel_10; la 7 (matematica) sul
branch `math`. Markino (il parser come libreria) è in `docs/BACKLOG.md`, sezione tecnica.

## Com'è oggi

In Modifica la nota è un solo `BasicTextField` con il Markdown grezzo (`ui/notes/NotesScreen.kt`); l'Anteprima viene
da un parser scritto apposta, riga per riga con regex (`parseBlocks`, `inlineSegments` in `logic/NoteLanguage.kt`),
mostrato da `NotePreview` e `NoteCard` (`ui/NoteViews.kt`). Riconosce: `#`/`##` (`###` appare come `##`, da `####`
in poi è testo), `- [ ]`, `-`/`*`, `1.`, `>` riga per riga, un solo livello di sotto-elementi, `**`, `*`,
`_sottolineato_`, `==evidenziato==`, `#tag`, `<!-- commenti -->`. Il resto si vede come testo grezzo, anche nei
`.md` importati da altre app.

Il Markdown resta testo: **nessun cambio a Room, backup, `.pallino`, export o sync**. In Modifica si scrive il
sorgente; l'Anteprima e le card mostrano il risultato. Nessun pulsante né testo d'aiuto nuovo (Minimal UI): la
sintassi va in [FEATURES.md](FEATURES.md) (riga "Note in Markdown").

## Decisioni

- **Libreria solo per i pezzi** (formule), non per il parser: Pallino ha semantica sua (to-do toccabili, tag,
  &progetto, titolo dal primo `#`, commenti, numeri di riga stabili per spuntare).
- **Foto**: piano a parte, dopo. Prima fase "solo locale" (Photo Picker → copia ridotta nell'app → `![](img/…)`,
  Coil, backup/`.pallino`, pulizia delle immagini non più usate), sync più avanti. Fino ad allora `![alt](url)` si
  mostra come link "alt".
- **Maniglie a 6 puntini nell'editor di testo: no.** Servirebbe un campo per riga: si perdono la selezione su più
  righe, l'undo unico e il comportamento di Gboard; le liste le hanno già (`ListEditor`).
- **Esclusi apposta**: titoli Setext (`Titolo` + `===`/`---` sotto: mentre si scrive, `---` trasformerebbe la riga
  sopra; `---` resta una linea), codice rientrato di 4 spazi (si confonde con i sotto-elementi; solo blocchi
  ```` ``` ````), HTML (resta testo, tranne i commenti), unione delle righe in paragrafi (in Pallino ogni riga resta
  com'è scritta). `_x_` resta sottolineato (altrove è corsivo): differenza citata in FEATURES.md.
- **Regola comune**: tutto ciò che legge il testo ignora l'interno di codice, formule e indirizzi web: #tag,
  &progetto (`?&ref=x` in un URL diventerebbe il progetto "ref" e verrebbe tolto dal testo; `&x` in un blocco di
  codice C pure), titolo automatico, Extract tasks, conteggi dei to-do, `continueLists`, `mergeNotes` (le righe di
  codice come `}` non si deduplicano). Le **note lista restano come sono**: `listItems` legge riga per riga come
  oggi, così `ListDraft` non perde righe.
- **Un blocco non chiuso resta testo** (```` ``` ````, `$$`): con il salvataggio a ogni tasto, i #tag e i to-do sotto
  non devono sparire mentre si scrive.

## Struttura

- `logic/notes/MarkdownRegions.kt`: dove sono codice e formule (righe) e codice, formule, link e indirizzi in linea
  (intervalli); `proseOnly(text)` li svuota mantenendo righe e posizioni, come `withoutMarkdownComments`.
- `parseBlocks` e `inlineSegments` passano in `logic/notes/` (cambiano molto: la skill architecture chiede di
  spostarli quando succede). `BlockKind` cresce (Code, Math, H3, Rule, Table; Quote con livello), `Seg`
  prende `code`, `math`, `strike`, `link`.
- UI in `ui/notes/`: il testo in linea con link toccabili (`LinkAnnotation.Url`) e formule in linea
  (`InlineTextContent`); un composable per blocco (codice, formula, tabella…).

## Fasi (un commit per fase, in quest'ordine)

1. **Link.** `[testo](url)` (anche `<url>` e `"titolo"`, la forma dei bookmark), `<https://…>`, URL nudi
   (`https://…`, `www.…`) riconosciuti da soli. In Anteprima toccandoli si apre il browser; nelle card sono solo
   colorati (la card è già un pulsante). Titoli e task prendono "testo". **Incollare un URL con del testo
   selezionato** lo trasforma in `[testo](url)`. URL esclusi da #tag e &progetto.
2. **Stili in linea.** `~~barrato~~`, `***grassetto corsivo***`, `__grassetto__`, `` `codice` ``, escape con `\`
   (`\#tag` non è un tag, `\*` è un asterisco).
3. **Blocchi di codice.** ```` ``` ```` e `~~~` con lingua; monospace su sfondo leggero, scorrimento orizzontale,
   copia con pressione lunga; nella card massimo 3 righe. Colori della sintassi dopo, se servono.
4. **Titoli, linee, liste.** `###` con la sua misura, `####`–`######` come `###`; `---`/`***`/`___` da soli = linea;
   `+` come punto elenco, `1)` come numerato; in Anteprima fino a 3 livelli di sotto-elementi (le note lista
   restano a uno).
5. **Citazioni.** Righe `>` di seguito = un blocco solo; `>>` un passo più dentro; stili in linea dentro. Avvisi
   GitHub `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]`, `[!CAUTION]` come riquadro con titolo.
6. **Tabelle** (GitHub): intestazione, riga `|---|:--:|` con allineamenti, celle con stili in linea; scorrimento
   orizzontale; nella card le prime righe come testo con " · ".
7. **Matematica.** `$…$` e `$$…$$` con regole stile Pandoc perché i prezzi restino testo ("costa 5$", "da $5 a $10",
   "US$5" no; "$x^2$" sì; `\$` è un dollaro); più stretta di Pandoc dopo il `$` che chiude, niente lettere, per
   `$HOME/$USER`. Resta formula `$10 e 5$` sulla stessa riga: si scrive `\$`. Vedi **La libreria delle formule**.
8. **Link per riferimento.** `[testo][id]` con `[id]: url` (righe di definizione nascoste in Anteprima). Le note a piè
   di pagina c'erano e sono state tolte il 2026-11-10: `[^1]` e `[^1]: …` restano come sono scritti.

## Diagrammi

Un blocco ```` ```mermaid ```` è disegnato come diagramma da Mermaid, dentro l'app e senza rete (2026-11-25): contratto,
motore, sicurezza e prove in `docs/DIAGRAMS.md`. Il parser non cambia: è un blocco di codice con la sua lingua.

## La libreria delle formule

`huarangmeng/latex` (`latex-renderer`, `latex-fonts-katex`), decisa il 2026-11-06, oggi alla 1.8.1. `jlatexmath-android` è
GPL, e Pallino deve poter uscire closed source. AndroidMath (MIT) era l'alternativa prevista, ma è una View con FreeType
nativo su quattro architetture, solo su JitPack, e non serve a iOS e Linux. Questa è MIT, come i font KaTeX, sta su Maven
Central, è tutta Kotlin e Compose, senza codice nativo, e gira anche su iOS e Desktop. L'APK di debug cresce di 2,5 MB, aggiornamento di Compose compreso. Fino alla 0.21 era
ferma alla linea `1.6.3-kt2.1.0` (Compose 1.9, compileSdk 36); dal 2026-12-01 è alla 1.8.1, che chiede Compose 1.12.2 e
compileSdk 37 ed è compilata con il nostro Kotlin 2.4.21: l'app è passata a compileSdk 37 e a Compose 1.12 (BOM 2026.09.00)
insieme, anche per `coil` 3.6, che chiede lo stesso. Compose 1.13 chiede compileSdk 37.1: un passo a parte. Il suo `ui-tooling-preview` resta escluso: l'app ha il suo.
Ha un solo autore: se si ferma, resta il codice MIT.

`ui/notes/NoteMath.kt` passa solo dal misuratore (`inlineContent`), mai dal composable `Latex`, e ne usa il disegno anche per
i blocchi. Tre difese, ciascuna da un crash vero sul Pixel_10 con formule costruite apposta:

- `formulaFits` (4000 caratteri, 100 livelli di graffe, 500 comandi): la libreria legge e descrive la formula per ricorsione
  anche durante la composizione, dove uno `StackOverflowError` non si intercetta, e una nota così fermerebbe Notes a ogni
  apertura. 800 frazioni una dentro l'altra bastavano.
- `runCatching` attorno alla misura: i suoi `catch` prendono solo `Exception`.
- il limite di 8000 px per lato: una formula di 4000 `a+` misura 449.000 px, e `Constraints` lancia un'eccezione.

Le quindici formule peggiori entro i limiti costano in tutto circa 600 ms; una normale 1–5 ms. Una formula in linea più larga
della pagina si taglia al bordo: la libreria ha `LatexAutoWrap`, ma lavora in una coroutine sua, senza queste difese.

Più avanti, se serve: `\(…\)` e `\[…\]`, `$$x` aperto sulla riga del testo, formule che vanno a capo.

## Verifica (per ogni fase)

- Test unitari del parser (casi positivi e i "non deve" di ogni regola: prezzi, `snake_case`, `2*3*4`, URL con `#` e
  `&`, blocchi non chiusi, commenti nel codice) e di chi legge il testo (tag, conteggi, Extract tasks, titolo
  automatico, `continueLists`, `mergeNotes`, `listItems` invariato); test Compose dell'Anteprima.
- `scripts/check.sh`.
- Emulatore `Pixel_10` (skill test-devices): una nota con tutti i costrutti, Modifica ↔ Anteprima, card, titolo
  automatico, filtri, Extract tasks, Share/Save as Markdown e reimport di un `.md`.

## Prova generale del parser (2026-11-06)

`MarkdownGeneralTest` prende il parser nel suo insieme: una nota con tutti i costrutti, segni non chiusi, stili uno
dentro l'altro, link, tag, tabelle storte, altri alfabeti, testi lunghi. I buchi trovati sono chiusi tutti; le differenze
volute (Setext, `_x_`, righe non unite in paragrafi) restano quelle di **Decisioni**. Come si legge ora:

- **Segni con spazi attorno sono parole**: `a == 1 e b == 2`, `x==1 e y==2` e `2 ** 3 ** 4` restano come sono, anche
  esportando. `==` vale solo attorno a parole, come `*` e `_`; `**` può stare dentro una parola (`x**2 + y**2` fa grassetto
  come su GitHub).
- **Grassetto e corsivo uno dentro l'altro**, anche alle estremità: `**a *b***`, `***a* b**`, `*a **b***`, `***a** b*`.
  Quanti segni tiene uno stile lo dicono le due estremità insieme (`***a* b**` si apre con tre e ne ha due).
- **`___x___`** è grassetto e sottolineato; esportato resta grassetto (`__x__`).
- **Titoli**: fino a tre spazi prima, e i `#` di chiusura non sono parole (`## Titolo ##`). `# C#` e `# Vedi #tag` li tengono.
  Anche la prima riga di un file importato.
- **Commenti**: spariscono senza lasciare un buco; nel codice in linea, in una formula o dopo `\` restano come sono scritti.
- **Righe Windows**: tolte leggendo da Room e nel campo di testo (`noteTextTyped`), così vale anche per le note già
  salvate. Entrano dall'incolla e dai backup: le note non si sincronizzano ancora.
- **Parole di un link**: le parentesi solo in coppia (`[a [b] c](…)`); una `[` aperta non fa parte del link che segue.

**Tempi**, misurati sul Pixel_10 sul thread principale, per `parseBlocks`, `inlineSegments` e `proseOnly` insieme:

| Testo | Tempo |
|---|---|
| 79 KB di JSON su una riga | 55 ms |
| 50 KB di `[`, `*`, `_`, `` ` ``, `$`, `=` o `<` | sotto i 100 ms (`[` prima costava 69 secondi) |
| 48 KB di `**a** ` | 1,1 s, lineari: ogni stile è una rilettura del suo interno |
| 55 KB con 5.000 commenti su una riga | 0,8 s |
| 154 KB, 5.000 righe con grassetto e corsivo annidati | 2,2 s |

Vanno misurati lì: i test girano su `java.util.regex` e il telefono su ICU, e un caso quadratico sul JVM può non vedersi.

**Per il port su JVM** (`docs/linux-kotlin.md`): `java.util.regex` ricorre a ogni ripetizione di un gruppo. `LINK` e
`linkDefRe` sono srotolati e non ne soffrono più; restano `ruleLineRe` (50.000 `*`) e `quoteLineRe` (5.000 `>`), che
su Android non danno problemi.

## Integrare i bookmark (`experiment/bookmarks`)

**Stato (2026-11-05)**: integrati sul branch `bookmarks` (da `note-look`, merge `e647c4b`), con i punti 1, 2, 3 e 5
sistemati un commit ciascuno e il progetto scelto anche da *Condividi → Pallino*; il 4 resta per la fase Foto. Provati
sul Pixel 10 (AVD `Pixel_10`) Add in modalità Bookmark, pagina, Extract tasks e condivisione; la scelta del progetto
solo con i test. Prossimo passo: prova dell'utente, poi `note-look` e `bookmarks` verso `main`.

Revisione del 2026-11-05 dei commit `0f9a6a0` e `6fbbe54`: struttura buona (corpo in Markdown normale, nessun
cambio a Room, backup 8, repository della preview in `data/bookmarks/remote`, test e prova su dispositivo); 585 test
passati e lint senza errori anche rilanciati a parte. Da sistemare all'integrazione, i primi due confermati da un test:

1. **Extract tasks legge anche titolo e descrizione del sito**: "Book your tickets by friday" diventa la task
   `> Book your tickets`. Con il parser nuovo: Extract tasks deve leggere solo le annotazioni
   (`BookmarkMarkdown.notes`).
   *Sistemato su `bookmarks`*: le regole saltano le righe del sito (`BookmarkMarkdown.notesLine`); all'AI vanno solo
   le annotazioni, con il titolo se l'ha scritto l'utente, e un bookmark senza annotazioni non la chiama.
2. **Una citazione all'inizio delle annotazioni diventa la descrizione**, se il sito non ne ha: l'intero primo
   paragrafo (to-do e #tag compresi) finisce nel riquadro dell'anteprima, le annotazioni restano vuote, il to-do
   non si spunta e il tag non conta. Serve un segno che distingua la descrizione (per esempio un titolo nel link
   dell'immagine, o la descrizione scritta solo quando c'è).
   *Sistemato su `bookmarks`*: link, immagine e descrizione sono un paragrafo solo, su righe consecutive; dopo la
   riga vuota tutto è annotazione. Quello che scrive il sito ha `# & = ~ |` e gli altri segni preceduti da `\`.
3. **Richieste di rete mentre si scrive l'URL** su Add (650 ms di pausa, anche `https://goo` o `goo`), mentre c'è
   già *Load web preview*. Meglio solo per un indirizzo con un punto nel nome, o per un link incollato o condiviso.
   *Sistemato su `bookmarks`*: l'anteprima da sola parte solo per un link incollato o condiviso, o lasciando il campo,
   se il nome ha un punto e una fine di almeno due caratteri (`BookmarkMarkdown.looksComplete`), e una volta per link;
   il pulsante c'è solo finché manca l'anteprima. Senza schema, `url` vuole un punto nel nome.
4. **Le immagini restano sul sito**: le card le scaricano (Coil ne tiene una copia), il backup ha solo l'indirizzo.
   Più avanti una miniatura salvata nell'app, con la fase Foto.
5. La schermata di condivisione usa i componenti Material (`OutlinedTextField`, `FilterChip`) e frasi d'aiuto fisse,
   diversa dal resto dell'app.
   *Sistemato su `bookmarks`*: è fatta come Add in modalità Bookmark, nel colore dello spazio, con la sua pill
   (`SpacePill`), il titolo nel carattere delle note e lo stesso `BookmarkComposer`; nessuna frase d'aiuto fissa.

Il branch `markdown` sposta il parser in `logic/notes/` (`MarkdownBlocks.kt`, `MarkdownInline.kt`) e l'anteprima in
`ui/notes/NotePreview.kt`: le modifiche dei bookmark a `parseBlocks` e a `NotePreview` (in `ui/NoteViews.kt` sul loro
branch) vanno riportate lì.

Con il parser nuovo il corpo dei bookmark si legge come Markdown normale: il link `[Titolo](<url> "bookmark")` e
`![Preview](<url>)` diventano link, e URL e titoli del sito sono già esclusi da #tag e &progetto.
