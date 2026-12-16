# Progetti: il piano dell'organizzazione

Piano nato dal brainstorming del 16 dicembre 2026, non ancora implementato. Riguarda come Pallino organizza spazi,
progetti, tag, note e subtask, e le funzioni che servono perché il progetto diventi l'unità di lavoro: la pagina di
progetto, l'archivio, la ripetizione, lo smistamento di ciò che propone l'AI, i gruppi e la condivisione. L'ordine
delle funzioni è proposto e va confermato; i dettagli segnati come domande aperte non sono decisi.

La revisione di un altro agente è in `docs/ORGANIZATION-REVIEW.md`: i suoi punti accolti sono qui, e quelli verificati
nel codice lo dicono.

## Da dove nasce

Oggi un progetto raccoglie un tema intero, e le singole cose da fare diventano task con subtask:

```
&Service
 ├ Service Natale            (task)
 │   ├ prenotare sala        (subtask)
 │   └ chiamare relatore     (subtask)
 └ Banco alimentare          (task)
     └ …
```

Funziona male: le subtask confondono, il progetto non finisce mai, e la stessa struttura si rifà a mano ogni anno.
Ha più senso che ogni service sia un progetto con una fine, e che il tipo (service) sia un tag del progetto:

```
&ServiceNatale    #service
 ├ Service Natale, 20/12     (la consegna finale)
 ├ prenotare sala
 └ chiamare relatore
&BancoAlimentare  #service
 └ …
```

Su Add basta `prenotare sala &ServiceNatale`, senza ripetere `#service` su ogni task; il filtro `#service` mostra
le task di tutti i service; il progetto ha una sua pagina che dice a che punto è; quando è finito va in archivio, e
l'anno dopo si ripete.

## La ricetta

Ogni elemento risponde a una domanda sola:

| Elemento | Domanda | Esempio |
|---|---|---|
| Spazio | In quale ambito della mia vita? | Rotaract |
| Progetto | Quale risultato voglio raggiungere? | Service Natale 2026 |
| Tag | Di cosa parla? | `#service` |
| Task | Quale azione devo compiere? | Prenotare la sala |
| Subtask | Quali passaggi servono per completarla? | Verificare la disponibilità |
| Nota | Cosa devo sapere o ricordare? | Verbale della riunione |
| Checklist | Cosa devo controllare mentre leggo la nota? | Materiale da portare |
| Bookmark | Quale risorsa voglio conservare? | Sito del fornitore |
| Habit | Quale comportamento voglio ripetere? | Controllare il saldo |

E una regola per i progetti: **un progetto contiene ciò che ha senso archiviare insieme.** Conta più della
dimensione: una tesi può durare un anno ed essere un ottimo progetto, mentre tre telefonate possono restare una task
con subtask. I progetti restano facoltativi: chiamare il dentista non ha bisogno di un progetto.

## Il modello

| | Che cos'è | Cosa ci si configura |
|---|---|---|
| **Spazio** (max 5) | un'area della propria vita (University, Personal, Rotaract) | colore, ordine, pallini su Add, Inbox, prompt delle priorità per Focus; se condiviso, membri e gruppi |
| **Progetto** (max 10 attivi per spazio) | un risultato da raggiungere: un service, un evento, un esame, una tesi | la sua pagina e la sua nota, archivio, tag, default, contesto AI, quali gruppi lo vedono |
| **Tag** (max 3) | di cosa parla una cosa, trasversale | niente: si scrive e si filtra |
| **Subtask** | restano per chi le usa | niente di nuovo |

Restano fuori sottoprogetti, cartelle annidate e regole avanzate: il limite di profondità di oggi va bene.

### Principi

1. **Ogni cosa si configura in un posto solo.** L'aspetto nello spazio, il comportamento nel progetto. Se diventassero
   ricchi sia gli spazi sia i progetti servirebbe un'eredità delle impostazioni (quale prompt vince, quali persone).
2. **Il progetto dice dove sta una cosa, il tag di cosa parla.** Il progetto decide chi la vede, quali regole valgono e
   cosa legge l'AI; il tag serve a ritrovarla. Un tag non sposta e non condivide mai niente: scrivere `#rotaract` non
   deve far vedere una nota a nessuno.
3. **Copiare, non ereditare.** Un progetto nuovo può partire da uno vecchio (Ripeti progetto), ma una volta creato è
   indipendente: nessuna regola che cambia a distanza. I gruppi non sono un'eccezione: dicono chi vede, non come si
   comportano le cose.
4. **La conoscenza sopravvive al progetto.** Un verbale, un fornitore, un regolamento servono anche dopo: le note non
   si spostano da sole quando un progetto nasce, si trasforma o finisce.

### Come decidere se un'idea entra

Tre domande, per ogni idea nuova:

1. Serve alle persone per cui è fatto Pallino (il README: studenti e lavoratori con lezioni, un lavoro, un club, una
   famiglia)?
2. Riusa o sostituisce un concetto che c'è già, o ne aggiunge uno?
3. Chi non ne ha bisogno la vede comunque?

Un'idea che aggiunge un concetto deve restare invisibile a chi non la usa: chi usa Pallino da solo non deve mai
vedere gruppi o smistamento se non li vuole.

## Prima del piano: cosa non va oggi

Fuori dal piano, ma da sistemare prima di ampliare il modello:

- **Inbox ha due significati.** Nel menu laterale è ciò che non ha progetto; in Tasks sono le task senza giorno. Una
  task scritta con `&ServiceNatale` e senza giorno è nell'Inbox di Tasks e non in quella dello spazio. Proposta: *No
  project* e *Unscheduled*. (Lo sistema Gabriele.)
- **I riepiloghi ignorano le scadenze di oggi.** Verificato: una task con scadenza oggi e senza giorno non è tra quelle
  rimaste nel riepilogo serale, che dice *Nothing left for today* (`eveningSummary` in `logic/Reminders.kt` guarda il
  giorno pianificato e le scadenze di domani). Secondo la revisione manca anche dalla Review di oggi.

Due cose verificate che il piano risolve (punto 2): Search non conosce i progetti (cerca in titolo, descrizione e tag,
`logic/search/Search.kt`), e Tasks non ha un filtro per tag (`TaskFilters` ha progetto, priorità, persona, giorno e
stato; il filtro per tag c'è in Notes).

## Le funzioni, in ordine proposto

1. Pagina di progetto e archivio dei progetti
2. Ricerca e filtri che conoscono i progetti
3. Conferma quando qualcosa diventa visibile a più persone
4. Ripeti progetto
5. Tag sui progetti e "Trasforma in progetto"
6. Extract che collega e distribuisce
7. Smistamento: dove aspetta ciò che propone l'AI
8. Riga di default e contesto AI
9. Gruppi negli spazi condivisi
10. Condividere un singolo progetto tra spazi diversi

### 1. Pagina di progetto e archivio dei progetti

È il fulcro del piano. Oggi un progetto è soprattutto un filtro di Tasks e Notes; deve diventare un posto che si apre
dopo una settimana e dice subito cosa manca.

**La pagina** ha due parti:

- **In alto, una parte calcolata dall'app**, che non si scrive (se fosse testo invecchierebbe o si cancellerebbe):
  - nome, tag e la **data del progetto**: la scadenza più lontana delle sue task, cioè di solito quella della consegna
    finale, con quanti giorni mancano;
  - la **prossima azione**;
  - quante task sono **da fare**, **in attesa di altri** (assegnate ad altre persone) e **fatte**. Zero task mie non
    vuol dire progetto finito: può essere tutto in mano a Luca e Marta;
  - l'elenco di ciò che si aspetta dagli altri, con chi;
  - i **materiali**: le note del progetto e quelle collegate alle sue task, i bookmark;
  - *Archive project* e *Repeat…*.
- **Sotto, la nota del progetto**: una nota vera. Ricicla editor, blocchi collegati alle task, immagini, versioni,
  sync ed export delle note. Prende il posto del "brief" della prima versione del piano: dice cos'è il progetto, cosa
  conta, chi fa cosa; l'AI la legge come contesto del progetto, e Ripeti progetto la copia come un template.

Per collegare nota e progetto basta all'inizio una convenzione: **la nota fissata del progetto è la sua pagina**.
Niente schema nuovo; se confonde, si aggiunge un campo sul progetto. Una prima versione della pagina usa solo dati che
esistono già.

**L'archivio.** Si archivia solo un progetto intero, quindi il campo nuovo serve solo sui progetti: task e note di un
progetto archiviato si nascondono perché lo è il loro progetto. Rispetto al piano precedente del backlog (un campo su
task e progetti) la migrazione e il cambio della sync sono più piccoli. L'archivio delle singole task non ne fa parte
(va con *Completed tasks that don't pile up* del backlog).

- *Archive project* dalla pagina. Prima di archiviare l'app dice quante task aperte e quante note vanno in archivio
  con il progetto. Le task restano com'erano; il toast ha *Undo*.
- **Dove sparisce:** Tasks, Focus, Timeline, menu laterale, suggerimenti di `&`, *Attach to a note*. I promemoria
  vengono tolti e le ripetizioni si fermano; tornano con il progetto.
- **Dove resta:** Search trova task e note, dopo le altre e con il segno della scatola, come le note archiviate oggi.
  Le note del progetto sono nell'archivio delle note, sotto il loro progetto. Nelle impostazioni dello spazio, sotto i
  progetti, c'è *Archived* con *Unarchive* e *Repeat*.
- **Il limite di 10 conta solo i progetti attivi.** *Unarchive* riesce se lo spazio ne ha meno di 10, altrimenti
  chiede di archiviarne uno. Import, ripristino, cestino e sync non perdono nulla e possono superare il limite.
- **`&` e i progetti archiviati.** Il nome resta occupato nello spazio, quindi non nascono doppioni. Scrivendo `&` i
  progetti archiviati compaiono in fondo ai suggerimenti, segnati, e sceglierne uno chiede di riaprirlo. Cosa fa un
  `&nome` scritto per intero è una domanda aperta: la prima versione del piano lo riapriva con *Undo*, la revisione
  sconsiglia una riapertura silenziosa, soprattutto negli spazi condivisi.
- **Una nota archiviata per conto suo** resta archiviata anche quando il progetto torna.

Dati e compatibilità:

- Room: una colonna su `projects` (proposta: `archived_at`, null per i progetti attivi; la data ordina l'archivio).
  Migrazione automatica.
- Backup: un campo facoltativo; un backup di prima si legge con tutti i progetti attivi.
- Sync: oggi Pallino Cloud tiene del progetto solo il nome. Il campo va aggiunto al record del progetto con *expand,
  migrate, contract* e le `capabilities` del server (skill semver). Finché il server non lo porta, l'archivio c'è solo
  negli spazi non condivisi: in uno condiviso i membri vedrebbero cose diverse.
- Semver: Added, una MINOR. Nessuna promessa rotta.

### 2. Ricerca e filtri che conoscono i progetti

Ciò che si organizza con Add deve ritrovarsi con Search. Nella demo il progetto *Charity dinner* ha, dal menu, 5 task e
3 note; cercando `&CharityDinner` la revisione non trova niente.

- Search trova per nome di progetto, e `&nome` nella ricerca filtra per quel progetto, come `#tag` per il tag.
- Tasks ha un filtro per tag, come Notes. Con i tag sui progetti (punto 5) conta anche quelli.

Solo logica: nessun formato cambia.

### 3. Conferma quando qualcosa diventa visibile a più persone

Spostare una task o una nota dove la vedono più persone (uno spazio condiviso; più avanti un progetto visibile a un
gruppo più largo) chiede conferma. Vale anche per l'AI: oggi Tidy può mettere una task in un altro spazio, e se è
condiviso la vedono gli altri membri. Con lo smistamento (punto 7) l'AI non mette mai niente direttamente in uno spazio
condiviso. Piccolo, ma riguarda la privacy, e i gruppi (punto 9) lo rendono più importante.

### 4. Ripeti progetto

Un pulsante, *Repeat…*, su un progetto attivo o archiviato: crea il progetto dell'anno nuovo (o del semestre nuovo)
copiando le task che servono. Apre una schermata con tre scelte:

1. **Nome.** Se contiene un anno, avanza da solo (*Service Natale 2026* → *Service Natale 2027*); senza anno si
   aggiunge quello della nuova data. Il nome deve essere libero nello spazio, archiviati compresi.
2. **Quali task portare.** L'elenco di tutte le task del progetto, fatte e no, già selezionate: si tolgono quelle che
   non servono. Le subtask seguono la loro task. Dall'anno dopo il progetto contiene già solo le task giuste, quindi di
   solito si lasciano tutte. Per le task "da ripetere" non si usa la priorità, che vuol dire urgenza; se servirà
   segnarle durante l'anno, un tag (`#ognianno`) potrà preselezionarle senza campi nuovi.
3. **Quando è il prossimo.** Si sceglie la **data del progetto**, cioè della consegna finale: di solito si sa che il
   Service Natale 2027 sarà il 18 dicembre, non quando si era cominciato a organizzare quello prima. Tutte le date si
   spostano della stessa differenza, prima e dopo quella data, quindi le distanze restano. Proposta: la stessa data un
   anno dopo. Le ore restano; le task senza data restano senza. Vale per qualsiasi cadenza: esami, viaggi, conferenze,
   consegne.

Si copiano titolo, descrizione, ora, priorità, tag, persona, luogo, durata, promemoria, ripetizione e subtask, e del
progetto icona, tag, impostazioni e la nota del progetto. Non si copiano lo stato (fatta, iniziata, progressi delle
habit), le altre note e i loro legami, *Written as*. Le note dell'anno prima si ritrovano nell'archivio o con Search.

**In automatico no, nell'app.** Un progetto che si crea da solo a una data verrebbe creato da ogni telefono dello
spazio: con i nomi uguali Pallino unisce i progetti, ma le task sarebbero doppie. Inoltre può trovare lo spazio già a
10 progetti, e un progetto che spunta da solo un anno dopo si capisce poco. Le strade sono due:

- **a mano**, con il pulsante: la prima da fare;
- **con Pallino Cloud**: il progetto tiene la sua cadenza ("ogni anno, il 18 dicembre") e un job sul server lo crea
  una volta sola per tutto lo spazio; i telefoni lo ricevono con la sync. Serve un campo sul progetto e il job
  (*Cron jobs on the server* nel backlog). Più avanti, anche senza server, Focus può ricordarlo: "un anno fa c'era
  Service Natale: lo ripeti?", dalle date delle sue task. Con lo smistamento (punto 7) il progetto creato dal server
  può aspettare lì finché non lo si accetta.

Dati e compatibilità: il pulsante crea un progetto e delle task con i modelli che ci sono già. Nessuna migrazione,
nessun cambio al backup o alla sync, niente su pallino-cloud.

### 5. Tag sui progetti e "Trasforma in progetto"

**Tag sui progetti.** Al massimo 3, come per task e note, scelti dalla pagina del progetto o nelle impostazioni dello
spazio (dove oggi si sceglie l'icona). Per filtri, Search e Focus una task ha i suoi tag più quelli del suo progetto,
che non contano nei suoi 3; lo stesso per le note del progetto. I suggerimenti di `#` su Add propongono anche i tag
dei progetti. Una vista dei progetti per tag (tutti i `#service`, attivi e archiviati) aiuta anche a ripeterli.

**Trasforma in progetto**, dalla pagina di una task con subtask: nasce un progetto del suo spazio con lo stesso nome
(e l'icona che il nome suggerisce), e le subtask diventano le sue task con tutti i loro campi.

- **La task madre non si butta: resta nel progetto come consegna finale**, con scadenza, priorità, persona e
  promemoria. Buttarla, come diceva la prima versione del piano, faceva perdere il risultato da raggiungere, e Focus
  abbassava le subtask: oggi Focus dà alle subtask parte dell'importanza della madre, e la revisione ha simulato
  *Chiamare relatore* passare da *Do now · 75* a *Later · 0*. La sua scadenza non si copia su tutte le task.
- I tag della task diventano tag del progetto. Se la task stava in un progetto (`&Service`), il suo nome è proposto
  come tag del nuovo (`#service`): è la migrazione dell'esempio in pochi tocchi.
- Le note collegate restano dove sono (principio 4); la pagina del progetto le mostra tra i materiali.
- Con 10 progetti attivi non si fa, e lo dice.

Dati e compatibilità: i tag dei progetti sono una colonna nuova su `projects` (migrazione automatica) e un campo
facoltativo nel backup. Nella sync seguono la strada dell'archivio; finché il server non li porta restano sul telefono,
come oggi l'icona. *Trasforma in progetto* non cambia formati. Semver: Added, una MINOR.

### 6. Extract che collega e distribuisce

Oggi convivono tre meccanismi: le checklist Markdown, l'estrazione delle task e i blocchi collegati alle task vere. Il
terzo è il più potente, e deve diventare il punto d'arrivo anche dell'estrazione.

- **Un impegno solo, visibile e completabile da più posti.** Quando Extract riconosce una task che esiste già,
  propone di collegarla invece di crearne un'altra. Nella demo *Choose the vegetarian main* è una subtask e una casella
  in due note, ed estraendo entrambe le note lo ripropongono.
- **Una nota, più progetti.** Un verbale del direttivo parla di Service Natale, Banco alimentare e Assemblea: la nota
  resta nello spazio (magari con `#direttivo`), e durante l'estrazione ogni task va nel suo progetto, collegata al
  verbale. Lo stesso per fornitori, sponsor, regolamenti, appunti.

### 7. Smistamento: dove aspetta ciò che propone l'AI

Un posto dove finisce ciò che l'AI propone, finché non si decide dove va. Si accende o si spegne: dipende da quanto
ci si fida dell'AI.

- **Cosa ci arriva:** le task nuove proposte dall'AI (Extract quando si sceglie "dopo", la modalità riunione, Tidy), e
  le modifiche che l'AI propone a una task che c'è già (spostarla in un altro spazio o progetto, cambiarne la data).
  Più avanti anche ciò che scrivono agenti e automazioni con le chiavi API o il server MCP (*Pallino as the database
  for AI*), e i progetti creati da Pallino Cloud (punto 4). Il backlog chiede già un posto così: le letture di Tidy
  al salvataggio "kept to be looked at later instead of being decided by Profile alone".
- **Ogni proposta** mostra cosa diventerà e dove (*University › Tesi*, lunedì, `!!`), con *Accetta*, *Cambia* e
  *Scarta*, più *Accetta tutto*.
- **Acceso:** l'AI propone e si decide qui. **Spento:** l'AI mette le cose al loro posto come oggi, con il toast e
  *Undo*. Proposta: ciò che andrebbe in uno spazio condiviso passa comunque di qui (punto 3).
- **Non è uno spazio**: non ha colore né pallino, non conta nei 5, e non si chiama Inbox (che ha già due significati).
  È dell'account, non di uno spazio: una proposta non è ancora di nessuno spazio e nessun membro la vede, finché non la
  si accetta. Dove si vede (un contatore in Focus, in cima a Tasks) è una domanda aperta.

Dati e compatibilità: le proposte non sono task, così nessuna vista può mostrarle per sbaglio. Una tabella nuova
(migrazione di Room), un campo facoltativo nel backup. Una prima versione può stare solo sul telefono (Tidy ed
Extract girano lì). Sincronizzarle tra i dispositivi, e farle arrivare da agenti e server, richiede dati dell'account
su Pallino Cloud, che oggi sincronizza per spazio. Semver: Added, una MINOR.

### 8. Riga di default e contesto AI

- **Default, scritti nella sintassi di Add**: una riga come `!! @me ~1h by 20/12`. La legge il parser di Add che c'è
  già, e Preview mostra cosa aggiunge. Si applica solo ai campi vuoti, quando una task nasce nel progetto o ci viene
  spostata: ciò che è scritto vince sempre, come vince un `&progetto` scritto. Funziona anche con l'AI spenta.
- **La riga va controllata**: le parti che il parser non capisce si evidenziano. Verificato: il parser legge i nomi
  dei giorni e `20/12`, ma non i nomi dei mesi, quindi `by 20 december` (l'esempio della prima versione del piano)
  lascia la scadenza vuota.
- **Contesto AI**: *solo questo progetto* (il default) o *tutto lo spazio*, più la nota del progetto. Con l'AI in
  Cloud è anche privacy: oggi Tidy manda a Google AI Studio nomi, prompt e progetti di tutti gli spazi.

Facoltativi: chi non li usa non li vede. Dati e compatibilità: due campi su `projects`, nel backup e nella sync (con
le `capabilities`, come i tag). Semver: Added, una MINOR.

### 9. Gruppi negli spazi condivisi

Uno spazio condiviso è un'organizzazione (Rotaract), e i suoi membri si dividono in gruppi: il direttivo, i soci. Ogni
progetto è visibile a tutti i membri o solo a certi gruppi: il direttivo li vede tutti, i soci un sottoinsieme.

È questo, non spazi privati con progetti condivisi (la prima versione di questo punto), il passo per un club: il
direttivo cambia ogni anno, e con i gruppi si cambiano i membri una volta sola invece di toccare ogni progetto. Lo
spazio resta l'unità di condivisione del server; si aggiunge uno strato di visibilità.

Tenerlo semplice:

- **I gruppi esistono solo negli spazi condivisi.** Chi usa Pallino da solo non li vede mai.
- **Un progetto ha una sola impostazione:** visibile a *Tutti* (il default) o a certi gruppi. Niente permessi diversi
  per gruppo (leggere ma non modificare), almeno all'inizio.
- **L'admin vede tutto**: oggi l'owner, più avanti forse dei co-admin. "Il direttivo vede tutto" si ottiene così o
  dando al direttivo ogni progetto.
- **Le task senza progetto (l'Inbox dello spazio) le vedono tutti.**
- **Una task si assegna solo a chi vede il suo progetto.**
- **Il ruolo resta un'etichetta** ("Prefetto", "Tesoriere"), separato dai gruppi: una persona può stare in più gruppi.
- Spostare qualcosa in un progetto visto da più persone chiede conferma (punto 3).

La parte difficile: **i permessi li fa rispettare il server.** La sync non deve mandare a chi non è nel gruppo task,
note e immagini dei progetti riservati, e lo stesso vale per le chiavi API: nasconderle sul telefono non basta, e un
errore qui fa uscire dati. Serve lavoro su pallino-cloud (gruppi, visibilità dei progetti, filtri nella sync, nelle
immagini e nelle chiavi) e un'estensione del protocollo con le `capabilities`; l'app offre i gruppi solo quando il
server li fa rispettare.

### 10. Condividere un singolo progetto tra spazi diversi

Più avanti, dopo i gruppi. Invece di invitare una persona nel proprio spazio University, le si condivide un progetto:
lo vedete sincronizzato in due spazi che possono essere del tutto diversi (il suo può chiamarsi *Pinco Pallo*). Ognuno
lo mette nello spazio che vuole, con il colore e le priorità di quello spazio.

- **Solo per progetti di spazi non condivisi**, almeno all'inizio: così su una stessa cosa non agiscono mai due
  meccanismi di condivisione (i gruppi per le organizzazioni, questo per le collaborazioni tra persone).
- I membri del progetto sono le persone a cui assegnarne le task.
- Un'ipotesi da verificare su pallino-cloud: sul server un progetto condiviso può essere un contenitore come uno
  spazio, con i suoi membri, e riusare la macchina degli spazi condivisi (inviti, membri, `who`, immagini, tombstone);
  sul telefono appare come un progetto dentro lo spazio scelto. Oggi la condivisione è legata allo spazio in molti
  punti (membership e `who` con `SpaceWho`, persone dello spazio, immagini con `blob_sync`, chiavi API, eliminazioni e
  spazi spariti, inviti e ruoli in `docs/proposals/shared-spaces.md` di pallino-cloud), ed è il pezzo più caro.
- Gli spazi condivisi di oggi restano: niente migrazione. Per semver è un'estensione del protocollo con le
  `capabilities`, non un Breaking.

Prima di costruirlo va chiesto agli altri tre utenti come condividono oggi e come cambiano i membri dei loro gruppi.

## Cosa abbiamo scartato, e perché

- **Solo progetti, senza spazi.** Si perdono colori, pallini, Inbox e Focus per area, cioè l'identità di Pallino; e
  servirebbero comunque dei folder per raggruppare i progetti (Todoist li ha aggiunti apposta per i team).
- **Tag o hashtag come progetti.** Una cosa ha fino a 3 tag ma un progetto: con regole su più tag serve decidere chi
  vince (`!!` da uno, `!` dall'altro), e condividere per tag fa uscire cose. In più cambiare il significato di `#` rompe
  la sintassi di Add (promessa 4 della skill semver) e i `#tag` già scritti nelle note.
- **Tag annidati alla Bear** (`#uni/tesi`). Piacciono per le note, ma con tag sui progetti i due livelli ci sono già
  (`#service` → `&ServiceNatale` → task). Rinviati, non esclusi: cambierebbero il significato di un `#a/b` già scritto.
- **Sottoprogetti.** Spazio → progetto → task basta; sarebbero il secondo livello di impostazioni da ereditare.
- **Regole sui tag, regole "se… allora…" alla Asana, moduli da attivare per progetto.** Potenti ma da imparare; i
  default nella sintassi di Add coprono i casi comuni.
- **Un campo "brief" sul progetto.** Lo sostituisce la nota del progetto, che c'è già e si sincronizza già.
- **Spazi privati con i progetti come sola unità di condivisione** (la prima versione del punto 5 del piano). Al suo
  posto i gruppi per le organizzazioni (punto 9) e, più avanti, la condivisione di un singolo progetto (punto 10).
- **Lo smistamento come sesto spazio.** Non è un'area della vita: è dell'account, senza colore né pallino.
- **Archivio delle singole task**: non fa parte di questo piano.
- **Progetti ricorrenti creati dal telefono**: vedi *Ripeti progetto*.

## Come fanno gli altri

| | Contenitori | Default per progetto | AI con il contesto del progetto | Condivisione |
|---|---|---|---|---|
| Todoist | progetti, sezioni, label; folder per i team | no | Assist (scompone task), non per progetto | per progetto (5 persone nei personali) |
| TickTick | liste in folder, tag, smart list | non trovati | – | per lista |
| Things 3 | aree → progetti → intestazioni, tag | no | no | no |
| Remember The Milk | liste, tag, smart list | chiesti da anni; il supporto suggerisce di usare i criteri di una smart list | – | per lista |
| Asana | progetti | sì, con le Rules (trigger → azione), a pagamento | – | per progetto |
| ChatGPT Projects | progetti | – | istruzioni per progetto, sopra quelle globali | per progetto, con ruoli |
| Tana | supertag con campi | sì (template, campi AI) | sì | per workspace |
| Bear | solo tag, annidati | – | – | – |

Quasi tutti condividono per progetto o per lista, nessuno per area. I default per progetto sono una richiesta vecchia
che nessuno risolve in modo semplice: chi li ha usa un motore di regole. Le istruzioni per progetto lette dall'AI sono
ormai normali grazie ai Projects di ChatGPT, ma nessun task manager le unisce alla pagina del progetto e alla
condivisione: lo spazio per Pallino è lì.

Fonti: [Todoist, prezzi](https://todoist.com/pricing?lang=en), [Todoist, changelog](https://todoist.com/Changelog),
[TechCrunch, workspace di Todoist](https://techcrunch.com/2024/02/07/todoist-adds-team-workspaces-to-its-task-manager),
[TickTick](https://apps.apple.com/app/ticktick-todo-task-list/id626144601),
[Remember The Milk, default per lista](https://www.rememberthemilk.com/forums/help/23115/),
[Asana, Rules](https://help.asana.com/s/article/rules),
[ChatGPT Projects](https://help.openai.com/en/articles/10169521-projects-in-chatgpt),
[Tana, supertag](https://tana.inc/docs/supertags), [Bear, tag annidati](https://bear.app/faq/nested-tags).

## Domande aperte

1. Da dove si apre la pagina di progetto? Oggi toccare un progetto nel menu laterale filtra Tasks e Notes.
2. Nota del progetto: basta la convenzione della nota fissata, o serve un campo sul progetto?
3. Un `&nome` scritto per intero di un progetto archiviato: lo riapre con *Undo*, o chiede?
4. In uno spazio condiviso, chi può archiviare e ripetere un progetto: solo l'owner o ogni membro?
5. I progetti archiviati si vedono solo nelle impostazioni dello spazio, o anche in fondo al menu laterale?
6. Un progetto archiviato e uno attivo con lo stesso nome (da un backup o dalla sync): si uniscono in quello attivo?
7. *Trasforma in progetto* con un nome già usato nello spazio: rifiutare, o proporre di spostare le task in quel
   progetto?
8. Con progetti piccoli, 10 attivi per spazio bastano?
9. Focus: le task di un progetto prendono importanza dalla data del progetto, come oggi le subtask dalla madre?
10. Ripeti progetto con Pallino Cloud: la cadenza sta sul progetto, e chi la sceglie?
11. Smistamento: dove si vede, e ciò che va in uno spazio condiviso ci passa anche quando è spento?
12. Gruppi: servono dei co-admin? Servirà mai un gruppo che legge senza modificare?
13. Condivisione: come condividono oggi i quattro utenti, e quanto spesso cambiano i membri dei loro gruppi?

## Cosa è cambiato rispetto alla prima versione

- La **pagina di progetto** è diventata il primo punto, con l'archivio; la **nota del progetto** sostituisce il brief.
- **Trasforma in progetto** tiene la task madre come consegna finale, e non sposta le note collegate.
- **Ripeti progetto** parte dalla data della consegna finale, non da quella d'inizio.
- Il **filtro per tag in Tasks** era dato per esistente, ma non c'è: è nel punto 2.
- L'esempio della riga di default usava `by 20 december`, che il parser non legge: ora `by 20/12`, e la riga si
  controlla.
- La **condivisione** non rende più privati gli spazi: prima i gruppi negli spazi condivisi, poi la condivisione di un
  singolo progetto tra spazi diversi.
- Aggiunti la ricerca per progetto, la conferma sulla visibilità, Extract che collega e distribuisce, e lo smistamento.
