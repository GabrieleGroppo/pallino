# Changelog

## [Unreleased]

### Added

- In Add, **Compare** mostra anche la prossima data prevista per una task ricorrente completata in tempo. Il motore scelto calcola anche le date nel calendario e le serie.
- In Add puoi confrontare la lettura di una task in TypeScript e Kotlin/JS e scegliere quale usare nella scheda corrente. Ricaricando la pagina si torna a TypeScript.

### Changed

- In Profile, **Save name** salva nome e cognome insieme. Con Pallino Cloud richiede entrambi i campi e avvia la sincronizzazione.

### Fixed

- Una ricorrenza mensile del 31 torna al 31 dopo febbraio, anche se nel frattempo cambi il titolo.
- **Complete all** riapre le sottoattività ordinarie per il ciclo successivo. Quelle con una ricorrenza propria avanzano una volta sola.
- Il calendario mostra le ripetizioni anche quando la prima data risale a molti anni fa. Una serie in ritardo appare azzerata e conserva il record.
- Add conserva l’anno quando scegli una data passata o lontana. I promemoria troppo grandi per Android restano nel titolo.
