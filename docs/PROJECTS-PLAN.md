# Progetti: piccoli, archiviati, ripetuti

Piano discusso il 16 dicembre 2026, non ancora implementato. Riguarda come Pallino organizza spazi, progetti, tag e
subtask, e le funzioni che servono perché i progetti diventino l'unità di lavoro. L'ordine delle funzioni è deciso;
i dettagli segnati come domande aperte no.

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
Ha più senso che ogni service sia un progetto, piccolo e con una fine, e che il tipo (service) sia un tag del progetto:

```
&ServiceNatale    #service
 ├ prenotare sala
 └ chiamare relatore
&BancoAlimentare  #service
 └ …
```

Su Add basta `prenotare sala &ServiceNatale`, senza ripetere `#service` su ogni task; il filtro `#service` mostra
le task di tutti i service; quando un service è finito il progetto va in archivio, e l'anno dopo si ripete.

## Il modello

| | Che cos'è | Cosa ci si configura |
|---|---|---|
| **Spazio** (max 5) | un'area della propria vita (University, Personal, Rotaract) | colore, ordine, pallini su Add, Inbox, prompt delle priorità per Focus |
| **Progetto** (max 10 attivi per spazio) | un lavoro con una fine: un service, un evento, un esame | archivio, tag, scheda (brief, default, contesto AI), in futuro i membri |
| **Tag** (max 3) | di cosa parla una cosa, trasversale | niente: si scrive e si filtra |
| **Subtask** | restano per chi le usa | niente di nuovo |

Tre principi tengono il tutto semplice:

1. **Ogni cosa si configura in un posto solo.** L'aspetto nello spazio, il comportamento nel progetto. Se diventassero
   ricchi sia gli spazi sia i progetti servirebbe un'eredità delle impostazioni (quale prompt vince, quali persone) e
   due livelli di permessi.
2. **Il progetto dice dove sta una cosa, il tag di cosa parla.** Il progetto decide chi la vede, quali regole valgono e
   cosa legge l'AI; il tag serve a ritrovarla. Un tag non sposta e non condivide mai niente: scrivere `#rotaract` non
   deve far vedere una nota a nessuno.
3. **Copiare, non ereditare.** Un progetto nuovo può partire da uno vecchio (Ripeti progetto) o dalle persone di un
   altro, ma una volta creato è indipendente: nessuna regola che cambia a distanza.

## Le funzioni, in ordine

### 1. Archivio dei progetti

Viene prima di tutto: con progetti piccoli i 10 per spazio finiscono presto. È più importante dell'archivio delle
singole task, che non ne fa parte (va con *Completed tasks that don't pile up* del backlog).

Si archivia solo un progetto intero, quindi **il campo nuovo serve solo sui progetti**: task e note di un progetto
archiviato si nascondono perché lo è il loro progetto. Rispetto al piano precedente del backlog (un campo su task e
progetti) la migrazione e il cambio della sync sono più piccoli.

Come funziona, sul modello dell'archivio delle note:

- **Archive project** dalla scheda del progetto. Prima di archiviare l'app dice quante task aperte e quante note vanno
  in archivio con il progetto. Le task restano com'erano (aperte restano aperte); il toast ha *Undo*.
- **Dove sparisce:** Tasks, Focus, Timeline, menu laterale, suggerimenti di `&`, *Attach to a note*. I promemoria
  vengono tolti e le ripetizioni si fermano; tornano con il progetto.
- **Dove resta:** Search trova task e note, dopo le altre e con il segno della scatola, come le note archiviate oggi.
  Le note del progetto sono nell'archivio delle note, sotto il loro progetto. Nelle impostazioni dello spazio, sotto i
  progetti, c'è *Archived* con *Unarchive* e *Repeat*.
- **Il limite di 10 conta solo i progetti attivi.** *Unarchive* riesce se lo spazio ne ha meno di 10, altrimenti
  chiede di archiviarne uno. Import, ripristino, cestino e sync non perdono nulla e possono superare il limite, come
  oggi.
- **`&ServiceNatale` scritto quando il progetto è archiviato lo riapre**, con un toast e *Undo*. Il nome resta occupato
  nello spazio, quindi non nascono doppioni. Con 10 progetti attivi vale la regola di oggi: la task si salva senza
  progetto, la nota tiene `&nome` nel testo.
- **Una nota archiviata per conto suo** resta archiviata anche quando il progetto torna.

Dati e compatibilità:

- Room: una colonna su `projects` (proposta: `archived_at`, null per i progetti attivi; la data serve per ordinare
  l'archivio e, più avanti, per Ripeti progetto). Migrazione automatica.
- Backup: un campo facoltativo; un backup di prima si legge con tutti i progetti attivi.
- Sync: oggi Pallino Cloud tiene del progetto solo il nome. Il campo va aggiunto al record del progetto con *expand,
  migrate, contract* e le `capabilities` del server (skill semver). Finché il server non lo porta, l'archivio c'è solo
  negli spazi non condivisi: in uno condiviso i membri vedrebbero cose diverse.
- Semver: Added, una MINOR. Nessuna promessa rotta.

### 2. Ripeti progetto

Un pulsante, *Repeat…*, su un progetto attivo o archiviato: crea il progetto dell'anno nuovo (o del semestre nuovo)
copiando le task che servono. Apre una schermata con tre scelte:

1. **Nome.** Se contiene un anno, avanza da solo (*Service Natale 2026* → *Service Natale 2027*); senza anno si
   aggiunge quello della nuova data. Il nome deve essere libero nello spazio, archiviati compresi.
2. **Quali task portare.** L'elenco di tutte le task del progetto, fatte e no, già selezionate: si tolgono quelle che
   non servono. Le subtask seguono la loro task. Dall'anno dopo il progetto contiene già solo le task giuste, quindi di
   solito si lasciano tutte. Per le task "da ripetere" non si usa la priorità, che vuol dire urgenza; se servirà
   segnarle durante l'anno, un tag (`#ognianno`) potrà preselezionarle senza campi nuovi.
3. **Quando inizia.** Una data (proposta: la prima data del progetto, un anno dopo). Giorni e scadenze si spostano
   tutti della stessa differenza, quindi le distanze restano: se l'anno scorso si partiva il 1° novembre e il service
   era il 20 dicembre, quest'anno cade 49 giorni dopo l'inizio scelto. Vale per qualsiasi cadenza e lascia scegliere il
   giorno della settimana giusto. Le ore restano; le task senza data restano senza.

Si copiano titolo, descrizione, ora, priorità, tag, persona, luogo, durata, promemoria, ripetizione e subtask, e del
progetto icona, tag e scheda. Non si copiano lo stato (fatta, iniziata, progressi delle habit), le note e i loro
legami, *Written as*. Le note dell'anno prima si ritrovano nell'archivio o con Search.

**In automatico no, nell'app.** Un progetto che si crea da solo a una data verrebbe creato da ogni telefono dello
spazio: con i nomi uguali Pallino unisce i progetti, ma le task sarebbero doppie. Inoltre può trovare lo spazio già a
10 progetti, e un progetto che spunta da solo un anno dopo si capisce poco. Le strade sono due:

- **a mano**, con il pulsante: la prima da fare;
- **con Pallino Cloud**: il progetto tiene la sua cadenza ("ogni anno dal 1° novembre") e un job sul server lo crea una
  volta sola per tutto lo spazio; i telefoni lo ricevono con la sync. Serve un campo sul progetto e il job
  (*Cron jobs on the server* nel backlog). Più avanti, anche senza server, Focus può ricordarlo: "un anno fa c'era
  Service Natale: lo ripeti?", dalle date delle sue task.

Dati e compatibilità: il pulsante crea un progetto e delle task con i modelli che ci sono già. Nessuna migrazione,
nessun cambio al backup o alla sync, niente su pallino-cloud.

### 3. Tag sui progetti e "Trasforma in progetto"

**Tag sui progetti.** Al massimo 3, come per task e note, scelti nelle impostazioni dello spazio toccando il progetto
(dove oggi si sceglie l'icona). Per filtri, Search e Focus una task ha i suoi tag più quelli del suo progetto, che non
contano nei suoi 3; lo stesso per le note del progetto. Il filtro per tag di Tasks c'è già: cambia solo che conta anche
i tag del progetto. I suggerimenti di `#` su Add propongono anche i tag dei progetti.

**Trasforma in progetto**, dalla pagina di una task con subtask: la task diventa un progetto del suo spazio con lo
stesso nome (e l'icona che il nome suggerisce), le subtask diventano le task del progetto con tutti i loro campi.

- I tag della task diventano tag del progetto. Se la task stava in un progetto (`&Service`), il suo nome è proposto
  come tag del nuovo (`#service`): è la migrazione dell'esempio in pochi tocchi.
- La task di partenza va nel cestino, con *Undo*. La sua descrizione, se c'è, diventa il brief del progetto quando la
  scheda esisterà; fino ad allora una nota del progetto. Le note collegate alla task passano nel progetto.
- Con 10 progetti attivi non si fa, e lo dice.

Dati e compatibilità: i tag dei progetti sono una colonna nuova su `projects` (migrazione automatica) e un campo
facoltativo nel backup. Nella sync seguono la stessa strada dell'archivio; finché il server non li porta restano sul
telefono, come oggi l'icona. *Trasforma in progetto* non cambia formati. Semver: Added, una MINOR.

### 4. La scheda del progetto

Tre campi, e basta:

1. **Brief**, testo libero: cos'è il progetto, cosa conta, le scadenze, le persone. Lo leggono Tidy ed Extract. Come il
   prompt di uno spazio condiviso oggi, è un dato e non istruzioni per l'AI. Il prompt dello spazio resta per le
   priorità di Focus; il brief dice di cosa parla il progetto.
2. **Default, scritti nella sintassi di Add**: una riga come `!! @me ~1h by 20 december`. La legge il parser di Add che
   c'è già, e Preview mostra cosa aggiunge. Si applica solo ai campi vuoti, quando una task nasce nel progetto o ci
   viene spostata: ciò che è scritto vince sempre, come vince un `&progetto` scritto. Funziona anche con l'AI spenta, e
   non c'è interfaccia nuova da imparare.
3. **Contesto AI**: *solo questo progetto* (il default) o *tutto lo spazio*. Con l'AI in Cloud è anche privacy: oggi
   Tidy manda a Google AI Studio nomi, prompt e progetti di tutti gli spazi.

Dati e compatibilità: tre campi su `projects`, nel backup e nella sync (con le `capabilities`, come i tag). Semver:
Added, una MINOR.

### 5. Condivisione per progetto

La destinazione: **si condivide un progetto, non uno spazio.** Gli spazi diventano privati, le aree di ciascuno; chi
riceve un progetto sceglie in quale dei suoi spazi metterlo. Per i gruppi che condividono tutto (Rotaract), alla
creazione di un progetto c'è "condividi con le stesse persone di…": una copia dei membri, non un'eredità.

È il pezzo più caro. Oggi la condivisione è legata allo spazio in molti punti, che vanno rifatti nell'app, sul server
e nel protocollo:

- membership e `who` delle task (`SpaceWho`), persone dello spazio fatte dai membri;
- immagini delle note, che sono dello spazio (`blob_sync`);
- chiavi API concesse spazio per spazio;
- eliminazioni, tombstone e spazi spariti (`reason`), inviti e ruoli (in pallino-cloud,
  `docs/proposals/shared-spaces.md`).

Migrazione: ogni progetto di uno spazio condiviso diventa un progetto condiviso con gli stessi membri; le task senza
progetto vanno in un progetto con il nome dello spazio. Per semver cambia il protocollo di sync: è Breaking, a meno di
farlo con *expand, migrate, contract* (il server parla entrambi per un periodo). Siamo in quattro, quindi se l'unità di
condivisione deve cambiare il momento è presto, prima che altri condividano spazi; prima però va chiesto agli altri tre
se oggi condividono spazi interi o vorrebbero condividere singoli progetti.

## Cosa abbiamo scartato, e perché

- **Solo progetti, senza spazi.** Si perdono colori, pallini, Inbox e Focus per area, cioè l'identità di Pallino; e
  servirebbero comunque dei folder per raggruppare i progetti (Todoist li ha aggiunti apposta per i team).
- **Tag o hashtag come progetti.** Una cosa ha fino a 3 tag ma un progetto: con regole su più tag serve decidere chi
  vince (`!!` da uno, `!` dall'altro), e condividere per tag fa uscire cose. In più cambiare il significato di `#` rompe
  la sintassi di Add (promessa 4 della skill semver) e i `#tag` già scritti nelle note.
- **Tag annidati alla Bear** (`#uni/tesi`). Piacciono per le note, ma con progetti piccoli e tag sui progetti i due
  livelli ci sono già (`#service` → `&ServiceNatale` → task). Rinviati, non esclusi: cambierebbero il significato di un
  `#a/b` già scritto.
- **Sottoprogetti.** Spazio → progetto → task basta; sarebbero il secondo livello di impostazioni da ereditare.
- **Regole sui tag, regole "se… allora…" alla Asana, moduli da attivare per progetto.** Potenti ma da imparare; i
  default nella sintassi di Add coprono i casi comuni.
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
che nessuno risolve in modo semplice: chi li ha usa un motore di regole. Il brief letto dall'AI è ormai normale grazie
ai Projects di ChatGPT, ma nessun task manager lo unisce ai default e alla condivisione: lo spazio per Pallino è lì.

Fonti: [Todoist, prezzi](https://todoist.com/pricing?lang=en), [Todoist, changelog](https://todoist.com/Changelog),
[TechCrunch, workspace di Todoist](https://techcrunch.com/2024/02/07/todoist-adds-team-workspaces-to-its-task-manager),
[TickTick](https://apps.apple.com/app/ticktick-todo-task-list/id626144601),
[Remember The Milk, default per lista](https://www.rememberthemilk.com/forums/help/23115/),
[Asana, Rules](https://help.asana.com/s/article/rules),
[ChatGPT Projects](https://help.openai.com/en/articles/10169521-projects-in-chatgpt),
[Tana, supertag](https://tana.inc/docs/supertags), [Bear, tag annidati](https://bear.app/faq/nested-tags).

## Domande aperte

1. In uno spazio condiviso, chi può archiviare e ripetere un progetto: solo l'owner o ogni membro?
2. I progetti archiviati si vedono solo nelle impostazioni dello spazio, o anche in fondo al menu laterale?
3. Un progetto archiviato e uno attivo con lo stesso nome (da un backup o dalla sync): si uniscono in quello attivo?
4. *Trasforma in progetto* con un nome già usato nello spazio: rifiutare, o proporre di spostare le task in quel
   progetto?
5. Con progetti piccoli, 10 attivi per spazio bastano?
6. Ripeti progetto con Pallino Cloud: la cadenza sta sul progetto, e chi la sceglie?
7. Condivisione per progetto: come condividono oggi i quattro utenti?
