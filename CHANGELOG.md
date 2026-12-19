# Changelog

## [Unreleased]

### Added

- In Add, **Compare** mostra a che ora scatterebbero i promemoria scritti nella bozza. Il motore scelto calcola anche gli avvisi automatici e verifica le scadenze.
- In Add, **Compare** mostra anche la prossima data prevista per una task ricorrente completata in tempo. Il motore scelto calcola anche le date nel calendario e le serie.
- In Add puoi confrontare la lettura di una task in TypeScript e Kotlin/JS e scegliere quale usare nella scheda corrente. Ricaricando la pagina si torna a TypeScript.

### Changed

- In Profile, **Save name** salva nome e cognome insieme. Con Pallino Cloud richiede entrambi i campi e avvia la sincronizzazione.

### Fixed

- Se premi **N** durante l’avvio, Add aspetta che siano pronti gli spazi e accetta il primo invio.
- Al cambio dell’ora i promemoria arrivano nell’ordine corretto. Gli avvisi della stessa task che coincidono producono una sola notifica.
- Nell’elenco delle task una scadenza con orario viene evidenziata appena superato il minuto indicato, anche se è ancora oggi.
- Una ricorrenza mensile del 31 torna al 31 dopo febbraio, anche se nel frattempo cambi il titolo.
- **Complete all** riapre le sottoattività ordinarie per il ciclo successivo. Quelle con una ricorrenza propria avanzano una volta sola.
- Il calendario mostra le ripetizioni anche quando la prima data risale a molti anni fa. Una serie in ritardo appare azzerata e conserva il record.
- Add conserva l’anno quando scegli una data passata o lontana. I promemoria troppo grandi per Android restano nel titolo.
