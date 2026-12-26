# Changelog

Pallino Web esce con il server, sotto la sua versione (`cloud-vX.Y.Z`): le righe nuove vanno sotto `[Unreleased]`, e
`scripts/release.sh start cloud X.Y.Z` le mette sotto il numero della release.

## [Unreleased]

## Prima della 0.28.0

Fino al 26 dicembre 2026 il web non aveva versioni: queste novità sono uscite man mano, con le immagini che il server
nominava per commit.

### Added

- **Pallino Cloud**: con *Forgot password?*, dove accedi, ricevi un’email con un link per scegliere una password nuova. Il link vale un’ora e una volta sola. Il pulsante c’è solo se il server manda email.
- **Pallino Cloud**: in uno spazio condiviso ognuno sceglie il colore e la forma che vuole, anche chi è stato invitato. Li vede solo lui, su tutti i suoi dispositivi; la scelta di chi ha creato lo spazio resta quella dello spazio. Serve un server con `sync.space_looks`: con uno di prima la pagina dello spazio lo dice.
- Gli spazi hanno le forme di Android, una per colore, e due spazi non sono mai uguali.
- Una barra laterale con *Tasks*, *Notes* e gli spazi con quante cose da fare hanno; si riduce alle sole icone con **B**. Uno spazio o un progetto scelto vale sia per le task sia per le note. Sul telefono c’è una barra in basso con *Tasks* e *Notes*.
- Le task si dividono per giorno, progetto, priorità o persona, in lista o, sul computer, in una **board** che ha anche lo stato (*To do*, *In progress*, *Done*). Una task si apre di lato o al centro: lo scegli con il pulsante accanto a *Close*, e la lista resta ferma dov’è. Finché non scegli, si apre di lato solo dove c’è spazio.
- Le note stanno in ordine di quando sono state scritte, con i progetti in vista e il resto in *Filters*. Una nota si apre a pagina intera, al centro, e **Esc** torna alla sua riga nell’elenco.
- **Add** a finestra sul computer, con una riga sola: le parole che Pallino capisce si colorano, e una barra ha tutto ciò che una task può avere. Sul telefono lo stesso è un foglio dal basso, aperto dal **+**.
- La ricerca è un pulsante (o **/**, **Ctrl K**) e cerca soltanto: task, note, `#progetti` e `@persone`, nello spazio in cui sei o ovunque.
- In una nota **/** apre l’elenco dei blocchi: titoli, elenchi, codice, citazione, linea, data, task e immagine. Si filtra scrivendo, anche in italiano (`/elenco`), e si sceglie con le frecce e **Invio**, **Tab** o un clic.
- L’icona di Pallino è accanto al nome nella barra laterale, e all’inizio del percorso sul telefono.
- Un clic nel margine di una nota sbloccata mette il cursore su quella riga, invece di uscire dal testo.
- In una nota i segni Markdown compaiono anche nel paragrafo in cui selezioni del testo.
- Sotto l’ultima riga di una nota c’è spazio per scorrere oltre la fine, così non si scrive in fondo allo schermo.
- Sul computer una maniglia a sinistra del testo di una nota sposta un paragrafo, un elenco o la selezione trascinandoli.
- I numeri di un elenco numerato si aggiornano quando aggiungi, togli o sposti una voce.
- In una nota puoi ridimensionare ogni immagine con la maniglia destra o le frecce. Un doppio clic ripristina la larghezza piena.
- La didascalia di un’immagine si scrive sotto l’immagine, con *Add a caption*, ed è Markdown standard: `![didascalia](img/…)`.
- Un’immagine può stare sotto una voce di un elenco: aggiunta mentre scrivi la voce ci va da sola, **Tab** e **Shift Tab** la spostano.
- Una nota con immagini si salva in uno zip con le sue immagini nella cartella `img`, collegate dal Markdown; le immagini che questo computer non ha vengono scaricate da Pallino Cloud. Vale anche per l’export di tutte le note.
- Nell’editor delle note il tasto destro su testo selezionato o su una parola apre il menu di formattazione (grassetto, corsivo, codice, link, citazione, copia). Un clic sulla maniglia di un blocco lo seleziona e apre il suo menu: *Copy*, *Delete*.
- Il codice incollato in un blocco mantiene l’indentazione; nel codice **Tab** aggiunge un rientro e **Invio** mantiene quello della riga.

### Changed

- L’icona di una task in corso è piena a metà, dal basso, nel colore del suo spazio: in lista, sulla board e nella task aperta.
- La board parte dal centro e si allarga con le colonne; la testata resta dov’è nella lista.
- Senza niente da fare, *Tasks* mostra Pallino in un deserto vuoto; le task d’esempio non ci sono più.
- *Filters* ha l’aspetto di Add, e in Add il progetto ha l’icona **#**.
- Una nota sta in un solo progetto, come una task: in alto si leggono lo spazio e il progetto, e un clic cambia l’uno o l’altro. In un altro spazio la nota porta con sé le task collegate, e *Undo* rimette tutto com’era. Una nota che ne aveva di più mostra il primo; i suoi `#tag` restano nel testo.
- Tolto il diario: niente nota di oggi né filtro *Diary*. Le note chiamate con una data restano, con quel nome.
- Il riferimento è l’app Android di oggi (`dev`, `d819a13`), disposta per il computer. La versione di prima, con il Markdown ricco, resta al tag `markino-base`: da lì parte **Markino**, l’app per le note.
- Il titolo di una nota è la sua prima riga, finché non le dai un altro nome.
- Una nota è una pagina sola: il testo, i progetti, le task e il lucchetto. Il Markdown disegnato è quello di Android: titoli, grassetto, corsivo, codice, citazioni, elenchi, to-do, link e immagini. Tabelle, formule, diagrammi, callout ed evidenziazioni restano nel testo come sono scritti, senza perdere niente.
- Rinominare un progetto aggiorna il suo `#tag` nelle note, che così restano nel progetto. Un `#tag` tolto dal testo toglie la nota dal progetto.
- Con 10.000 task e 3.000 note, liste, filtri, raggruppamenti e ricerca rispondono più in fretta: per raggruppare o filtrare circa la metà del tempo di prima, per la prima lettera di una ricerca un quinto.
- Le gesture sul telefono non ci sono: tutto si fa con i pulsanti.
- Add, ricorrenze, abitudini, promemoria e scadenze usano solo il core Kotlin/JS condiviso con Android, caricato insieme al database e disponibile offline.
- Rimosso il tema *Fireworks*: chi lo aveva scelto trova *Pallino*.
- L’eliminazione di uno spazio chiede esplicitamente se spostare i contenuti in un altro spazio o mandarli nel cestino, con anteprima dei progetti uniti.
- In Profile, **Save name** salva nome e cognome insieme. Con Pallino Cloud richiede entrambi i campi e avvia la sincronizzazione.
- Con il lucchetto chiuso la nota resta nello stesso editor, solo in lettura: le due modalità sono identiche e il lucchetto non sposta la pagina. **Ctrl+F** cerca in tutta la nota, anche nelle parti fuori schermo, e un clic su un link lo apre.

### Removed

- **Home**, **Timeline**, **calendario**, **Focus** e **Pomodoro**: i posti sono due, *Tasks* e *Notes*.
- **Go to folder**, le cartelle e la pagina della ricerca.
- **Tidy** e le chiavi dei servizi di AI, che vengono cancellate dal browser.
- Nelle note: formule, diagrammi Mermaid, callout, tabelle da scrivere nelle celle, colori del codice, evidenziazioni ed elenchi con le lettere.
- Per il momento **i template e l’archivio**, come su Android. Le note archiviate e i template già salvati restano com’erano, qui, nei backup e nella sincronizzazione: non stanno fra le altre note, ma cercando le loro parole si trovano, e una archiviata torna fra le altre dal suo menu.
- I bookmark, il tipo lista e i luoghi (*places*).

### Security

- Aggiornati i pacchetti npm con cui l’app è fatta e costruita: nessuno ha vulnerabilità note (erano 14, 4 critiche).

### Fixed

- Una nota cambiata qui e su un altro dispositivo prima che uno dei due la inviasse tiene ciò che hanno scritto entrambi. Prima il testo più recente prendeva il posto dell’altro, che a volte non restava neanche nella cronologia.
- Entrando in uno spazio condiviso, lo spazio e ciò che contiene compaiono subito, anche se una sincronizzazione era già in corso: prima potevano volerci minuti. Vale anche per un cambiamento fatto altrove che arriva in quel momento.
- Tornando in *Tasks* o *Notes* dopo aver aperto un’altra pagina, la lista non resta più bloccata fino al ricaricamento.
- Un raggruppamento scelto subito dopo un altro non va più perso.
- Due scelte veloci di seguito sulla stessa task, o due progetti su una nota, restano entrambe. Le task aggiunte in fila non si perdono chiudendo subito la pagina.
- Nel tema scuro si leggono l’etichetta del progetto di una nota e la spunta dei to-do.
- Sul telefono **Indietro** chiude la task aperta; **Esc** da una nota torna alla sua riga.
- Una citazione lunga ha una sola linea accanto a tutte le sue righe, e il testo che va a capo resta al suo interno. Anche fra una riga e l’altra la linea non si interrompe più.
- **Alt ↓** sull’ultima riga di una nota, e **Alt ↑** sulla prima, non fanno più scorrere via la pagina.
- In una citazione **Shift Invio** e il testo incollato su più righe continuano la citazione, invece di uscirne.
- Se scrivi la stessa nota in due schede, o mentre arriva una modifica dalla sincronizzazione, restano le parole di entrambe. Prima l’ultima a salvare cancellava l’altra.
- Scrivere in una nota lunga è fluido come in una breve: un tasto non fa più rileggere tutta la nota.
- Nelle note **Ctrl Z** torna indietro di almeno mille passi, invece di cento.
- Su Firefox, un carattere composto (come **à** con il tasto dell’accento) scritto sopra più righe selezionate si annulla con un solo **Ctrl Z**. Prima il testo selezionato tornava, ma restava anche il carattere.
- La maniglia di una nota resta accanto al suo paragrafo quando il testo sopra cambia altezza, per esempio perché è arrivata un’immagine. Prima spariva da sotto il puntatore.
- I blocchi di codice conservano font, righe e spaziatura quando il cursore entra o esce dal blocco.
- Con **Invio** su una voce vuota esci dalla lista e puoi scrivere sulla stessa riga.
- Le immagini restano nella nota. Un clic le seleziona con un contorno preciso sull’immagine e nasconde il cursore di testo.
- In Add i comandi di formattazione lasciano aperta la bozza e puoi vedere e ridimensionare le immagini prima di salvare.
- Se premi **N** durante l’avvio, Add aspetta che siano pronti gli spazi e accetta il primo invio.
- Al cambio dell’ora i promemoria arrivano nell’ordine corretto. Gli avvisi della stessa task che coincidono producono una sola notifica.
- Nell’elenco delle task una scadenza con orario viene evidenziata appena superato il minuto indicato, anche se è ancora oggi.
- Una ricorrenza mensile del 31 torna al 31 dopo febbraio, anche se nel frattempo cambi il titolo.
- **Complete all** riapre le sottoattività ordinarie per il ciclo successivo. Quelle con una ricorrenza propria avanzano una volta sola.
- Add conserva l’anno quando scegli una data passata o lontana. I promemoria troppo grandi per Android restano nel titolo.
