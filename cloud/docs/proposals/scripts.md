# Script Lua: automazioni che osservano i dati e li aggiornano

Stato: proposta, 25 novembre 2026. Niente di quanto descritto è implementato e nessuna decisione è presa: quelle da
prendere sono nella sezione 12. Quando saranno prese, il contratto entrerà in [API.md](../API.md) prima del codice
(regola 4 di [IMPLEMENTING.md](../IMPLEMENTING.md)), e questo documento resterà come motivazione delle scelte.

Uno **script** è un piccolo programma Lua che un account salva sul server. Il server lo sveglia quando qualcosa cambia
negli space che lo script raggiunge (una task completata, una nota modificata, un progetto creato), a un orario, o a
mano, e lo script legge e scrive progetti, note e task **per l'account**, con le regole dell'app. Esempi:

- quando completo una task con il tag `palestra`, domani c'è lo stretching;
- ogni mattina alle 8 le task scadute diventano urgenti;
- una task assegnata a me in uno space condiviso finisce anche in un progetto «Da guardare»;
- una nota di tipo lista con il tag `spesa` che si svuota viene archiviata.

Riferimenti: [architettura](../architecture.md) (§12, chiavi API), [API.md](../API.md) («Chiavi API»),
[DATA.md](../DATA.md), `internal/cloud/apikey.go`, `internal/cloud/content.go`, `internal/postgres/agent.go`.

## 1. Che cosa c'è già

Le chiavi API (migrazione `015`, architecture.md §12) sono quasi tutto ciò che serve a uno script: uno script è
**una chiave che vive sul server, senza segreto**.

| Serve a uno script | C'è già | Dove |
| --- | --- | --- |
| Che cosa può fare, per space, tipo e azione | `KeyGrant`, `KeyActions`, `GrantsFault`, `KeyAccess.Check` e `Sees` | `cloud/apikey.go` |
| Perdere il permesso quando l'account esce dallo space | I grant pendono dalla membership, con `ON DELETE CASCADE` | `015_api_keys.sql` |
| Quali azioni chiede una modifica | `TaskChange.Needs`, `NoteChange.Needs` | `cloud/content.go` |
| Leggere e scrivere `data` come l'app | `ReadTask`, `ReadNote`, `ChangeTask`, `CompleteTask`, `ReopenTask`, `FollowParent`, `Recurrence.Next`, `Habit.Completed` | `cloud/content.go` |
| Elenchi filtrati e paginati | `NoteQuery`, `TaskQuery`, `KeyNotes`, `KeyTasks` | `cloud/apikey.go`, `postgres/agent.go` |
| Una scrittura uguale a quella di un telefono | `writeTask`, `writeNote`, `writeProject`, le eliminazioni, `settleLinks`; revisioni, tombstone, avvisi SSE e FCM | `postgres/agent.go`, `postgres/sync_*.go` |
| Il confine della transazione | `writeAs`, `readAs`, `keyWrite`, `keyRead` | `postgres/tx.go`, `postgres/keys.go` |
| Un processo che si sveglia dopo un commit | `Store.Changes()`, come fa `internal/push` | `postgres/events.go` |

## 2. Che cosa manca

1. **Sapere che cosa è cambiato.** Il server tiene solo lo stato attuale. «Questa task è stata completata» non è
   scritto da nessuna parte; per una ricorrente non resta nemmeno `done`, perché torna da fare alla data successiva.
   Lo si sa solo nel momento della scrittura: `writeTask` ha in mano `cur` (com'era) e `t.Data` (com'è adesso).
2. **Un motore Lua** chiuso in una sandbox.
3. **Un esecutore** che sveglia gli script, li fa girare entro un budget e applica ciò che chiedono.
4. **Il fuso dell'utente** per gli orari e per `today`, che il server oggi non conosce.

## 3. Architettura

```text
write (sync, chiave, script) ──▶ content_changes      un evento per record cambiato, nella stessa transazione
                                       │ cursore per script
internal/runner ──▶ internal/script (VM Lua)          fuori dal lock, legge da un'istantanea
                                       │ un piano di scritture
                               ApplyPlan              una sola write: controllo di revisione, origine = lo script
```

Le scelte che reggono il resto:

- **Pianifica, poi applica.** Lua non gira mai sotto il lock comune (regola 7). Legge da un'istantanea
  `REPEATABLE READ` senza lock e accumula le scritture in un piano. Alla fine il piano si applica tutto o niente, in
  una transazione con il lock, con la revisione che lo script ha letto. Se intanto un telefono ha cambiato un record
  del piano, il run si annulla e si rifà da un'istantanea nuova, al massimo due volte.
- **Un registro dei cambiamenti** (outbox). La tabella `content_changes` viene scritta dove `writeTask`,
  `writeNote`, `writeProject`, le eliminazioni e `settleLinks` prendono una revisione: un solo punto per sync, chiavi
  e script. Gli script la leggono con un cursore, con lo stesso principio di SSE: l'avviso sveglia, il cursore fa
  testo, e un avviso perso non perde nulla.
- **Una scrittura di uno script è una scrittura dell'account.** Come per le chiavi: `updated_by` è la membership
  dell'account, e i telefoni la ricevono al giro successivo come quella di un altro suo dispositivo. Il protocollo
  di sync non cambia.

Le dipendenze fra package restano quelle di architecture.md §2. I tipi e l'interfaccia `ScriptHost` stanno in
`cloud`, puri. `postgres` implementa `ScriptHost` senza sapere che esiste Lua. Solo `internal/script` importa il
motore, e solo `cmd/api` collega tutto.

```text
cmd/api ──▶ internal/runner ──▶ internal/script ──▶ (motore Lua)
   │              │                   │
   │              └──────────────────▶ internal/cloud ◀── internal/postgres
   └──▶ internal/httpapi ──────────────────▲
```

## 4. I contratti Go

### `internal/cloud/change.go`: che cosa è cambiato

Funzioni pure, provate senza database.

```go
// ChangeType is what happened to a record, as a script reads it.
type ChangeType string

const (
	ChangeCreated   ChangeType = "created"
	ChangeUpdated   ChangeType = "updated"
	ChangeCompleted ChangeType = "completed" // a task done, or the occurrence of a recurring one completed
	ChangeReopened  ChangeType = "reopened"  // a task done back to do
	ChangeMoved     ChangeType = "moved"     // into another space
	ChangeDeleted   ChangeType = "deleted"
)

// Change is one record changed by one write, as content_changes keeps it.
type Change struct {
	Revision    int64
	Kind        Kind
	ID, SpaceID string
	Type        ChangeType
	// Fields are the fields that changed, named as the API of keys names them ("due", "tags", "title"…).
	Fields []string
	Origin Origin
	At     time.Time
}

// Origin is who made a change.
type Origin struct {
	// MembershipID is the account in the record's space; empty when it is no longer a member.
	MembershipID string
	// KeyID and ScriptID are empty for a device.
	KeyID, ScriptID string
	// Depth is 0 for a person, and n+1 for a script woken by a change of depth n.
	Depth int
}

// TaskChangeOf compares a task's data before (nil when created) and after, read with ReadTask. A recurring task
// completed (the same task, its day later, habit.total one more) is ChangeCompleted, not ChangeUpdated.
func TaskChangeOf(before, after []byte) (ChangeType, []string)

// NoteChangeOf does the same for a note: header and text, as ReadNote reads them.
func NoteChangeOf(before, after NoteView) (ChangeType, []string)
```

### `internal/cloud/script.go`: lo script, i suoi trigger, il suo piano

```go
// Script is a Lua program an account keeps on the server.
type Script struct {
	ID, Name, Source string
	Enabled          bool
	// Timezone is an IANA name: the day of today and of the schedules. The server does not know the user's zone.
	Timezone string
	Triggers []Trigger
	// Grants use the vocabulary of keys, and GrantsFault checks them.
	Grants []KeyGrant
	// DisabledReason says why the server turned it off (too many failed runs); empty otherwise.
	DisabledReason string
}

// Trigger is when a script wakes: on a change (Kinds not empty), or at a time (At not empty), never both.
type Trigger struct {
	Kinds []Kind
	Types []ChangeType // empty: every type
	At    string       // "08:00", in the script's zone
	Days  []time.Weekday
}

// Matches reports whether a change wakes the script: of a kind and type the trigger names, not written by the
// script itself, and of a depth below l.ScriptDepth.
func (t Trigger) Matches(c Change, scriptID string, l Limits) bool

// NextAt is the first instant after after at which a scheduled trigger fires in loc. A time a change of clock
// skips fires at the first instant after it; a time it repeats fires once.
func (t Trigger) NextAt(loc *time.Location, after time.Time) time.Time

// ScriptFault says what makes a script unusable, as the field of a 400, or "":
// "name", "source" (too long), "timezone", "triggers", then GrantsFault.
func ScriptFault(s Script, l Limits) string

// ScriptHost is what a script reads, from one snapshot. postgres implements it with the script's KeyAccess.
type ScriptHost interface {
	Spaces(ctx context.Context) ([]ReachedSpace, error)
	Projects(ctx context.Context, space string) ([]Project, error)
	Notes(ctx context.Context, q NoteQuery) ([]Note, bool, error)
	Note(ctx context.Context, id string) (Note, error)
	Tasks(ctx context.Context, q TaskQuery) ([]Task, bool, error)
	Task(ctx context.Context, id string) (Task, error)
}

// Plan is what one run asks to write, applied all or nothing.
type Plan struct {
	Writes []PlannedWrite
	Log    []string
}

// PlannedWrite is one write of a plan.
type PlannedWrite struct {
	Kind Kind
	Op   string // create, change, complete, reopen, delete
	// ID is the record's; for create, an ID the plan gave it, which later writes of the same plan may link to.
	ID, SpaceID string
	Task        *TaskChange
	Note        *NoteChange
	Name        string // a project's
	// Revision is the one the script read: if the record has another, the run starts again.
	Revision int64
}

// ScriptRun is one run, as the account reads it.
type ScriptRun struct {
	ID, ScriptID    string
	StartedAt       time.Time
	Took            time.Duration
	Trigger         string // change, schedule, manual
	Status          string // ok, failed, conflict, budget, skipped
	Changes, Writes int
	Error           string
	Log             []string
}
```

I limiti stanno in `cloud.Limits`, accanto a quelli delle chiavi:

| Campo | Valore proposto | Che cosa limita |
| --- | --- | --- |
| `AccountScripts` | 20 | Script di un account |
| `ScriptSourceBytes` | 64 KiB | Sorgente di uno script |
| `ScriptRunTime` | 2 s | Tempo di un run, letture comprese |
| `ScriptReads` | 500 | Chiamate di lettura di un run |
| `ScriptWrites` | 50 | Scritture del piano di un run |
| `ScriptLogBytes` | 16 KiB | Log di un run |
| `ScriptChanges` | 100 | Cambiamenti consegnati a un run; gli altri al successivo |
| `ScriptDepth` | 3 | Profondità oltre cui un cambiamento non sveglia nessuno script |
| `ScriptRunsPerHour` | 120 | Run di uno script in un'ora |
| `ScriptFailures` | 5 | Run falliti di fila prima che il server spenga lo script |
| `ScriptRuns` | 50 | Run conservati per script |

### `internal/script`: il motore

L'unico package che importa il motore Lua.

```go
// Input is what wakes a run.
type Input struct {
	Trigger string // change, schedule, manual
	Changes []cloud.Change
	// Today is the day in the script's zone; Now the database's clock.
	Today, Now time.Time
}

// Check compiles a source without running it: the error carries the line, for the 400 of a save.
func Check(src string) error

// Run runs a script on in, reading through h, within l, and returns its plan. It writes nothing.
func Run(ctx context.Context, src string, in Input, h cloud.ScriptHost, k cloud.KeyAccess, l cloud.Limits) (cloud.Plan, error)
```

`Run` controlla subito, con `KeyAccess` e `Needs`, le azioni di ogni scrittura: l'errore arriva con la riga Lua
che l'ha chiesta, invece che alla fine. `ApplyPlan` le controlla di nuovo nella sua transazione.

### Lo store

In `httpapi/store.go`, la gestione con la sessione, come `KeyStore`:

```go
type ScriptStore interface {
	CreateScript(ctx context.Context, token []byte, passwordHash string, s cloud.Script, l cloud.Limits) (cloud.Script, error)
	Scripts(ctx context.Context, token []byte) ([]cloud.Script, error)
	Script(ctx context.Context, token []byte, id string) (cloud.Script, error)
	// UpdateScript changes what is not nil; grants ask for the password.
	UpdateScript(ctx context.Context, token []byte, passwordHash, id string, u cloud.ScriptUpdate, l cloud.Limits) (cloud.Script, error)
	DeleteScript(ctx context.Context, token []byte, id string) error
	ScriptRuns(ctx context.Context, token []byte, id string) ([]cloud.ScriptRun, error)
	// TestScript runs a script on a change the caller describes and returns its plan, writing nothing.
	TestScript(ctx context.Context, token []byte, id string, in cloud.ScriptInput, run cloud.ScriptRunner) (cloud.Plan, error)
}
```

Per l'esecutore, in `internal/runner`:

```go
type Store interface {
	// ClaimScripts takes up to n scripts with something to do (changes past their cursor in the spaces they
	// reach, or a schedule due), leased for d, skipping those another process holds (FOR UPDATE SKIP LOCKED).
	ClaimScripts(ctx context.Context, n int, d time.Duration) ([]Job, error)
	// Snapshot opens a read-only transaction as the script: the host reads from it until done is called.
	Snapshot(ctx context.Context, scriptID string) (h cloud.ScriptHost, k cloud.KeyAccess, done func(), err error)
	// ApplyPlan writes the plan as one write of the script's account, with the script as origin, and moves its
	// cursor to upTo. ErrConflict when a record has a revision other than the one the plan read.
	ApplyPlan(ctx context.Context, scriptID string, p cloud.Plan, upTo int64, today time.Time, l cloud.Limits) error
	// FinishRun records the run, moves the cursor when nothing was written, keeps the last l.ScriptRuns runs and
	// turns the script off after l.ScriptFailures failed runs in a row.
	FinishRun(ctx context.Context, r cloud.ScriptRun, upTo int64, l cloud.Limits) error
}
```

`ApplyPlan` passa dagli stessi passi di `KeyCreateTask`, `KeyChangeTask` e degli altri metodi di `agent.go`. Per
non ripeterli, i loro corpi diventano funzioni che prendono `(tx, st, k, …)`: i metodi delle chiavi le chiamano
una per transazione, `ApplyPlan` tutte in una.

## 5. Il registro dei cambiamenti

Bozza di migrazione, `016_content_changes.sql`:

```sql
-- One record changed by one write: what scripts read with their cursor. Written only while scripts are on, kept
-- for 7 days. space_id, key_id and script_id are not foreign keys: the trace outlives what it names, as the
-- tombstones do.
CREATE TABLE content_changes (
 revision bigint NOT NULL,
 kind text NOT NULL CHECK (kind IN ('project', 'note', 'task')),
 id uuid NOT NULL,
 space_id uuid NOT NULL,
 type text NOT NULL CHECK (type IN ('created', 'updated', 'completed', 'reopened', 'moved', 'deleted')),
 fields text[] NOT NULL DEFAULT '{}',
 membership_id uuid,
 key_id uuid,
 script_id uuid,
 depth smallint NOT NULL DEFAULT 0,
 at timestamptz NOT NULL,
 PRIMARY KEY (revision, kind, id)
);
CREATE INDEX content_changes_space ON content_changes(space_id, revision);
```

- **Quando si scrive.** In ogni punto che dà una revisione nuova a un record: le scritture e le eliminazioni della
  sync e delle chiavi, `ApplyPlan`, `settleLinks` (un collegamento svuotato è un `updated` con il suo campo). Una
  sync che non cambia nulla non scrive nulla, come oggi non notifica.
- **Che cosa non si scrive.** Il contenuto di uno space eliminato non produce un evento per record: con lo space va
  la membership, e con lei i grant di ogni script dell'account.
- **Origine.** `syncState` porta l'origine della richiesta: la membership per sync e chiavi, più `key_id` per una
  chiave, più `script_id` e la profondità per uno script. Così si chiude anche la voce del backlog «tenere traccia di
  quale chiave ha scritto», almeno per il registro.
- **Potatura.** Nella pulizia oraria di `cmd/api`, le righe più vecchie di 7 giorni. Uno script con il cursore sotto
  la riga più vecchia, perché spento o fallito a lungo, riparte dalla testa con un run `skipped` che lo dice.
- **Costo.** Una `INSERT` per record cambiato, nella transazione che c'è già. Con `SCRIPTS=disabled` non si scrive
  nulla, e un server che non usa gli script resta identico a oggi.

## 6. L'esecuzione

Bozza di migrazione, `017_scripts.sql`:

```sql
CREATE TABLE scripts (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
 name text NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
 source text NOT NULL,
 enabled boolean NOT NULL DEFAULT false,
 timezone text NOT NULL,
 triggers jsonb NOT NULL,
 -- The last revision of content_changes the script has seen: at creation, the head of the server, so that a new
 -- script does not replay the past.
 cursor bigint NOT NULL,
 next_at timestamptz,
 failures int NOT NULL DEFAULT 0,
 disabled_reason text,
 leased_until timestamptz,
 created_at timestamptz NOT NULL DEFAULT now(),
 updated_at timestamptz NOT NULL DEFAULT now()
);

-- As api_key_grants: a grant hangs on the account's membership, and goes with it.
CREATE TABLE script_grants (
 script_id uuid NOT NULL REFERENCES scripts(id) ON DELETE CASCADE,
 membership_id uuid NOT NULL REFERENCES space_memberships(id) ON DELETE CASCADE,
 kind text NOT NULL CHECK (kind IN ('project', 'note', 'task')),
 actions text[] NOT NULL CHECK (cardinality(actions) > 0),
 PRIMARY KEY (script_id, membership_id, kind)
);

CREATE TABLE script_runs (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 script_id uuid NOT NULL REFERENCES scripts(id) ON DELETE CASCADE,
 started_at timestamptz NOT NULL,
 took_ms int NOT NULL,
 trigger text NOT NULL,
 status text NOT NULL,
 changes int NOT NULL,
 writes int NOT NULL,
 error text NOT NULL DEFAULT '',
 log text NOT NULL DEFAULT ''
);
CREATE INDEX script_runs_script ON script_runs(script_id, started_at DESC);
```

`keyAccess` (`postgres/keys.go`) diventa una funzione che legge i grant da `api_key_grants` o da `script_grants`
e restituisce lo stesso `cloud.KeyAccess`, con `KeyID` o `ScriptID`. Tutto ciò che usa `KeyAccess` resta com'è.

Un run, dall'inizio alla fine:

1. **Sveglia.** `internal/runner` si sveglia su `Store.Changes()`, accorpando per circa un secondo come
   `internal/push`, e ogni minuto per gli orari.
2. **Chi deve girare.** `ClaimScripts` prende gli script accesi che hanno cambiamenti oltre il cursore negli space
   che raggiungono, o un `next_at` passato, e li affitta per 30 secondi con `FOR UPDATE SKIP LOCKED`: due repliche
   non fanno girare lo stesso script. Un numero fisso di worker (2) li esegue.
3. **Filtro.** I cambiamenti oltre il cursore, al massimo `ScriptChanges`, passano da `Trigger.Matches`. Se nessuno
   corrisponde il cursore avanza e Lua non parte.
4. **Lua.** `Snapshot`, poi `script.Run` con un contesto di `ScriptRunTime`: un `on_change` per ogni cambiamento,
   in un solo stato Lua e un solo piano.
5. **Applicazione.** `ApplyPlan` con il lock, in una transazione; il cursore avanza nella stessa transazione. Se c'è
   un conflitto si torna al punto 4, al massimo due volte, poi il run è `conflict` e si riprova alla sveglia
   successiva.
6. **Esito.** `FinishRun` registra il run. Dopo `ScriptFailures` run falliti di fila lo script si spegne, con il
   motivo in `disabled_reason`.

Contro i cicli, tre difese:

- un cambiamento scritto da uno script non sveglia lo script stesso;
- la profondità cresce a ogni passaggio fra script, e da `ScriptDepth` in su non sveglia più nessuno;
- `ScriptRunsPerHour` ferma uno script che si sveglia troppo spesso: i run oltre il limite aspettano l'ora dopo.

In uno space condiviso uno script vede anche i cambiamenti degli altri membri, e le sue scritture portano la
membership del suo account, come quelle di una chiave.

## 7. Lua, lato utente

Lo script definisce le funzioni dei suoi trigger. I record hanno gli stessi campi del JSON di API.md («Note e task
come le vede una chiave»): giorni `AAAA-MM-GG`, ore `HH:MM`, `prio` 1–4.

```lua
-- Quando completo una task con il tag "palestra", domani c'è lo stretching
function on_change(e)
  if e.kind ~= "task" or e.type ~= "completed" then return end
  local t = pallino.tasks.get(e.id)
  if not pallino.has_tag(t, "palestra") then return end
  pallino.tasks.create{ space_id = t.space_id, title = "Stretching",
                        due = pallino.days(pallino.today(), 1), prio = 3 }
end

-- Ogni mattina alle 8: le scadute diventano urgenti
function on_schedule(e)
  for _, s in ipairs(pallino.spaces()) do
    for t in pallino.tasks.each{ space_id = s.id, done = false,
                                 due_to = pallino.days(pallino.today(), -1) } do
      if t.prio ~= 1 then pallino.tasks.update(t.id, { prio = 1, revision = t.revision }) end
    end
  end
end
```

| Funzione | Che cosa fa | Azione chiesta |
| --- | --- | --- |
| `on_change(e)` | Chiamata per ogni cambiamento che sveglia lo script. `e` ha `kind`, `id`, `space_id`, `type`, `fields`, `revision`, `by` | |
| `on_schedule(e)` | Chiamata a un orario. `e` ha `at` | |
| `on_run(e)` | Chiamata da «Esegui ora» | |
| `pallino.spaces()` | Gli space che lo script raggiunge, con membri e azioni | |
| `pallino.projects.list(space_id)`, `create{…}`, `rename(id, name)`, `delete(id)` | Come le route dei progetti di una chiave | `read`, `create`, `rename`, `delete` |
| `pallino.notes.list{…}`, `each{…}`, `get(id)` | Elenco senza `body`, iteratore che pagina da sé, nota con `body` | `read` |
| `pallino.notes.create{…}`, `update(id, {…})`, `delete(id)` | | `create`; `edit` e `organize` per campo; `delete` |
| `pallino.tasks.list{…}`, `each{…}`, `get(id)` | Filtri di `TaskQuery`: `q`, `done`, `due_from`, `due_to`, `project_id`, `note_id`, `parent_id` | `read` |
| `pallino.tasks.create{…}`, `update(id, {…})`, `delete(id)` | | `create`; `edit` e `reschedule` per campo; `delete` |
| `pallino.tasks.complete(id)`, `reopen(id)` | Come `{"done": true}` e `{"done": false}`: una ricorrente torna alla data successiva | `complete` |
| `pallino.today()`, `pallino.now()`, `pallino.days(day, n)` | Il giorno nel fuso dello script, l'istante, un giorno più n | |
| `pallino.has_tag(record, tag)`, `pallino.null`, `pallino.log(…)` | Tag senza maiuscole; il valore che svuota un campo; il log del run (anche `print`) | |

- **`pallino.null`.** Una tabella Lua non può tenere `nil`, quindi per svuotare un campo (una data, un
  collegamento, la ricorrenza) si scrive `due = pallino.null`, che diventa `cloud.Cleared`.
- **Le letture non vedono il piano.** Dentro un run, `get` e `list` leggono l'istantanea, non le scritture
  pianificate. `create` restituisce l'ID che il piano dà al record nuovo, e le scritture successive dello stesso
  piano possono usarlo come `parent_id` o `note_id`.
- **Gli errori.** Un'azione che manca, un campo che il record non può prendere o un budget superato fermano il run
  con la riga Lua, e nulla viene scritto.

### Sandbox

- Si aprono solo `base`, `string`, `table` e `math`, senza `load`, `loadstring`, `dofile`, `loadfile`, `require`,
  `module`, `getfenv`, `setfenv`, `collectgarbage` e `string.dump`. Niente `os`, `io`, `debug`, `package` né
  `coroutine`, e nessun accesso alla rete o ai file.
- Uno stato Lua nuovo per ogni run, chiuso alla fine: fra un run e l'altro non resta nulla.
- Il contesto ferma la VM a `ScriptRunTime`. Gli stack hanno una dimensione massima, `string.rep` ha un tetto, e
  ogni chiamata a `pallino.*` consuma il budget.
- Uno script si salva solo se compila (`script.Check`); un errore di sintassi è un `400` con la riga.

## 8. Gestione

Route proposte, con la sessione come per le chiavi:

| Metodo e percorso | Comportamento |
| --- | --- |
| `POST /v1/scripts` | `{"name","source","timezone","triggers","grants","enabled","password"}`; `201` con lo script |
| `GET /v1/scripts` | `200 {"scripts": […]}`, senza `source` |
| `GET /v1/scripts/{script}` | `200`, con `source` |
| `PATCH /v1/scripts/{script}` | `name`, `source`, `timezone`, `triggers`, `enabled`; `grants` con `password` |
| `DELETE /v1/scripts/{script}` | `204`, con i suoi run |
| `POST /v1/scripts/{script}/test` | `{"trigger","change"}`; `200 {"writes": […], "log": […], "error"}`: la prova a vuoto, non scrive nulla |
| `POST /v1/scripts/{script}/run` | `202`: lo esegue appena può, con `on_run` |
| `GET /v1/scripts/{script}/runs` | `200 {"runs": […]}`, gli ultimi `ScriptRuns`, dal più recente |

- I grant si danno e si cambiano con la password, come per le chiavi, e con lo stesso limite di frequenza del
  login. La sorgente e l'accensione no: uno script non porta nulla fuori dal server, e il suo log lo legge solo
  l'account.
- Queste route hanno un limite del body proprio, come le immagini: 16 KiB non bastano per una sorgente da 64 KiB.
- Uno script di un altro account, o sconosciuto: `404`. Oltre `AccountScripts`: `409 too_many_scripts`.
- `GET /v1/capabilities` annuncia gli script solo quando sono accesi:

```json
"scripts": {"language": "lua-5.1", "scripts": 20, "source_bytes": 65536, "run_ms": 2000,
            "reads": 500, "writes": 50, "depth": 3}
```

Configurazione: `SCRIPTS=disabled|enabled`, facoltativa, `disabled` per default, documentata nel README, in
`.env.example` e in `deploy/pallino.env.example`. Con `disabled` le route rispondono `404`, il registro non si
scrive e l'esecutore non parte.

## 9. Orari e fuso

- Ogni script ha un `timezone` IANA, scelto dal client (quello del dispositivo) e cambiabile. È il giorno di
  `pallino.today()` e il `today` di `CompleteTask` e `ChangeTask`.
- Un trigger pianificato è `{"at": "08:00", "days": ["mon", "tue", …]}`, giorni vuoti per ogni giorno. Basta per
  i casi d'uso pensati; un'espressione cron completa si può aggiungere dopo senza rompere nulla.
- `Trigger.NextAt` calcola `next_at` nel fuso, cambi d'ora compresi, ed è una funzione pura con i suoi test.
- L'immagine è Alpine, che non ha la base dei fusi: `import _ "time/tzdata"` in `cmd/api` la incorpora nel binario
  (circa 450 KB, libreria standard, nessuna dipendenza nuova).

## 10. Rischi

| Rischio | Che cosa lo contiene |
| --- | --- |
| Il motore non ha un limite di memoria né di istruzioni, solo il contesto | Tempo breve, `string.rep` limitato, uno stato per run, `SCRIPTS` spento per default. Dopo: Lua in un processo figlio con `GOMEMLIMIT` (sezione 11, fase 8) |
| `ApplyPlan` tiene il lock comune, che ordina tutte le scritture del server | Al massimo `ScriptWrites` scritture, nessun Lua sotto il lock, worker fissi |
| Una `INSERT` in più nel percorso della sync | Solo con gli script accesi, nella transazione che c'è già |
| Script che si svegliano a vicenda | Le tre difese della sezione 6 |
| Uno script e un telefono che completano la stessa ricorrente | Il controllo di revisione di `ApplyPlan` per lo script; per il telefono vince l'ultima modifica, come oggi (il punto debole dei contatori dell'abitudine, BACKLOG.md) |
| Molti account con molti script | `AccountScripts`, `ScriptRunsPerHour`, worker fissi |

## 11. Fasi

Ognuna si consegna da sola e lascia il server funzionante, ognuna su un suo ramo `feature/*` che torna in `dev`.

| # | Fase | Contenuto | Finita quando |
| --- | --- | --- | --- |
| 0 | Contratto | Decisioni della sezione 12 in IMPLEMENTING.md; sezione «Script» in API.md; righe nuove in architecture.md; scheletro con le firme commentate e i test saltati | API.md descrive ogni route, campo e codice; tutto compila |
| 1 | Regole pure | `cloud/change.go`, `cloud/script.go`: `TaskChangeOf`, `NoteChangeOf`, `Matches`, `NextAt`, `ScriptFault`, i limiti | Test unitari, senza database |
| 2 | Motore | `internal/script`: sandbox, conversione fra tabelle Lua e `TaskChange`/`NoteChange`, `Check`, `Run`; la dipendenza Lua entra qui | Test con un `ScriptHost` finto: sorgente e cambiamenti danno il piano atteso; la sandbox respinge `os`, `load`, i cicli infiniti |
| 3 | Registro | `016`, `content_changes` scritta in ogni punto della sezione 5; `SCRIPTS`; potatura oraria | Ogni scrittura della sync e delle chiavi produce l'evento giusto; una sync senza cambiamenti nessuno |
| 4 | Gestione | `017`, `ScriptStore`, route della sezione 8, prova a vuoto, capacità; `keyAccess` per chiavi e script | Test delle route su PostgreSQL vero; la prova a vuoto non scrive nulla |
| 5 | Esecutore | `internal/runner`, `ClaimScripts`, `Snapshot`, `ApplyPlan`, `FinishRun`; corpi di `agent.go` riusabili | Un telefono completa una task con `/v1/sync`, lo script ne crea un'altra, il telefono la riceve al giro dopo; due script che si rimpallano si fermano a `ScriptDepth` |
| 6 | Orari | Trigger `at`/`days`, `next_at`, `time/tzdata` | `NextAt` provato sui cambi d'ora; uno script delle 8 gira alle 8 del suo fuso |
| 7 | pallino-web | Pagina «Automazioni»: editor CodeMirror con la modalità Lua, permessi per space, trigger, «Prova», «Esegui ora», log dei run, motivo dello spegnimento | Test e2e contro il server vero (`test:cloud`) |
| 8 | Dopo | Lua in un processo figlio; su Android elenco, interruttore e log; uno strumento MCP che esegue uno script | Da decidere |

Ogni fase finisce come le altre (IMPLEMENTING.md, regola 10): `gofmt`, `go vet`, staticcheck,
`go test -race -count=1 ./...` con `TEST_DATABASE_URL`, `Store.Ready` esteso alle tabelle nuove, `TestDeleteAccount`
esteso a `scripts`, `script_grants` e `script_runs`.

**Versione.** Tutto è «Added»: route nuove, un campo nuovo nelle capacità, una variabile facoltativa, migrazioni che
aggiungono solo tabelle. È MINOR (0.8.0 se arriva in una release sola), e nessun telefono deve cambiare: le scritture
di uno script gli arrivano come quelle di un altro dispositivo dell'account.

## 12. Decisioni da prendere

| # | Tema | Proposta | Alternativa |
| --- | --- | --- | --- |
| 1 | Motore Lua | `github.com/yuin/gopher-lua`: Go puro, Lua 5.1, il build resta con `CGO_ENABLED=0`. È un'eccezione alla regola 9 («nessuna dipendenza nuova»), da scrivere in IMPLEMENTING.md e architecture.md §1, confinata a `internal/script` | Un processo esterno che parla `/v1/agent` con una chiave: nessuna dipendenza nel server, ma niente eventi «completata», niente piano atomico e un segreto da custodire fuori |
| 2 | Chi li usa | `SCRIPTS=disabled` per default, li accende l'operatore | Sempre accesi per ogni account |
| 3 | Permessi | Tabella `script_grants`, con `keyAccess` che legge l'una o l'altra | Uno script come riga di `api_keys` senza segreto: meno tabelle, ma `digest` non più obbligatorio e le chiavi «finte» da nascondere da elenco e limite |
| 4 | Trigger della prima versione | Cambiamenti, orari, esecuzione manuale | Solo cambiamenti, gli orari dopo |
| 5 | Password | Per i grant, come per le chiavi; non per sorgente e accensione | Anche per la sorgente |
| 6 | Scritture del piano visibili alle letture dello stesso run | No: le letture vedono l'istantanea | Sì, sovrapponendo il piano all'istantanea: più comodo, più codice e più casi da provare |
| 7 | Durata del registro | 7 giorni | Più lunga, con più spazio |
| 8 | Dove si scrivono | pallino-web; su Android al più elenco, interruttore e log | Anche Android, con un editor |

## 13. Fuori dalla prima versione

- Richieste HTTP in uscita, email e push mandate da uno script.
- Versioni delle note e immagini lette da uno script (la stessa domanda è aperta per le chiavi, BACKLOG.md punto 9).
- Script di uno space invece che di un account, e script che si importano a vicenda.
- Trigger su membri, inviti e space.
- Spostare record fra space: le chiavi non lo fanno, e nemmeno gli script.
