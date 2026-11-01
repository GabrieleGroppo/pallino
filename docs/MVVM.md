# Migrazione MVVM

Base: `dev-build-56` (`ffaf640`). La migrazione procede per schermata, mantenendo l'archivio esistente come unica fonte di verità.

## Fondamenta e Search

- Modelli e `AppStore` sono in file separati.
- `AppRepositories` fornisce adapter per task, note, space e impostazioni sullo stesso `AppStore` dell'app.
  Le interfacce crescono con le schermate migrate; le operazioni continuano a usare le regole di persistenza dell'archivio.
- Il repository di Search osserva task, note, space e preferenze in un unico snapshot, così la rinumerazione
  degli space non combina risultati provenienti da versioni diverse delle raccolte.
- `SearchViewModel` espone `SearchUiState` tramite `StateFlow` e riceve `SearchAction`. Query, filtri e
  registrazione delle ricerche recenti appartengono al ViewModel. Il focus rimane nello strato Compose.
- `SearchRoute` raccoglie lo stato con `collectAsStateWithLifecycle`; `SearchScreen` riceve stato e callback.
  La factory esplicita usa i repository dell'app e il ViewModel dura quanto l'activity, preservando la ricerca
  quando si apre un risultato e si torna indietro.
- SQLite, versione del database e formato dei backup restano quelli esistenti.

Verifica del 1 novembre 2026: `testDebugUnitTest` (247 test, zero errori), `lintDebug` (zero errori) e
`assembleDebug` riusciti. Prova su Pixel 10, AVD `Pixel_10`, `emulator-5554`, Android 17, build debug
`0.14-beta`/versionCode 18 installata sopra i dati esistenti: ricerca di note e task, apertura e ritorno dai
dettagli, mantenimento dei filtri, cancellazione, riapertura di una ricerca recente e persistenza della
cronologia dopo il riavvio. Schermate ispezionate; nessun crash di Pallino durante la prova. Non sono state
create o modificate note o task. Ricerche di prova rimaste nella cronologia: `SumUp` e `Ciao`.

## Fasi successive

1. Notes, archivio, template e dettagli delle note (incluse le bozze).
2. Tasks, dettagli, filtri e ricorrenze.
3. Add e Focus.
4. Profilo, space e impostazioni.
5. Backup, notifiche, promemoria, navigazione tra space e operazioni trasversali sui repository.
6. Rimozione degli accessi diretti delle schermate ad `AppStore` e riduzione degli stati globali.
7. Room sul database esistente, in una fase separata, con test delle migrazioni e dei backup e senza
   fallback che cancellino il database.

Ogni fase richiede suite automatica e prova del flusso sul Pixel 10 prima dell'integrazione in `dev`.
