# Formule: il contratto tra Android e la versione web

> **Dalla 0.31 Android non disegna più le formule**: il loro testo resta nella nota com'è scritto. Il documento resta per il
> web, che le disegna, e per il testo che le due versioni si scambiano. I test e i file citati di Android non ci sono più.

Punto 16 di `docs/PERFORMANCE.md`. Una nota con formule deve dire la stessa cosa su Android e sul web, anche se i motori
sono due: su Android `io.github.huarangmeng:latex-renderer` (font e metriche di KaTeX), sul web KaTeX. Questo documento è
il contratto; la parte Android è provata dai test, quella web va scritta con la versione Svelte.

## 1. Che cosa è una formula

Le regole sono quelle di `logic/notes/MarkdownInline.kt` (`MATH`) e dei blocchi `$$` di `logic/notes/MarkdownBlocks.kt`;
`MarkdownMathTest` ne è la specifica, con gli esempi.

- **In linea:** `$…$`, con un carattere non spazio subito dopo il primo `$` e subito prima dell'ultimo; `\$` è un dollaro
  scritto, dentro e fuori. Prezzi e variabili restano parole: `5$`, `$5 a $10`, `US$5`, `$HOME/$USER`.
- **In blocco:** `$$` da solo su una riga apre, il `$$` successivo chiude; `$$ x $$` occupa tutta la riga ed è un
  blocco; dentro una frase è una formula in linea.
- Dentro `` `codice` `` e nei blocchi di codice un `$` è testo.

Quando ci sarà Markino multipiattaforma (`docs/BACKLOG.md`), queste regole usciranno dallo stesso codice anche in
JavaScript; fino ad allora la versione web le riscrive con `MarkdownMathTest` come prova.

## 2. Il sottoinsieme garantito

`android/app/src/test/resources/formulas/corpus.tex`, una formula per riga: lettere greche, apici e pedici, frazioni (`\frac`,
`\dfrac`, `\tfrac`, `\binom`), radici, somme, produttorie, integrali (anche `\iint`, `\oint`), limiti, funzioni
(`\sin`, `\log`, `\max`, `\det`…), relazioni e operatori, insiemi e logica, frecce, `\mathbb`, `\mathcal`, `\mathbf`,
`\mathrm`, `\boldsymbol`, accenti (`\hat`, `\bar`, `\vec`, `\dot`, `\tilde`, `\overline`…), `\overbrace` e
`\underbrace`, delimitatori con `\left`/`\right`, `\text`, spazi (`\,`, `\;`, `\quad`), matrici (`pmatrix`, `bmatrix`,
`vmatrix`, `matrix`), `cases`, `aligned`.

Fuori da questo elenco una formula può funzionare, ma non è promesso: se un motore non la sa disegnare, la mostra com'è
scritta (Android già lo fa: `rememberFormulas` lascia il testo quando la misura fallisce). Un comando si aggiunge al
corpus solo dopo averlo provato su entrambi.

## 3. Limiti uguali

Una formula oltre i limiti resta testo su entrambi (`formulaFits` in `ui/notes/NoteMath.kt`):

| Limite | Valore |
|--------|--------|
| Lunghezza | 4000 caratteri |
| Graffe annidate | 100 livelli |
| Comandi (`\…`) | 500 |
| Dimensione disegnata | 8000 px per lato (solo Android) |

Sul web, KaTeX con `throwOnError: false`, `trust: false`, `maxSize: 500`, `maxExpand: 1000`, e lo stesso `formulaFits`
prima di chiamarlo.

## 4. Stile uguale

- In linea: `\textstyle` davanti alla formula (frazioni e somme piccole, come in una riga di testo).
- In blocco: stile display, centrato.
- Scala: 1,1 volte il corpo del testo (`FORMULA_SCALE`).
- Colore: quello del testo; in tema scuro il chiaro.

## 5. Il corpus come prova

- **Android:** `FormulaCorpusTest` prende ogni riga di `corpus.tex` e controlla che scritta tra `$` sia una formula, che
  rientri nei limiti e che il parser del motore la legga senza errori né comandi sconosciuti.
- **Web**, da scrivere con la versione Svelte: lo stesso file, ogni riga in `katex.renderToString(f, { throwOnError:
  true })` senza eccezioni.
