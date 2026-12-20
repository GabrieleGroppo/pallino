# Changelog

## [Unreleased]

### Added

- Nell’editor delle note il tasto destro su testo selezionato o su una parola apre il menu di formattazione (evidenziazione, stili, link, citazione, callout, copia).
- In Live puoi ridimensionare ogni immagine con la maniglia destra o le frecce. Un doppio clic ripristina la larghezza piena.
- In Notes, *All projects* di uno spazio mostra l’Inbox e i progetti come cartelle, con il numero di note e i primi titoli. Dal menu ⋯ scegli **Show all notes** o **Show as folders**.
- In Add, `tt` seguito da spazio nel testo di una nota di una riga la trasforma in task; **Backspace** subito dopo la riporta a nota.
- Il percorso sopra una nota (*Spazio › Progetto › nota*) è navigabile: lo spazio apre le sue cartelle, il progetto le sue note.

### Changed

- Le note si aprono sempre a pagina intera. La barra di formattazione raccoglie i comandi meno frequenti nel menu ⋯.
- Add, ricorrenze, abitudini, promemoria e scadenze usano solo il core Kotlin/JS condiviso con Android, caricato insieme al database e disponibile offline. Il parser TypeScript, il selettore del motore e **Compare** sono stati rimossi. Tidy resta in TypeScript.
- Rimossi i bookmark e il tipo lista: Add crea task e note (`tt`, `nn`) e Notes non ha più schede per tipo. I filtri *Pinned* e *With unchecked items* stanno nel pannello *Filters*.
- I filtri salvati si salvano, si rinominano e si eliminano dal pannello *Filters*. Sopra l’elenco restano come chip da applicare.
- La vista delle task (*List*, *Board*, *Calendar*, *Timeline*) si sceglie dal menu ⋯ della testata.
- Sul telefono la barra in alto resta fissa, con titolo e sottotitolo, come nell’app Android.
- Mentre scrivi un callout in Live vedi i suoi `>` allineati, senza icona; un callout richiudibile mantiene il pulsante per aprirlo e chiuderlo a fine riga.
- L’editor delle note in Add è lo stesso della pagina della nota, con la stessa barra: anche lì si aprono il pannello delle tabelle e quello delle liste.
- L’eliminazione di uno spazio chiede esplicitamente se spostare i contenuti in un altro spazio o mandarli nel cestino, con anteprima dei progetti uniti.
- Rimossi i luoghi (*places*) da Add, dalle task e da Tidy.
- Con il lucchetto chiuso le maniglie e i contatori delle liste restano nascosti, lasciando le caselle di spunta cliccabili.
- In Profile, **Save name** salva nome e cognome insieme. Con Pallino Cloud richiede entrambi i campi e avvia la sincronizzazione.
- Con il lucchetto chiuso la nota resta nello stesso editor, solo in lettura: le due modalità sono identiche e il lucchetto non sposta la pagina. **Ctrl+F** cerca in tutta la nota, anche nelle parti fuori schermo, e un clic su un link lo apre.
- Le note hanno un testo un po’ più piccolo, titoli più distinti e più spazio tra i blocchi. Le righe vuote sono basse e il secondo livello di un elenco ha un cerchio vuoto.

### Fixed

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
