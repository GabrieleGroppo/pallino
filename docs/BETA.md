# Pallino: verso la prima beta offline

Stato alla versione **0.13-beta**. La beta è *offline*: niente account, niente server, niente permesso di
rete. Tutto sta nel database SQLite del telefono, e si esporta o importa a mano.

Questo documento elenca cosa manca, in ordine di priorità. Va ricontrollato a mano sul telefono:
le schermate sono verificate su un simulatore desktop, ma gesti, tastiera, vibrazione, file picker e
menu vanno provati sul dispositivo.

## Cosa c'è già

- **Add**: linguaggio naturale (`tomorrow 5pm`, `by fri`, `!!!`, `#tag`, `&progetto`, `@nome`, `at luogo`, `domani sera`
  con le ore delle parti del giorno scelte nel Profilo),
  suggerimenti inline per progetti (`&`) e luoghi noti (`at `), solo due tile (Preview e Project,
  disattivabili), spazi con swipe o pallini (con vibrazione). Sotto il testo nessuna spiegazione fissa: solo i chip di
  ciò che è stato capito e, se serve, il suggerimento "Looks like a note / task".
- **Known locations** nel Profilo: luoghi anche di più parole ("Main library") riconosciuti dopo `at`,
  proposti nell'editor della task, inclusi nel backup.
- **Task**: modifica completa, subtask a due livelli per associazione, collegamento a una nota, progetto.
- **Note**: Markdown con preview, `#tag` che restano nel testo (tre al massimo, anche per liste e task), `&progetto` che sposta la nota nel progetto, note simili e unione,
  estrazione di task, export `.md` / `.zip`, archivio (database v12).
- **Spazi**: creazione, colore, prompt, progetti, eliminazione (con spostamento o cancellazione del contenuto).
- **Focus**: classifica a regole (priorità, date, scadenze, prompt dello spazio) e Review today.
- **Promemoria e notifiche**: `;` per scriverli, uno all'ora della task di default, notifiche con Fatta / Tra 1 h / Domani,
  allarmi esatti (se permessi) ripristinati dopo riavvio, aggiornamento, cambio d'ora o fuso; riepilogo del mattino
  (spento di default) con le task di oggi, quelle in ritardo e le scadenze.
- **Aspetto**: tema scuro (System / Light / Dark nel Profilo), modalità Low colour, logo e colore beige dell'app.
- **Dati**: backup `.json` completo, import di backup / `.md` / `.zip`, Erase all data, preferenze nel DB,
  migrazioni del database testate da v2 a v6.
- **Test**: 42 test JVM/Robolectric (parser, database, backup, spazi, subtask); CI su GitHub che fa build e test.

## Da fare prima della beta (bloccanti)

| # | Cosa | Perché | Note |
|---|------|--------|------|
| 1 | ~~**Firma di release vera**~~ | | **Fatto**: chiave di release fuori dal repo (`~/.android/pallino-release.jks`) e nei secret di GitHub; ogni push su `main` pubblica una Release privata con l'APK firmato. Chi aveva una build firmata con la chiave di debug deve disinstallarla una volta (prima *Export backup*, poi *Import*). |
| 2 | ~~**Voce reale o niente microfono**~~ | | **Fatto**: riconoscitore di Android (sul telefono quando la lingua è scaricata), dettato preso alla lettera e diviso in task; provato sull'emulatore con il microfono del PC. |
| 3 | ~~**Assegnatari veri**~~ | | **Fatto**: niente più persone fisse nel codice; ogni spazio ha le sue (*People* nelle impostazioni, o `@nome`), e una task salva il nome intero (database v11). |
| 4 | ~~**Notifiche locali** per orari e scadenze~~ | | **Fatto**: promemoria (`;` e all'ora della task) e riepilogo del mattino con le scadenze di oggi e domani. Restano nel backlog le notifiche a tutto schermo. |
| 5 | **Lingua** | L'interfaccia è in inglese. | **Parser fatto**: date, ore, scadenze, luoghi e promemoria anche in italiano (serve al dettato). Resta da spostare i testi in `strings.xml` e tradurli. |
| 6 | ~~**Backup automatico locale**~~ | | **Fatto** (in parte): un backup `.json` al giorno nei file dell'app, gli ultimi 7, disattivabile, ripristinabile dal Profilo. Resta da fare la copia in una cartella scelta dall'utente (Storage Access Framework, per esempio su Drive), che sopravvive a una disinstallazione. `android:allowBackup="true"` è ancora da decidere. |
| 7 | ~~**Annulla per le azioni distruttive**~~ | | **Fatto**: cestino di 30 giorni (tabella `trash`, DB v9) per task, sottotask, note, note unite, progetti e spazi, con i legami di ciò che resta; *Undo* sul toast per 6 secondi, Profilo → *Data* → *Trash* per il resto. |
| 8 | **Prova su dispositivo dei punti nuovi** | La UI con la tastiera (quick toggles, suggerimenti `&`, menu che non chiudono la tastiera) e i pallini con vibrazione non sono verificabili sul simulatore. | Checklist manuale qui sotto. |

## Importanti, subito dopo

- **Task ricorrenti** ("ogni lunedì"), anche per le abitudini.
- **Scrittura per riga nel database** invece di riscrivere tutta la tabella a ogni modifica: va bene per
  centinaia di elementi, non per migliaia, e pesa sulla batteria.
- **Task completate**: archivio o "Clear completed"; oggi restano per sempre nella lista.
- **Condividi verso Pallino**: ricevere testo da altre app (`ACTION_SEND`) come task o nota.
- **Onboarding della sintassi**: dopo il benvenuto, una schermata breve su `!!!`, `#`, `&`, `by`.
- **Ricerca**: "Ask" risponde con regole fisse; per la beta va detto chiaramente o limitato alla ricerca testuale.
- **Focus**: dire nell'interfaccia che la classifica è a regole (non un'AI).
- **Accessibilità**: TalkBack su tutte le schermate, target da 48dp, contrasto dei testi chiari sul colore.
- **Test strumentali** (Compose UI test sul telefono) per Add, Tasks e Note.
- **Crash e log locali**: senza rete, almeno un registro esportabile insieme al backup.

## Fuori dalla beta offline

- Pallino Cloud oltre al profilo (sync dei dati, spazi condivisi, push e cron); la modalità riunione è nel backlog.
- AI vera: prompt dello spazio letto da un modello, Focus con l'AI, Ask semantico, chat; Gemini Nano sul Pixel 10a.
- UUID per le task, `updatedAt`/`deletedAt`, outbox: le basi per la sync.
- Export giornaliero su Google Drive.

## Bug segnalati

| # | Bug | Dove | Note |
|---|-----|------|------|
| B1 | Si possono dare a due spazi lo stesso nome (anche con maiuscole diverse). | Pagina dello spazio (nome), *New space* nel Profilo | **Risolto.** Un nome già usato (confronto senza maiuscole e spazi ai lati) viene rifiutato: la pagina dello spazio lo dice mentre si scrive e, a fine modifica, torna al nome salvato con un avviso. Il nome si salva a fine modifica, non a ogni lettera (prima, scrivendo "Personal" restava salvato "Persona"). *New space* prende un nome libero ("New space 2"); spazi con lo stesso nome già nel database o in un backup vengono numerati all'apertura. |
| B2 | Con l'app aperta oltre la mezzanotte, il primo salvataggio spostava tutte le date un giorno avanti. | Ovunque si salvi una task | **Risolto.** Le date in memoria sono "giorni da oggi" contati dal giorno del caricamento, ma il database le riconverte con la data del salvataggio. Ora lo store sposta i giorni quando la data cambia (`AppStore.keepDates`), prima di salvare e quando l'app torna sullo schermo. Era necessario per le notifiche, che tengono vivo il processo e salvano anche il giorno dopo. |
| B3 | Importare un backup (anche la demo o un file da un'altra app) cancellava tutte le task e le note del telefono. | Profilo → *Import*, benvenuto | **Risolto.** Un backup importato si aggiunge (`AppStore.importBackup`): spazi e progetti si uniscono per nome, task e note già uguali non si duplicano, le preferenze restano (dal benvenuto arrivano con il backup). Solo il ripristino di un *Automatic backup* sostituisce ancora tutto, perché torna a quel giorno. |
| B4 | Si potevano avere due progetti con lo stesso nome nello stesso spazio. | Impostazioni dello spazio (rinomina), eliminazione di uno spazio spostandone il contenuto, cestino | **Risolto.** Il nome è unico nello spazio, confrontato come lo legge `&` (`sameProjectName`): rinominare con un nome già usato è rifiutato (il dialogo lo dice e *Save* è spento), e il campo *New project* lo dice mentre si scrive. `AppStore.addProject` restituisce quello che c'è già. Progetti con lo stesso nome già nel database, in un backup, spostati da uno spazio eliminato o tornati dal cestino diventano uno, con le task e le note di tutti. |
| B5 | Gli swipe sulle task scattavano senza volerlo. | Tasks | **Risolto.** `SwipeToDismissBox` faceva partire l'azione anche con un colpetto veloce (soglia di velocità molto bassa), e prendeva anche i trascinamenti in diagonale. Ora `SwipeRow` è scritta apposta: la riga si muove solo con un trascinamento ben orizzontale (almeno il doppio in orizzontale che in verticale), conta solo la distanza (40% della larghezza, non la velocità) e una vibrazione dice quando lasciando parte l'azione. |
| B6 | La build 48 (orario delle scadenze) si chiudeva all'avvio su un telefono che aveva avuto una build tra la 45 e la 47 (archivio delle note). | Avvio | **Risolto** (database v13). I due branch avevano chiamato v12 due cambi diversi: il telefono era già a v12, la colonna `deadline_time` non veniva aggiunta e leggere le task falliva. La v13 aggiunge tutte e due le colonne, qualunque v12 ci fosse, e una tabella riscritta tiene le colonne che la build non conosce (una nota archiviata resta archiviata per le build che hanno l'archivio). |

## Giro di controllo (0.13)

Rilettura del codice delle parti toccate di recente, Android lint (0 errori, 11 avvisi), test.

**Corretto in questo giro**

- Un `&amp;` (o un'altra entità HTML) in un Markdown importato o incollato creava un progetto "Amp" e
  spariva dal testo: ora `&parola;` non è un progetto.
- Dopo `at ` non comparivano suggerimenti finché non si scriveva una lettera: ora compaiono subito tutti
  i luoghi noti.
- I pallini degli spazi non erano usabili con TalkBack: ora hanno l'azione "Next space".
- "Erase all data" diceva di cancellare solo task, note e preferenze: cancella anche spazi, progetti e luoghi,
  e ora lo dice.

**Non risolto, con il motivo**

| Cosa | Perché non ora |
|------|----------------|
| Microfono simulato | La scelta (riconoscimento vocale di Android o Whisper sul telefono) va fatta con l'integrazione dell'AI locale, che è il prossimo passo. |
| Notifiche locali e a tutto schermo | Funzione grande (permessi, pianificazione, impostazioni): è nel backlog come blocco a sé. |
| Solo inglese (interfaccia e parser) | Tocca tutti i testi: conviene farlo quando l'interfaccia è stabile, in un passaggio unico. |
| `targetSdk 35` (lint *OldTargetApi*) | Google Play chiede un target recente per le nuove app; aggiornare a 36 richiede la piattaforma nuova e un giro di prove: da fare prima di pubblicare, non per l'APK di prova. |
| Firma con la chiave di debug | Serve un keystore che resti solo tuo (fuori dal repo, nei secret della CI): lo devi creare tu. |
| Ogni modifica riscrive tutta la tabella | Va bene per centinaia di elementi; le scritture per riga vanno fatte insieme alle basi della sync (`updatedAt`, outbox), altrimenti si rifà due volte. |
| "in the morning" diventa il luogo "Morning" | Senza luoghi noti il parser prende una parola dopo *at/in*. I luoghi noti riducono il problema; distinguere bene luoghi e frasi è un buon compito per l'AI locale. |
| Luoghi legati al Wi-Fi | Servono i permessi di posizione e di stato Wi-Fi, e costa batteria: è fuori da una beta offline senza permessi. |
| La ricerca non filtra per progetto o luogo | Piccolo, ma la ricerca andrà rifatta con l'AI locale (ricerca semantica): meglio non investire ora sulle regole. |
| `android:allowBackup="true"` | Android copia i dati dell'app sul Google Drive dell'utente: è una scelta (utile, ma "offline" va spiegato). Da decidere. |
| Spazi indicati per posizione, task con id numerici | Per un solo telefono va bene; per la sync servono UUID. Rimandato alla sync. |

## Checklist manuale sul telefono (0.13)

- [ ] Add, task: scrivere, aprire Project **dalla riga sopra la tastiera**: la tastiera resta su, il menu non salta.
- [ ] Add: scrivere `&` → compaiono i progetti; scegliere uno; scrivere `&nuovo` e salvare → nasce il progetto.
- [ ] Add, note: `&progetto` nel testo → la nota finisce nel progetto e la parola sparisce dal testo.
- [ ] Pallini a destra: tap e trascinamento cambiano spazio con una vibrazione per cambio; lo swipe sullo sfondo non scatta insieme.
- [ ] Profilo → Quick toggles: spegnere i tre interruttori uno per volta.
- [ ] Pagina task: *Make it a subtask of…*, *Change*, *Remove*; dal genitore *Attach a task as subtask*.
- [ ] Eliminare una nota (conferma), uno spazio pieno spostando il contenuto, uno spazio pieno eliminando tutto.
- [ ] Aggiornamento da 0.11 senza perdere dati; backup e ripristino.
- [ ] `!!!` / `!!` / `!` riconosciuti, `Ciao!` no.
- [ ] Add mostra solo Preview e Project; dal Profilo si spengono sotto il testo e sopra la tastiera.
- [ ] Add, Shortcuts: tirare su lo spazio sopra la barra mostra tutte le tile, giù le nasconde; Date, Priority, Tags…
  scrivono nel testo e la tile si accende; in una nota To-do mette il cursore sulla riga nuova; dal Profilo si spengono.
- [ ] Profilo → Quick toggle order: spostare Priority in cima → l'anteprima e la prima riga di Add (Task) cambiano.
- [ ] Pagina della nota: sotto il testo una sola riga (progetto con menu per primo a sinistra, ✦ AI, N tasks;
  Edit/Preview solo icona); con molti chip la riga scorre di lato, progetto compreso, e Edit/Preview resta fermo a
  destra. In Edit, con la tastiera aperta, la riga sopra ha AI e N tasks (nota) o Checks/Bullets, Indent, Outdent
  (lista), tutti toccabili; in basso progetto (e per una lista AI) e l'occhio di Preview.
- [ ] Menu ✦ AI: *Extract tasks* apre le proposte; *Merge…* dice quante note simili ci sono e apre il foglio *Merge with*
  (tutte, dalla più simile, con l'inizio del testo, *Created …* per le note nuove, % e *Open*; scorre se sono tante);
  senza note simili *Merge* è spento. Toccata una
  nota, il foglio dell'unione (con *Open* per l'altra). Nella pagina non c'è più la sezione *Similar notes*.
- [ ] Unire due liste: il risultato ha un solo titolo (quello tenuto), gli elementi dell'altra in fondo ai suoi, nessun
  `## titolo` in mezzo, le spuntate in fondo.
- [ ] Tre tag al massimo: in Add `#a #b #c #d` dà "#a +2" e una task con tre tag; in una nota con tre tag un `#quarto`
  scritto non compare in trasparenza ed esce dal testo al salvataggio; nell'editor della task *Tags* diventa rosso oltre
  il terzo e salva i primi tre.
- [ ] Cursore a inizio riga: toccando il margine sinistro accanto a una riga (Add, task e nota; pagina della nota, titolo e
  testo) il cursore va prima della prima lettera.
- [ ] Add, nota: titolo vuoto → in trasparenza il titolo preso dal testo (25 caratteri al più, con "…"); salvando, la
  nota ha quel titolo. Un titolo scritto resta com'è; Invio nel titolo porta al testo.
- [ ] Nota con titolo vuoto e `# Riunione` nel testo (anche non in cima) → il titolo è "Riunione", intero anche se lungo.
  Riaprendo la nota e cambiando `# Riunione` in `# Riunione di lunedì` il titolo cambia con lui (il campo resta vuoto, in
  trasparenza); un titolo scritto non cambia più; svuotato torna a seguire il testo.
- [ ] Nota con titolo vuoto e `# Riunione` nel testo (in cima o più in basso): la scheda in Notes e la pagina (Preview)
  mostrano "Riunione" solo come titolo, non di nuovo nel testo; in Edit `# Riunione` è nel testo. Con un titolo scritto
  il testo si vede tutto.
- [ ] Export `.md` (menu ⋯ della nota): titolo scritto e testo senza `# titolo` → `# Titolo` in cima; titolo scritto e
  testo con un suo `# titolo` → solo quello; titolo preso dal testo → il testo così com'è. Reimportando il file
  il titolo torna com'era.
- [ ] Add vuoto (task e nota): sotto il testo non c'è più la spiegazione dei comandi e del Markdown.
- [ ] Add con testo (task, poi nota con titolo e progetto): *Clear* svuota tutto; *Undo* sul toast rimette tutto com'era;
  durante l'ascolto c'è solo *Cancel*.
- [ ] Aggiornamento da una build di prima (Room 6 → 7, la data delle note): le note restano tutte, senza data; una nota
  nuova ha *Created …* nel foglio *Merge with*.
- [ ] Aggiornamento dalla build 35 (database v9 → v10, il tipo delle note): task e note restano tutte; poi installare una
  build di prova da un branch e tornare alla release: l'app si apre lo stesso.
- [ ] Add → *List*: tre elementi con Invio, *Indent* sul secondo, *Outdent* su un sotto-elemento vuoto; *Style* cambia
  caselle ↔ puntini; trascinare un elemento dalla maniglia (con i suoi sotto-elementi); salvare: in Notes è una lista.
- [ ] Backspace su un elemento vuoto con la tastiera del telefono (Gboard): l'elemento si toglie.
- [ ] Lista nella sua pagina: Edit mostra gli elementi; *Bullets*/*Checks*, *Indent*, *Outdent* in una riga loro sopra
  quella in fondo, tutti e tre toccabili anche con un progetto scelto e la tastiera aperta;
  spuntare porta in fondo (con i sotto-elementi); *Clear done* e *Undo*; in Notes "1/3" solo per le liste a caselle.
- [ ] *Extract tasks* su una lista con un sotto-elemento: nel foglio è rientrato; creato, è subtask della task sopra;
  togliendo la spunta al genitore nel foglio, diventa una task a sé.
- [ ] Dopo averle create, aggiungere alla lista un sotto-elemento sotto quello già diventato task ed estrarre di nuovo:
  si propone solo il nuovo, *Subtask of …* la task esistente; creato, è suo sottotask.
- [ ] Aggiornamento dalla build precedente (database Room v1 → v2): task, note e liste restano tutte.
- [ ] Nota con "Ogni giorno alle 8 prendere la medicina": estrarre e creare; estrarre di nuovo → nessuna proposta;
  cambiare in "alle 9" ed estrarre → *Update · Planned: … 8:00 AM → … 9:00 AM*; *Update 1 task* → la task ha le 9.
- [ ] Persone (database v11): impostazioni di uno spazio → *People* → aggiungere "Anna Maria", rinominarla, toglierla e
  *Undo*; su Add `Chiamare @anna` → anteprima "Anna Maria"; `@paolo` salvata → Paolo compare tra le persone; *Assigned to*
  nell'editor mostra You e le persone dello spazio; in Tasks il badge ha le iniziali.
- [ ] Ruolo: toccare una persona → *Role in …* "Prefetto" → la riga dice "Prefetto · N open tasks", la pagina di una
  sua task "Luca · Prefetto"; dopo un riavvio e un backup/ripristino il ruolo c'è ancora.
- [ ] Impostazioni di uno spazio: *New project* "thesis" dove c'è "Thesis" → l'avviso sotto il campo e niente "+"; rinominare
  un progetto come un altro → *Save* spento; eliminare uno spazio spostandone il contenuto in uno con un progetto omonimo →
  un solo progetto, con le task di entrambi.
- [ ] Una task senza progetto, *Make it a subtask of…* una con progetto → prende il progetto; cambiare il progetto del
  genitore dall'editor → le subtask lo seguono.
- [ ] Tasks, scorrendo la lista in diagonale e con colpetti brevi: nessuno swipe parte; uno swipe deciso oltre il 40% →
  vibrazione e azione; tornando indietro prima di lasciare non succede niente.
- [ ] Tasks → Filtri: *No project* su *All* e su uno spazio (anche il chip in alto); *Overdue*, *Today*, *Next 7 days*,
  *No date*; *Nobody*; *No priority*; cambiare spazio tiene *No project*; *Reset*; su uno schermo piccolo il foglio scorre.
- [ ] Tasks → Filtri → *When*: `Pagare la bolletta entro oggi` (solo la scadenza) compare con *Today*, *Next 7 days* e
  *No date*; con la scadenza fra 4 giorni, solo con *Next 7 days* e *No date*.
- [ ] Tasks dopo l'aggiornamento: le completate sono nascoste; spuntarne una → sparisce, *Undo* sul toast la riporta.
  Scegliere uno spazio e un filtro, chiudere l'app (anche dalle recenti) e riaprirla → Tasks è come lo si era lasciato;
  spegnere *Hide completed* → le completate restano visibili anche dopo un riavvio.
- [ ] Archivio (database v12): dalla pagina di una nota fissata *Archive* → torna a Notes, la nota non c'è più, *Undo* la
  rimette; di nuovo *Archive*, poi il pulsante con la scatola in Notes → è nell'archivio, col segno sulla scheda; aprirla:
  "Archived" accanto allo spazio, niente Pin; Indietro torna all'archivio; *Unarchive* → è di nuovo in Notes, fissata.
  Una lista si archivia allo stesso modo. Il menu ⋯ ha gli export e *Delete*. Dopo un riavvio e un backup/ripristino è
  ancora archiviata; la ricerca la trova, *Attach to a note* no.
- [ ] Identità Android `it.gabrielegroppo.pallino`: la nuova app si installa accanto alle vecchie build
  `com.gabriele.taskapp` e `com.gabriele.pallino`. Esportare un backup dalla vecchia app e ripristinarlo nella nuova per trasferire task,
  note e preferenze; verificare i promemoria ripristinati. Conservare la vecchia installazione durante la verifica.
- [ ] Orario delle scadenze (database v12): su Add `Consegnare la relazione entro venerdì alle 12` → chip "Deadline
  Venerdì · 12:00", anteprima "Deadline Fri …, 12:00 PM" e nessuna data; salvata, sta nella Inbox (in cima se è la
  scadenza più vicina), la pagina della task e la riga in Tasks mostrano l'ora, e nessuna notifica arriva a quell'ora.
  In Focus: con la scadenza oggi è in *Do now* ("Deadline today 12:00 PM", "Deadline passed" dopo mezzogiorno), domani
  in cima a *Up next*.
  Nell'editor *Deadline time* compare solo con una scadenza (*Any time*, tre orari, *Pick a time…*); *None* la toglie
  con la sua ora. Lo swipe *Deadline* cambia il giorno e tiene l'ora. Aggiornamento dalla build precedente: le scadenze
  restano, senza ora.
- [ ] Database v13: sopra una build tra la 45 e la 47 (con una nota archiviata) l'app si apre con task e note, e la nota è
  ancora nell'archivio; sopra una tra la 48 e la 50 si apre con le scadenze e i loro orari.
- [ ] Profilo → Known locations: aggiungere "Main library", poi scrivere "Return books at the main library" → luogo riconosciuto; `at ` propone i luoghi.
