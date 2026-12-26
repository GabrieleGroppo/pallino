# Diagrammi: il contratto tra Android e la versione web

> **Dalla 0.31 Android non disegna più i diagrammi**: sono blocchi di codice, con il testo com'è scritto. Il documento resta
> per il web, che li disegna. I test e i file citati di Android non ci sono più.

Richiesti il 2026-11-25. Una nota con un diagramma deve dire la stessa cosa su Android e sul web: il motore è lo stesso,
[Mermaid](https://mermaid.js.org) (MIT), su Android dentro una WebView nascosta, sul web nella pagina. Questo documento
è il contratto; la parte Android è provata dai test, quella web va scritta con la versione Svelte.

## 1. Che cosa è un diagramma

Un blocco di codice la cui lingua è `mermaid`, in qualsiasi maiuscolo (```` ```mermaid ````, `~~~Mermaid`), come su
GitHub, GitLab e Obsidian. Le regole sono quelle dei blocchi di codice (`logic/notes/MarkdownBlocks.kt`) più
`Block.isDiagram` di `logic/notes/Diagrams.kt`; `DiagramsTest` ne è la specifica.

- Il testo resta com'è scritto: Room, backup, `.pallino`, export `.md`, sync e ricerca non cambiano.
- Dentro non ci sono #tag, &progetti, to-do, titoli né task, come in ogni blocco di codice.
- Un blocco non chiuso resta testo, come ogni blocco di codice.
- Oltre 20.000 caratteri (`DIAGRAM_MAX_CHARS`, il `maxTextSize` di Mermaid) si vede come codice.

## 2. Il motore

`android/app/src/main/assets/diagrams/`: `mermaid.min.js` di **Mermaid 11.17.2** com'è pubblicato su npm (SHA-256
`581ed7d74bd9048d0e3a91363927d72ef22942d7722546b27f7cc29e35390eb8`), la sua licenza e `render.html`, la pagina che lo usa.

La 12.x c'era già (12.3.0, 3 novembre): pesa 5,5 MB invece di 3,6 (1,6 MB compressi nell'APK invece di 1,0) e porta
dentro elkjs, sotto EPL-2.0, mentre le dipendenze della 11 sono tutte MIT, ISC, Apache-2.0 o MPL-2.0/Apache-2.0
(DOMPurify). Pallino deve poter uscire closed source: per passare alla 12 serve decidere sulla EPL.

Per aggiornarlo: sostituire il file, cambiare `WebViewDiagramRenderer.ENGINE` (le immagini nella cache si ridisegnano),
lo SHA-256 qui sopra e la versione in FEATURES.md, e rifare le prove del punto 6.

## 3. Come si disegna (Android)

`data/diagrams/local/WebViewDiagramRenderer.kt`, dietro `DiagramRenderer` (`data/diagrams`), fornito alla UI da
`LocalDiagrams` (`ui/notes/NoteDiagrams.kt`).

1. Una WebView mai mostrata carica `render.html`; nasce col primo diagramma e se ne va dopo 30 s senza diagrammi (tiene
   un processo suo).
2. `draw()` chiama `mermaid.render` con le opzioni del punto 4, ridimensiona l'SVG alla sua `viewBox`, lo disegna su un
   canvas alla densità dello schermo (al massimo 3×, 4096 px per lato, 12 milioni di pixel) e passa il PNG a Kotlin.
3. Il PNG va nella cache dell'app (`cache/diagrams/<sha256>.png`, con la misura accanto), al massimo 40 MB, i meno usati
   via per primi. La chiave è il testo, i colori, la densità e `ENGINE`: un diagramma già visto si mostra subito, anche
   dopo un riavvio.
4. Uno alla volta. Un errore di Mermaid ("Parse error on line 3: …") si ricorda finché l'app è aperta; un diagramma che
   non risponde in 15 s, o fa cadere il processo della pagina, non blocca l'app e si vede come codice.

## 4. Sicurezza

Un diagramma è testo scritto da chiunque condivida uno spazio, quindi:

- Mermaid in `securityLevel: 'strict'`: niente script, niente `click`, etichette ripulite da DOMPurify.
- Etichette come testo SVG (`htmlLabels: false`): niente HTML nelle immagini.
- La WebView non ha rete (`blockNetworkLoads`, e ogni richiesta che non sia ai due file della pagina riceve una risposta
  vuota), né accesso ai file dell'app o ai content provider, né link da seguire; la pagina ha una Content Security
  Policy che permette solo i suoi script e immagini `data:`. Un'immagine dal web dentro un diagramma non si carica, e il
  diagramma si vede come codice.
- `maxTextSize: 20000`, `maxEdges: 500`.

## 5. Stile uguale

- Tema `base` di Mermaid con i colori della pagina: inchiostro (testo e linee) quello del testo, forme nel colore dei
  chip, sfondo trasparente; fette, rami e branch in dodici tinte a partire dall'accento dello spazio, chiare su carta
  chiara e scure su carta scura, perché il testo si legga su tutte.
- Carattere `sans-serif`, 16 px.
- Larghezza di lavoro 640 px (un gantt resta leggibile); il diagramma si mostra alla sua misura, o più stretto per
  stare nella pagina, al centro. Un tocco lo apre a schermo intero.
- Nella scheda: la miniatura, alta al massimo 140 dp. Nel PDF: nero su bianco (`DiagramLook.Print`), largo al massimo
  quanto la pagina.

Sul web: lo stesso `render.html` (o le stesse opzioni) con i colori della pagina, e `diagramFits` prima di chiamarlo.

## 6. Prove

- **JVM:** `DiagramsTest` (quali blocchi sono diagrammi, tag e to-do, sorgenti da stampare), `DiagramCacheTest`
  (chiave, lettura, scrittura intera, spazio), `NoteHtmlTest` (il PDF), `NoteDiagramsTest` (anteprima con un renderer
  finto: immagine, errore, nessun renderer).
- **Chromium headless** (2026-11-25, Playwright, la stessa pagina): flowchart, sequence, pie, gantt, class, state,
  mindmap ed ER in chiaro e scuro, 40–250 ms l'uno; un errore di sintassi torna come messaggio; un'immagine dal web è
  bloccata dalla CSP e il diagramma non si disegna; `<img onerror>` e `<script>` in un'etichetta restano testo.
- **Dispositivo:** da fare sul `Pixel_10` (WebView non collegata a una finestra, densità reale, tempi della prima
  apertura).
