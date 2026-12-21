# Bug e stranezze

Giro di test del 2026-11-04 sull'app locale, partendo da un'installazione pulita, AI e Cloud esclusi.
Build `0.14-beta` (build 18) debug, commit `d63a601`, emulatore AVD `Pixel_10`, Android 17.

Il giro si è fermato a circa due terzi: quello che manca è in fondo. Ogni voce è stata riprodotta sul dispositivo,
tranne quelle segnate *dal codice*, che vengono solo dalla lettura dei sorgenti.

## Interfaccia a cartelle (dal 2026-12-21)

Quello che resta aperto dopo il passaggio al percorso (`~ / tasks / University`) su `feature/filesystem-ui`. Build
`0.29.0` debug, commit `ade46ba`, emulatore AVD `Pixel_10a`, tema chiaro e scuro, tre spazi di esempio.

**Da correggere prima di unire a `dev`**

- **C1. Task doppie in Home.** Con *Focus* e *Overdue* accesi la stessa task compare in entrambe le sezioni ("Submit
  Machine Learning assignment"). *Overdue* esclude solo quelle di oggi (`HomeViewModel.state`). Direzione: togliere da
  *Overdue* quelle che Focus mostra già.
- **C11. Due conti diversi in Home.** Pallino dice "11 tasks overdue", la lista *Overdue* 14: Focus lascia fuori le task
  assegnate ad altri e quelle con sotto-task aperte (`FocusViewModel.uiState`), Home le conta tutte. Da decidere insieme
  a C1 quale regola vale per entrambe.
- **C2. "Back to Focus" nel Pomodoro.** Il pulsante in alto ha ancora questa etichetta per TalkBack
  (`PomodoroScreen.kt:152`), ma ora torna alla pagina da cui si è aperto `~/pomodoro`.
- **C3. Documentazione indietro.** `docs/FEATURES.md` descrive ancora il menù laterale con ☰ (righe 687–743), le note
  fissate (503–592) e i *Bookmarks* (66, 550–554, 709). Nel README le immagini sono della 0.27.0: quella di Notes dice
  "pinned ones on top" e quella degli spazi mostra il menù laterale.

**Da decidere**

- **C4. Il percorso non sembra toccabile.** Si cambia cartella toccandolo o tirando giù la pagina, ma tolta la matita
  niente lo dice, tranne "Go to folder…" in Home.
- **C5. È lontano dal pollice.** Attenuato: tirando giù da qualsiasi punto della pagina il percorso si apre in basso.
  Provato anche fisso in basso al posto della barra: scartato per ora, perché la parte alta della pagina restava senza
  testata.
- **C6. `~` e `>` sono da terminale.** Chiari per chi lo usa, da verificare con chi non lo usa.
- **C7. "Inbox" e "Loose".** In Tasks "Inbox" è il gruppo delle task senza data (`TasksScreen.kt:291`), mentre "Loose" è
  la cartella di ciò che non ha un progetto. Due nomi vicini per cose diverse.

**Da allineare con il web**

- **C8. Pin delle note.** Tolti dall'app, ma il campo `pinned` resta nel database, nei backup e nel sync, perché il web
  lo usa ancora. Va tolto insieme: app, web e protocollo.
- **C9. Titolo di una nota.** Sul web segue il primo `# H1`, qui la prima riga (`NoteTitle.kt`).

**Da provare**

- Testo ingrandito, tablet e schermi larghi, TalkBack, molti spazi e progetti, nomi molto lunghi.
- L'aggiornamento dalla 0.29.0 pubblicata con dati veri, compresa la barra già personalizzata.

**Strumenti**

- **C10. AVD sbagliato nelle istruzioni.** `AGENTS.md` e `.claude/skills/test-devices/SKILL.md` indicano `Pixel_10`, ma
  l'AVD su questo PC si chiama `Pixel_10a`.

## Bloccante

### B1. Un orario impossibile rende l'app inapribile

**Risolto** il 2026-11-06. `timeOf` non legge più i minuti che non esistono, quindi chi ha già il dato salvato torna ad
aprire l'app e vede la task con la sua etichetta (`5:75 PM`), da correggere con il selettore dell'ora. Anche quello
andava in crash (`hourMinute` in `TaskEditor.kt`, non segnalato qui sotto): ora usa `timeOf`, e si apre sulle 9:00. Il
parser accetta solo ore e minuti che esistono: `17:75` resta nel titolo, come già `alle 25` e i promemoria. Un backup con
un orario così si importa e non dà problemi, con l'etichetta visibile. Provato sull'emulatore installando la correzione
sopra un database con il dato rotto. Resta D14, che è un'altra cosa: lì non è un crash ma un promemoria perso.

Scrivendo `Badtime today 17:75` su Add l'app va in crash al salvataggio e poi a ogni avvio (4 crash su 4 aperture):
`DateTimeException: Invalid value for MinuteOfHour (valid values 0 - 59): 75`. Si esce solo cancellando i dati, e i
backup automatici non sono raggiungibili perché stanno dentro l'app.

- **Anche da backup:** stesso blocco importando un `.json` con una task con `"time": "17:75 PM"` e un giorno. L'import
  non controlla il valore.
- **Scadenza:** `by today 17:75` manda in crash l'app aprendo Focus (`Focus.kt:107`), ma l'app si riapre.
  *Dal codice:* `by friday 17:75` dovrebbe fare lo stesso il venerdì.
- **Causa:** `TaskLanguage.kt:85` accetta qualsiasi `\d{1,2}:\d{2}`, e `timeOf` (`Reminders.kt:96`) chiama
  `LocalTime.of` senza controlli, dentro `watchReminders` (`PallinoApp.kt:72`), che gira a ogni avvio.
- **Correzione:** servono entrambe. `timeOf` deve restituire `null` se l'orario non è valido, il che sblocca anche chi
  ha già il dato salvato, e il parser deve rifiutare l'orario.

## Dati salvati male senza avviso

Con il parser condiviso di Add i casi D1–D14 qui sotto sono coperti dal
[contratto comune](../core/contracts/add.json) e dai test di Add. La tabella riporta i risultati storici
della build indicata in apertura. Il controllo automatico confronta i dati letti dal parser.

| # | Scritto su Add | Risultato |
|---|---|---|
| D1 | `Pay 31/02`, `Pay 32/13` | data **oggi**: quella scritta viene persa |
| D2 | `Pay 31/12/2026` | 31 dicembre, ma il titolo diventa `Pay /2026` |
| D3 | `Pay rent 12/31/2026` | **oggi**, titolo `Pay rent /2026` |
| D4 | `Meet tomorrow at 25:00` | **risolto con B1**: resta nel titolo |
| D5 | `Meet today at 24:00` | **risolto con B1**: resta nel titolo |
| D6 | `Meet today at 13pm` | diventa l'1:00 PM |
| D7 | `email a@b.com about invoice` | titolo `Email a .com about invoice`, assegnata a "B" |
| D8 | `Hand in homework`, `Scrivere in inglese` | "in" diventa un luogo: `Hand` + Homework, `Scrivere` + Inglese |
| D9 | `Check in at 18` | titolo `Check 18`, luogo "At" |
| D10 | `Task at the` | luogo "The" |
| D11 | `Pay rent next monday` | data giusta, ma "next" resta nel titolo |
| D12 | `Task by friday by monday` | titolo `Task by`, giorno lunedì, scadenza venerdì |
| D13 | `Overdue thing 01/11` (il 4 novembre) | anno prossimo, mostrato "Mon 1 Nov" senza anno: sembra un giorno sbagliato |
| D14 | `BadRem ;18:75` | il promemoria sparisce senza avviso |

D8–D10 sono della stessa famiglia di "in the morning", già tra i non risolti in `docs/BETA.md`.

**Non riconosciuti**, restano nel titolo: `Dec 25`, `25 dicembre`, `on the 15th`, `Meet at 5` (mentre `alle 5`
funziona). Vanno decisi: FEATURES.md non li promette.

## Ricerca

- **S1. Una sola lettera mostra tutto.** `a`, `x`, `1`, `%`, `_`, `'` e `1.` restituiscono tutte le task: senza parole
  valide il filtro non esclude nulla (`Search.kt:66`, le parole di un carattere vengono scartate).
- **S2. Il nome di uno spazio viene cercato come sottostringa** (`Search.kt:47`). Con uno spazio "Art", cercare `party`
  passa da solo ad Art e dice "Nothing found", anche se "Party prep" esiste in Personal.
- **S3. *Dal codice:*** cercare "deadline" o "due" dovrebbe nascondere tutte le note (`Search.kt:57`, `Search.kt:72`),
  e una ricerca fatta solo di parole escluse (`STOP`) dovrebbe mostrare tutto come in S1.
- **S4.** Su un'app vuota "Try asking" cita "the thesis" e "Rotaract", che lì non esistono.

## Interfaccia

- **U1. Nuovo progetto sotto la tastiera.** Nelle impostazioni dello spazio il campo resta a metà sotto la tastiera, e
  l'avviso di nome già usato non si vede mentre si scrive, come dice FEATURES.md: arriva solo con Invio.
- **U2. Conteggio delle note.** Il Profilo dice 3 note dove Notes ne mostra 2, e poi 4 contro 3. Quasi certamente conta
  anche i template.
- **U3. Durata `Other…`.** Scrivendo 00:00 e premendo *Set* la task ottiene 45 min.
- **U4. Titolo vuoto.** Nell'editor della task, *Save* con il titolo vuoto chiude e tiene il vecchio, senza dire nulla.
- **U5. Intervallo fuori range.** Con `9999` in *Repeat every* il messaggio è giusto, ma se il campo è fuori schermo
  *Save* sembra non fare nulla.
- **U6. Chip doppi.** Con `;1h` sopra la tastiera compaiono sia `✓ 1 h before` sia `🔔 1 h before`.
- **U7. Preview.** Non mostra un progetto nuovo (`&onlyproject` dà solo "Untitled task").
- **U8. Undo in Tasks.** La lista si sposta quando la riga torna: la riga può finire verso l'intestazione e il gesto
  successivo può colpire un'altra task (è successo durante il test).
- **U9. Dialoghi senza Cancel.** Completare o eliminare una task con subtask offre solo le due azioni.
- **U10. Testo di eliminazione.** "The note is removed from this phone" è impreciso: la nota va nel cestino, con Undo.
- **U11. Contrasto.** I suggerimenti `@date` e `@datetime`, viola su arancione, si leggono male.
- **U12. Titolo ripetuto.** Con `# Titolo` come prima riga e titolo vuoto, la scheda mostra lo stesso testo due volte.
- **U13. Impostazioni: in alto non resta niente quando la pagina scorre** (segnalato il 2026-11-05). Scorrendo verso
  il basso, foto, nome e conteggi salgono e spariscono: sopra il foglio resta solo Back, su una fascia vuota, senza
  niente che dica dove si è, e sta male. *Dal codice:* la parte che sale è `collapsible` (`ProfileScreen.kt`,
  `ui/common/CollapsingHeader.kt`); sotto Back restano lo `spacedBy(16.dp)` e i 24dp di margine anche a parte chiusa.
  La pagina dello spazio (`SpaceScreen.kt`) è fatta allo stesso modo. Direzione: a parte chiusa, accanto a Back una
  riga compatta (foto piccola e nome) e la fascia senza vuoto.

## Import

- **I1.** Un backup con `version: 999` si importa senza avvisare che viene da una versione più nuova.
- **I2.** Il dialogo scrive "1 tasks and 0 notes" e "1 notes": manca il singolare.

## Strumenti di test

- **T1. `scripts/device.py crashes` nascondeva i crash: risolto** il 2026-11-06. Ha risposto "no crashes" subito dopo il
  crash di B1: leggeva le ultime 4000 righe del log, che `uiautomator` riempie. Ora legge `logcat -b crash`.

## Provato, senza problemi

- **Add:** benvenuto (nome vuoto rifiutato, apostrofi), Clear con Undo, Preview, parser italiano sui casi normali.
- **Note:** Markdown, to-do, pin, *Save as template*, eliminazione con Undo.
- **Liste:** rientri, trascinamento dalla maniglia nella pagina della lista, stile, spunte, *Clear done* con Undo.
- **Task:** subtask (associa, completa tutte, elimina tutte, con Undo), habit con Undo, swipe e soglie (colpetti e
  diagonali non fanno niente), Focus e Review.
- **Spazi:** nome vuoto o doppio rifiutato, limite di 5 spazi e 10 progetti, eliminazione con spostamento, cestino e
  Restore.
- **Backup:** esportare e reimportare lo stesso file non duplica nulla; 6 file corrotti (spazzatura, vuoto, troncato,
  JSON estraneo, array, binario) rifiutati con un messaggio chiaro.
- **Import ostili:** nessun crash con priorità fuori scala, task genitore di se stessa, cicli di subtask, collegamenti
  rotti e spazi inesistenti. Non è stato controllato come appaiono tutti questi dati.

## Da provare

- **Notifiche:** arrivo reale e azioni, riepiloghi, permessi negati, cambio di giorno.
- **Dati:** ripristino dei backup automatici, *Erase all data*, import di `.md`, `.pallino` e `.zip`, export delle note.
- **Volumi e testo:** 3000 task e 800 note, Unicode, emoji, RTL, testi molto lunghi.
- **Altri backup alterati:** date e ripetizioni non valide, ID duplicati, campi nulli, palette fuori scala, 25 spazi.
- **Funzioni:** filtri, archivio, uso dei template e `@template`, note simili e unione, estrazione con le regole, persone
  e ruoli, luoghi noti, voce.
- **Aspetto:** temi, Low colour, barra di navigazione, quick toggles, Labs.
- **Sistema:** rotazione, chiusura del processo da parte del sistema, bozze in Add.
