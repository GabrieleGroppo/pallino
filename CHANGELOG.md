# Changelog

## [Unreleased]

### Added

- In una nota **/** apre l’elenco dei blocchi: titoli, elenchi, formula, codice, tabella, callout, citazione, linea, immagine, data e task. Si filtra scrivendo, anche in italiano (`/tabella`), e si sceglie con le frecce e **Invio**, **Tab** o un clic.
- Le tabelle si scrivono direttamente nelle celle. **Tab** e **Invio** passano alla cella accanto o sotto e aggiungono una riga alla fine; le frecce entrano ed escono dalla tabella. Le maniglie spostano righe e colonne trascinandole, e aprono un menu per aggiungerle, allinearle o eliminarle (anche con il tasto destro). Le celle copiate da un foglio di calcolo si incollano al loro posto.
- Nell’editor delle note **$** si chiude da solo; scritto due volte su una riga vuota apre il blocco di una formula.
- **Tidy Markdown**, nel menu di una nota con l’AI nel cloud, fa riordinare all’AI rientri, elenchi e spazi. Se la risposta cambia parole, formule o codice, viene scartata e la nota resta com’è. **Ctrl Z** o *Undo* la riportano come prima.
- Un clic nel margine di una nota sbloccata mette il cursore su quella riga, invece di uscire dal testo.
- In Live i segni Markdown compaiono anche nel paragrafo in cui selezioni del testo.
- Sotto l’ultima riga di una nota c’è spazio per scorrere oltre la fine, così non si scrive in fondo allo schermo.
- **Home** (`G H`, e la prima voce della barra in basso sul telefono) raccoglie le task di oggi e le note recenti; sul computer anche le cartelle *Tasks*, *Notes* e *Spaces*.
- **Choose what to show** sceglie le parti di Home: *Overdue*, *Today*, *Coming up*, *Recent notes* e *Notes to finish*, e sul computer *Folders*. Telefono e computer hanno ciascuno la propria scelta; sul computer, finché non scegli, Home resta com’era.
- Sul telefono, come nell’app Android, il percorso in alto apre **Go to folder**: i posti di Pallino e le tue cartelle, filtrati da ciò che scrivi. Lo apre anche una trascinata verso il basso dalla cima di una pagina; si spegne da Profile, *Pull down for the path*.
- Sul telefono la ricerca è una pagina, `/search`, fra i posti di **Go to folder**: tornando indietro da un risultato ritrovi le parole cercate.
- Sul telefono Tasks ha anche il filtro *Overdue*.
- **Tidy** può usare anche **Mistral**, oltre a Google: il servizio si sceglie da Profile, **AI**, *Cloud service*, e ognuno ha la propria chiave. Si usa solo quello scelto. L’API di Mistral richiede un piano a pagamento o del credito prepagato.
- La barra in alto mostra dove sei come un percorso (`~ / tasks / Spazio / Progetto`). Ogni parte si apre con un clic, la freccia sale di un livello (**Alt ↑**) e **Go to folder** (**Alt L**) accetta un percorso scritto, con i suggerimenti.
- La ricerca sta nella stessa barra: si apre con **/**, **Ctrl K** o **Tab** quando nella pagina non è selezionato niente, e filtra per tipo e per spazio. **Tab** passa dalla ricerca al percorso e conserva ciò che hai scritto in entrambi.
- Tasks e Notes mostrano spazi e progetti come cartelle, con il numero di task o di note. Le note e le task di uno spazio fuori dai progetti stanno in *Loose*.
- Notes mostra le note modificate di recente sotto le cartelle degli spazi.
- Una task si apre in un pannello sopra l’elenco, dalla lista, dalla board, da Home e dal blocco della task in una nota. Sul telefono una pressione lunga sul blocco apre il suo menu.
- Sul computer una maniglia a sinistra del testo di una nota sposta un paragrafo, un elenco o la selezione trascinandoli.
- I numeri di un elenco numerato si aggiornano quando aggiungi, togli o sposti una voce.
- Nell’editor delle note il tasto destro su testo selezionato o su una parola apre il menu di formattazione (evidenziazione, stili, link, citazione, callout, copia).
- In Live puoi ridimensionare ogni immagine con la maniglia destra o le frecce. Un doppio clic ripristina la larghezza piena.
- In Notes, *All projects* di uno spazio mostra *Loose* e i progetti come cartelle, con il numero di note e i primi titoli. Dal menu ⋯ scegli **Show all notes** o **Show as folders**.
- I blocchi di codice di una nota hanno i colori del loro linguaggio (`kotlin`, `python`, `sql`, `js`…): mentre scrivi, a nota bloccata, in Markdown, nei callout e in stampa.
- Il codice incollato in un blocco mantiene l’indentazione. Copiato da VS Code, diventa da solo un blocco di codice nel suo linguaggio; **Ctrl Shift V** lo incolla come testo.
- Nel codice **Tab** aggiunge un rientro come quelli già nel blocco, o una tabulazione se è il primo (spazi in Python e YAML). **Invio** mantiene il rientro della riga, anche nei callout e nelle citazioni.
- La didascalia di un’immagine si scrive sotto l’immagine, con *Add a caption*, ed è Markdown standard: `![didascalia](img/…)`.
- Un’immagine può stare sotto una voce di un elenco: aggiunta mentre scrivi la voce ci va da sola, **Tab** e **Shift Tab** la spostano.
- Elenchi con le lettere: `a.` o `a)` all’inizio di una riga, *Lettered list* nella barra o in **/**. **Invio** continua con la lettera dopo, e le lettere si aggiornano come i numeri.
- Una nota con immagini si salva in uno zip con le sue immagini nella cartella `img`, collegate dal Markdown; le immagini che questo computer non ha vengono scaricate da Pallino Cloud. Vale anche per l’export di tutte le note.
- Un clic sulla maniglia di un blocco lo seleziona, con il contorno come un’immagine, e apre il suo menu: *Callout* o *Remove callout*, *Copy*, *Delete*. **Esc** lascia il blocco, **Invio** scrive alla sua fine.

### Changed

- Una citazione (`>`) contiene solo testo formattato: grassetto, corsivo, codice in linea, link e formule nella riga. Titoli, elenchi, tabelle e blocchi di codice o di formule vanno fuori: dalla barra, da **/** e incollandoli finiscono sotto la citazione, oppure la riga smette di essere una citazione. I callout li contengono ancora.
- In Live, mentre scrivi un blocco formula vedi solo il suo sorgente; la formula compare al suo posto quando ne esci, senza più l’anteprima sotto.
- La barra laterale, il selettore degli spazi e il menu laterale del telefono lasciano il posto alla barra del percorso e alle cartelle. **S** apre *Spaces*, dove ogni spazio si apre, si modifica e si elimina.
- *Spaces* è un elenco da riordinare: trascina la maniglia a destra di uno spazio, o usa **↑** e **↓** su di lei. La scheda di uno spazio non ha più le frecce su e giù.
- La ricerca a finestra è stata sostituita da quella nella barra in alto.
- Sul telefono la barra in basso ha *Home*, *Tasks* e *Notes*, e il + sta sopra l’elenco, in basso a destra. Un tocco sulla voce già aperta torna in cima alla pagina, un altro esce dalla cartella.
- Il Pomodoro è nascosto per ora: `/pomodoro` porta a Home.
- Il calendario delle task è nascosto per ora: sul computer Tasks ha *List* e *Board*, e un indirizzo del calendario o della Timeline mostra la lista.
- Sul telefono Tasks è per ora solo la lista, senza schede: la board e la Timeline sono nascoste.
- Il titolo di una nota è il suo `# titolo` iniziale, finché non le dai un altro nome. Senza titolo iniziale, il nome resta quello salvato anche quando cambi il testo; un nome vuoto torna a prenderlo dal testo.
- La ricerca elenca le note nell’ordine della lista, con le archiviate in fondo, senza portare prima le fissate.
- **Attach task** in una nota propone solo le task dello stesso spazio e progetto (per una nota fuori dai progetti, quelle fuori dai progetti dello spazio). Una task scritta con **New task** da una nota resta nel suo spazio e progetto.
- In Add, `tt` seguito da spazio all’inizio del testo di una nota la trasforma in task: le righe diventano una sola, e **Backspace** subito dopo la riporta a nota. Più avanti nel testo, `tt` resta una parola.
- Le note si aprono sempre a pagina intera. La barra di formattazione raccoglie i comandi meno frequenti nel menu ⋯.
- Add, ricorrenze, abitudini, promemoria e scadenze usano solo il core Kotlin/JS condiviso con Android, caricato insieme al database e disponibile offline. Il parser TypeScript, il selettore del motore e **Compare** sono stati rimossi. Tidy resta in TypeScript, tranne le richieste a Mistral, che sono nel core.
- Rimossi i bookmark e il tipo lista: Add crea task e note (`tt`, `nn`) e Notes non ha più schede per tipo. I filtri *Pinned* e *With unchecked items* stanno nel pannello *Filters*.
- I filtri salvati si salvano, si rinominano e si eliminano dal pannello *Filters*. Sopra l’elenco restano come chip da applicare.
- Sul computer la vista delle task (*List* o *Board*) si sceglie dalle schede sotto la testata; **V** passa all’altra.
- Tasks senza uno spazio scelto si intitola *Tasks* (prima *All tasks*), e il titolo sta alla stessa altezza di quelli di Home e Notes, sul computer e sul telefono.
- Sul computer la board sta al centro, sotto la testata e larga quanto lei: tre colonne la riempiono, meno restano al centro, di più scorrono.
- La guida di Add (la (i), **Ctrl /**) è più larga: ciò che Pallino legge in una task e i tasti stanno su tre colonne, e sul computer si legge quasi senza scorrere.
- Sul telefono la barra in alto resta fissa e il percorso fa da titolo, nel colore dello spazio. Gli spazi e i progetti sono pillole in Tasks e righe in Notes, e le note recenti sono schede con la data.
- Sul telefono uno spazio in *Spaces* si apre con un tocco; l’ingranaggio apre le sue impostazioni.
- Rimosso il tema *Fireworks*: chi lo aveva scelto trova *Pallino*.
- Mentre scrivi un callout in Live vedi i suoi `>` allineati, senza icona.
- L’eliminazione di uno spazio chiede esplicitamente se spostare i contenuti in un altro spazio o mandarli nel cestino, con anteprima dei progetti uniti.
- Rimossi i luoghi (*places*) da Add, dalle task e da Tidy.
- Le liste nelle note occupano l’intera riga. **Manage list** è nel menu *Lists* della barra di formattazione e nel menu contestuale del testo in Live.
- In Profile, **Save name** salva nome e cognome insieme. Con Pallino Cloud richiede entrambi i campi e avvia la sincronizzazione.
- Con il lucchetto chiuso la nota resta nello stesso editor, solo in lettura: le due modalità sono identiche e il lucchetto non sposta la pagina. **Ctrl+F** cerca in tutta la nota, anche nelle parti fuori schermo, e un clic su un link lo apre.
- Le note hanno un testo un po’ più piccolo, titoli più distinti e più spazio tra i blocchi. Le righe vuote sono basse e il secondo livello di un elenco ha un cerchio vuoto.

### Security

- Aggiornati i pacchetti npm con cui l’app è fatta e costruita: nessuno ha vulnerabilità note (erano 14, 4 critiche). Resta un avviso di gravità bassa nel Mermaid incluso per i diagrammi, che gira isolato dalla pagina.

### Fixed

- Una citazione lunga ha una sola linea accanto a tutte le sue righe, e il testo che va a capo resta al suo interno. Anche fra una riga e l’altra la linea non si interrompe più.
- Nel PDF di una nota una citazione dentro un callout non lo interrompe più, e quello che la segue resta nel callout; la linea di una citazione continua accanto a quella che contiene.
- **Alt ↓** sull’ultima riga di una nota, e **Alt ↑** sulla prima, non fanno più scorrere via la pagina.
- In un callout i numeri e le lettere scritti in un blocco di codice o in una formula restano come sono, senza più essere rinumerati.
- In una citazione **Shift Invio** e il testo incollato su più righe continuano la citazione, invece di uscirne.
- Togliere un callout toglie anche `[!NOTE]`: un titolo scritto da te resta come riga di testo. Vale per *Remove callout*, *Quote* e *Text*, dal testo selezionato o con il cursore nel callout. Un titolo o un elenco chiesti in un callout non toccano più la sua prima riga.
- Scorrendo una nota con blocchi di codice, soprattutto in fondo alla pagina, il testo non trema e non salta più.
- Nei callout funzionano anche codice, elenchi rientrati, tabelle e formule, e **/** e la barra mettono i blocchi dentro il callout invece che sotto.
- In un callout o in una citazione **Tab** e **Shift Tab** spostano il testo e non più il `>`; mentre scrivi, tutti i `>` stanno sul bordo sinistro, anche accanto al codice.
- A nota bloccata il testo resta fermo quando scorrendo compaiono callout e immagini.
- Se scrivi la stessa nota in due schede, o mentre arriva una modifica dalla sincronizzazione, restano le parole di entrambe. Prima l’ultima a salvare cancellava l’altra.
- Scrivere in una nota lunga è fluido come in una breve: un tasto non fa più rileggere tutta la nota.
- Nelle note **Ctrl Z** torna indietro di almeno mille passi, invece di cento.
- Il testo di una nota non scende più di una riga alla prima modifica, quando sopra compare *Edited just now*.
- Un blocco formula appena aperto e ancora vuoto è un blocco solo, dal primo `$$` al secondo: prima lo sfondo partiva dal `$$` di chiusura.
- Dopo aver trascinato del testo in una nota, in Live i segni Markdown del paragrafo dove scrivi tornano a comparire: prima l’editor restava fermo fino al clic successivo.
- I blocchi di codice conservano font, righe e spaziatura quando il cursore entra o esce dal blocco.
- Con **Invio** su una voce vuota esci dalla lista e puoi scrivere sulla stessa riga.
- Le immagini restano nella nota. In Live un clic le seleziona con un contorno preciso sull’immagine e nasconde il cursore di testo.
- Nei callout puoi modificare titolo, tipo (`> [!TIPO]`) e corpo nel punto in cui fai clic, incollare più righe e uscire con due Invio.
- Le selezioni restano visibili sui blocchi colorati, attraversano le righe vuote senza salti, mantengono la direzione dopo la formattazione e non mostrano doppie evidenziazioni sulle formule in blocco.
- In Add i comandi di formattazione lasciano aperta la bozza e puoi vedere e ridimensionare le immagini prima di salvare.

- Se premi **N** durante l’avvio, Add aspetta che siano pronti gli spazi e accetta il primo invio.
- Al cambio dell’ora i promemoria arrivano nell’ordine corretto. Gli avvisi della stessa task che coincidono producono una sola notifica.
- Nell’elenco delle task una scadenza con orario viene evidenziata appena superato il minuto indicato, anche se è ancora oggi.
- Una ricorrenza mensile del 31 torna al 31 dopo febbraio, anche se nel frattempo cambi il titolo.
- **Complete all** riapre le sottoattività ordinarie per il ciclo successivo. Quelle con una ricorrenza propria avanzano una volta sola.
- Il calendario mostra le ripetizioni anche quando la prima data risale a molti anni fa. Una serie in ritardo appare azzerata e conserva il record.
- Add conserva l’anno quando scegli una data passata o lontana. I promemoria troppo grandi per Android restano nel titolo.
- Una nota lunga con molti blocchi di codice, formule o tabelle si apre e si aggiorna molto più in fretta.
