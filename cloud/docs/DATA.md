# Il contenuto di note e task

Di una nota e di una task il server legge solo la busta (ID, space, collegamenti, istanti, revisioni: [API.md](API.md)).
Tutto il resto viaggia in un oggetto JSON, `data`, che il server controlla per dimensione, conserva e restituisce
senza guardarci dentro. Questo documento è il contratto **fra i client** su che cosa c'è in `data`: l'app Android,
il web e il desktop devono scrivere e leggere gli stessi campi nello stesso modo.

Il server non valida nulla di ciò che segue, tranne che `data` sia un oggetto entro il limite (4 KiB per una nota,
16 KiB per una task).

**Con una [chiave API](API.md#chiavi-api) il server è un client anche lui.** La sincronizzazione continua a non
guardare dentro `data`; le route `/v1/agent/…` invece leggono e scrivono i campi di questo documento
(`internal/cloud/content.go`), perché i permessi di una chiave si dicono in quei termini (completare, rischedulare,
fissare) e un programma non deve conoscere `data` per rispettarlo. Lo fanno con le regole qui sotto: ciò che non
conoscono lo lasciano intatto, leggono con tolleranza, scrivono come scrive l'app, e fanno ciò che l'app fa quando
salva una task (`fitTask`, `updateTask`) o la completa (`completeOccurrence`, `Recurrence.next`,
`HabitProgress.completed`). **Un cambiamento di questo documento, o di quelle regole dell'app, va portato anche lì**,
con i suoi test in `internal/cloud/keys_test.go`.

## Regole comuni

- **`schema`** (intero) dice la versione di questo documento con cui `data` è stato scritto: oggi `1`.
- **Ciò che non capisci, lo rimandi intatto.** Un client conserva il `data` ricevuto così com'è e, all'invio, vi
  sovrascrive solo i campi che conosce. Un'app più vecchia non cancella i campi scritti da una più nuova.
- **Lettori tolleranti.** Un campo assente vale il suo default; un valore sconosciuto vale il default più innocuo
  (un `type` ignoto è una nota di testo). Un client non rifiuta mai un record per il suo `data`.
- **Un campo nuovo si aggiunge**, con un default che lascia invariato il comportamento di chi non lo conosce, senza
  alzare `schema`. `schema` sale solo quando cambia il significato di un campo esistente.
- I nomi seguono quelli dei backup dell'app (`Backup.taskJson`, `noteJson`), con le date in ISO 8601 al posto dei
  giorni dall'epoca: un solo vocabolario per file e rete.
- Il server restituisce `data` **uguale come JSON**, non byte per byte: l'ordine delle chiavi e gli spazi possono
  cambiare. Un client non confronta `data` come testo.
- In uno space condiviso `data` è di tutti: fissare, archiviare, completare valgono per ogni membro.

## Nota

```json
{
  "schema": 1,
  "type": "note",
  "pinned": false,
  "archived": false,
  "tags": ["idee"],
  "created_at": "2026-10-01T08:00:00Z"
}
```

| Campo | Tipo | Default | Significato |
| --- | --- | --- | --- |
| `type` | `"note"`, `"list"`, `"template"`, `"bookmark"` | `"note"` | Che cos'è la nota. Qualsiasi altro valore si legge come `"note"` |
| `pinned` | booleano | `false` | Fissata in cima. Un template non è mai fissato |
| `archived` | booleano | `false` | In archivio: fuori dall'elenco, ancora cercata. Un template non è mai archiviato |
| `tags` | lista di stringhe | `[]` | Al massimo 3, senza ripetizioni a meno di maiuscole |
| `created_at` | istante o `null` | `null` | Quando la nota è stata creata; `null` per le note di prima che si conservasse |

Liste, bookmark e template **sono note**: stessa tabella, stesso contratto, stesse versioni. Cambia solo che cosa
c'è nel corpo.

| `type` | Che cosa c'è in `text.body` |
| --- | --- |
| `note` | Markdown |
| `list` | Markdown: una riga `- ` o `- [ ] ` per voce |
| `template` | Markdown riutilizzabile; sta in Template, non in Note |
| `bookmark` | Markdown: link, descrizione e immagine del sito, seguiti dalle note personali |

Il testo (`text.title`, `text.body`) non sta in `data`: è una parte a sé della nota, con la sua revisione. Gli a
capo sono `\n`; il server non li riscrive.

Le colonne derivate dell'app (anteprima, conteggi delle cose da fare, tag di filtro, allegati, miniature) **non**
viaggiano: ogni client le ricalcola dal testo.

### Immagini

Il testo cita un'immagine come `img/<sha256>.<estensione>`. Chi manda il testo dichiara in `text.blobs` le immagini
che usa, perché il server non legge il Markdown:

```json
{"file": "3a7b…f0.webp", "w": 1200, "h": 800, "bytes": 183402}
```

`file` è l'impronta SHA-256 del contenuto in esadecimale minuscolo, un punto e l'estensione (`webp`, `png`, `jpg`,
`jpeg`, `gif`). `w` e `h` permettono a chi riceve di riservare lo spazio prima di scaricare.

## Task

```json
{
  "schema": 1,
  "title": "Scrivere il capitolo 2",
  "desc": "",
  "due": "2026-11-17",
  "time": "5:00 PM",
  "deadline": null,
  "deadlineTime": "",
  "prio": 2,
  "durationMinutes": 90,
  "tags": [],
  "who": "",
  "location": "",
  "done": false,
  "started": false,
  "reminders": ["before 30"],
  "recurrence": null,
  "habit": {"total": 0, "streak": 0, "best": 0},
  "source": ""
}
```

| Campo | Tipo | Default | Significato |
| --- | --- | --- | --- |
| `title` | stringa | `""` | Il titolo |
| `desc` | stringa | `""` | La descrizione |
| `due` | data `AAAA-MM-GG` o `null` | `null` | Il giorno per cui è pianificata; `null` la lascia in Inbox |
| `time` | stringa | `""` | L'ora, com'è scritta nell'app (`"5:00 PM"`) |
| `deadline` | data o `null` | `null` | Il giorno entro cui va fatta |
| `deadlineTime` | stringa | `""` | L'ora della scadenza; vuota per qualsiasi ora di quel giorno |
| `prio` | intero 1–4 | `4` | 1 urgente, 4 nessuna |
| `durationMinutes` | intero o `null` | `null` | Quanto dura, da un minuto a un giorno |
| `tags` | lista di stringhe | `[]` | Al massimo 3 |
| `who` | stringa | `""` | A chi è assegnata: vedi sotto |
| `location` | stringa | `""` | Il luogo, per nome |
| `done` | booleano | `false` | Completata |
| `started` | booleano | `false` | Avviata a mano |
| `reminders` | lista di stringhe | `[]` | I promemoria, nel formato dell'app |
| `recurrence` | oggetto o `null` | `null` | La ricorrenza, come nel backup |
| `habit` | oggetto | zeri | L'avanzamento dell'abitudine |
| `source` | stringa | `""` | Le parole da cui è nata, com'erano allora: della nota da cui è stata estratta, o quelle scritte in Add quando l'AI l'ha riordinata con Tidy (da Pallino 0.24) |

Non stanno in `data`, perché il server li custodisce: `project_id`, `note_id`, `parent_id` (nella busta).

L'**ordine manuale** non si sincronizza: ogni dispositivo tiene il suo, e un record che arriva entra dove l'app
mette quelli appena creati.

### `who`: a chi è assegnata una task

Sul filo `who` è una di tre cose:

| Valore | Significato |
| --- | --- |
| `""` | Nessuno |
| un UUID in minuscolo | La **membership** di un membro dello space: l'`id` di `members` nell'istantanea degli space |
| qualsiasi altra stringa | Il nome di una persona senza account, com'è scritto |

- **`"me"` non viaggia mai.** In locale l'app può continuare a tenere `me`; all'invio lo traduce nella propria
  `membership_id` di quello space, e alla ricezione traduce la propria `membership_id` in `me`. Vale in ogni space,
  anche in quelli non condivisi: ogni space ha la membership del suo owner. Così «me» sul telefono di un altro
  membro non indica la persona sbagliata.
- Le **persone** di uno space, per chi assegna una task, sono i suoi membri (dall'istantanea) più i nomi liberi.
- Una membership che non è più fra i membri (la persona è uscita) si mostra con l'ultimo nome noto, o come persona
  sconosciuta: il server non tocca `who` quando un membro esce, perché non lo legge.
- Un nome libero non può avere la forma di un UUID.

## Che cosa non viaggia

L'icona e il colore che ciascuno dà a uno space viaggiano, ma non in `data`: sono il `look` dello space, di un account
solo ([API.md](API.md#icona-e-colore-di-ciascuno)).

Restano per dispositivo, e nessun client li mette in `data`: ordine manuale, cestino, preferenze, orari degli
space, bozza di Add, chiavi AI, luoghi, persone senza account dello space, ricerche recenti, colonne derivate.
