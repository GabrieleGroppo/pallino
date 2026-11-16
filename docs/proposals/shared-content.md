# Space condivisi e contenuti sincronizzati: piano

Stato: piano del 14 novembre 2026, **confermato il 16 novembre 2026** con le decisioni elencate in
[IMPLEMENTING.md](../IMPLEMENTING.md). Da allora il contratto è [API.md](../API.md), le responsabilità dei file sono
in [architecture.md](../architecture.md) e lo scheletro è nel codice: questo documento resta come motivazione delle
scelte. Dove dice altro valgono quei documenti; in particolare:

- le cinque decisioni della sezione 9 sono prese secondo la raccomandazione, tranne la 5 (membro rimosso o uscito),
  lasciata al client;
- i conflitti sul testo delle note sono decisi dall'ultima modifica, come dice la sezione 1, **e il server conserva
  le versioni** del testo che perde o viene sostituito (API.md, «Versioni»);
- le tombstone dei contenuti scritte prima della migrazione `009` non conoscono il loro space e restano visibili al
  solo account che le ha scritte; le migrazioni sono una per fase, in bozza in `migrations/draft/`;
- gli inviti restano utilizzabili dopo `already_member`, e una nota che cambia space rimanda il suo testo.

Questo documento porta la condivisione degli space dentro il progetto della sincronizzazione di note, task e
immagini. Completa [content-sync.md](content-sync.md), che la lasciava fuori, e ne sostituisce tre punti:

| Sezione di content-sync.md | Che cosa cambia |
| --- | --- |
| 4.2, chiave `(account, id)` per note e task | ID unici su tutto il server, come i progetti (sezione 2) |
| 6, schema del server | quello della sezione 3 |
| 7, immagini nello spazio di nomi dell'account | immagini nello space (sezione 6) |

Il resto di content-sync.md resta valido: un solo endpoint e un solo cursore, contenuto opaco in `data`, giro di
pull ordinato per tipo, collegamenti custoditi dal server, epoca e reset, limiti e lotti.

Della [proposta precedente sugli space condivisi](shared-spaces.md) resta il modello delle membership; il flusso
di abbinamento con codice di confronto e gli ospiti senza account sono rimandati (decisione 1).

## 1. Indicazioni ricevute

- Gli space condivisi devono essere utilizzabili da subito, non dopo note e task.
- L'app resta offline-first: una modifica altrui si vede dopo una sincronizzazione, non in tempo reale. SSE e FCM
  restano avvisi facoltativi e nulla in questo piano ne dipende; FCM si può lasciare spento.
- «Sincronizzazione temporale»: i conflitti li decide l'istante dell'ultima modifica, anche sul testo delle note.
  La copia in conflitto di content-sync.md 4.6 è rimandata. **Lettura da confermare.**
- Immagini: directory dietro `BlobStore`, come in content-sync.md 7.

## 2. Scelte di fondo

1. **Il contenuto appartiene allo space.** Progetti, note, task e immagini stanno in uno space; chi ha una
   membership li vede e li modifica. L'autorizzazione è una sola domanda: l'account è membro di questo space?
2. **Membri con account, sullo stesso server.** Ruoli `owner` e `member`. L'owner è uno solo e non cambia in questa
   fase.
3. **Un solo contatore di revisioni per tutto il server**, al posto di uno per account. Ogni scrittura prende il
   numero successivo; `users.revision` diventa l'ultima revisione che riguarda l'account, cioè la testa del suo
   cursore e il numero che viaggia negli avvisi.
   - Perché: una riga ha una sola revisione, ma in uno space condiviso la leggono più account. Con un contatore per
     account il cursore di un membro e la revisione della riga sarebbero in numerazioni diverse.
   - Il protocollo non cambia forma: un `since`, un `next_since`. I cursori di oggi restano validi, perché il
     contatore parte dal massimo delle revisioni esistenti.
   - Costo: il contatore unico chiede che le scritture restino in ordine, cioè il lock unico di oggi. Passare a un
     lock per space richiederà cursori per space. Il numero di revisione lascia inoltre intuire a un utente quanto
     scrive l'intero server.
   - Alternativa scartata: un contatore e un cursore per ogni space. Più pulita per scalare, ma cambia richiesta,
     paginazione e bookkeeping di ogni client.
4. **Chi entra in uno space ne riceve tutto il contenuto** al giro successivo, senza toccare le righe: la
   membership ricorda la revisione a cui è nata, e il pull manda le righe di uno space quando la riga **o** la
   membership sono più recenti del cursore.
5. **Gli ID di note e task sono unici su tutto il server**, come già quelli dei progetti.
   - Perché: con chiavi per account o per space, un membro di due space può ricevere due record diversi con lo
     stesso ID (la demo ha ID fissi, un backup conserva i suoi), e il database del telefono ne tiene uno solo.
   - Conseguenza: un ID già usato da un record che chi scrive non può vedere riceve l'esito `id_taken`, e il client
     dà al proprio record un nuovo UUID aggiornando i collegamenti. È la stessa operazione che content-sync.md 4.2
     prevede già per gli ID che non sono UUID.
   - Non serve una mappa locale→remoto: l'ID remoto resta l'ID locale.

## 3. Schema del server

Bozza per la migrazione `009`; i dettagli si fissano scrivendo i test.

```sql
-- contatore unico; users.revision resta: l'ultima revisione che riguarda l'account
CREATE TABLE sync_counter (one boolean PRIMARY KEY DEFAULT true CHECK (one), revision bigint NOT NULL);
INSERT INTO sync_counter(revision) SELECT coalesce(max(revision),0) FROM users;

-- membership (esiste già): da quale revisione il membro vede lo space
ALTER TABLE space_memberships
  ADD COLUMN revision bigint NOT NULL DEFAULT 0,
  ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();

-- space sparito per un account: eliminato dall'owner, rimosso, uscito
ALTER TABLE space_tombstones RENAME COLUMN owner_id TO user_id;   -- chiave (id, user_id)
ALTER TABLE space_tombstones ADD COLUMN reason text NOT NULL DEFAULT 'deleted'
  CHECK (reason IN ('deleted','removed','left'));

CREATE TABLE space_invitations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
  digest bytea NOT NULL UNIQUE CHECK (octet_length(digest) = 32),   -- solo l'impronta del segreto
  created_by uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL DEFAULT now() + interval '7 days',
  accepted_by uuid REFERENCES users(id) ON DELETE SET NULL,
  accepted_at timestamptz,
  revoked boolean NOT NULL DEFAULT false
);
CREATE INDEX invitations_space ON space_invitations(space_id);

-- progetti: chiave invariata; owner_id resta come «creato da» e non decide più l'accesso
CREATE INDEX projects_space_changes ON projects(space_id, revision);

CREATE TABLE notes (
  id uuid PRIMARY KEY,
  space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
  project_id uuid,
  updated_at timestamptz NOT NULL,
  revision bigint NOT NULL CHECK (revision > 0),      -- testata o testo, l'ultima
  data jsonb NOT NULL,                                -- opaco: tipo, fissata, archiviata, tag…
  title text NOT NULL,
  body text NOT NULL,
  text_updated_at timestamptz NOT NULL,
  text_revision bigint NOT NULL,
  text_hash bytea NOT NULL CHECK (octet_length(text_hash) = 32),
  blobs jsonb NOT NULL DEFAULT '[]'
);
CREATE INDEX notes_changes ON notes(space_id, revision);
CREATE INDEX notes_project ON notes(project_id) WHERE project_id IS NOT NULL;

CREATE TABLE tasks (
  id uuid PRIMARY KEY,
  space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
  project_id uuid, note_id uuid, parent_id uuid,
  updated_at timestamptz NOT NULL,
  revision bigint NOT NULL CHECK (revision > 0),
  data jsonb NOT NULL                                 -- opaco: titolo, date, ricorrenza, abitudine…
);
CREATE INDEX tasks_changes ON tasks(space_id, revision);
CREATE INDEX tasks_note ON tasks(note_id) WHERE note_id IS NOT NULL;
CREATE INDEX tasks_parent ON tasks(parent_id) WHERE parent_id IS NOT NULL;
CREATE INDEX tasks_project ON tasks(project_id) WHERE project_id IS NOT NULL;

CREATE TABLE blobs (
  space_id uuid NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
  sha256 bytea NOT NULL CHECK (octet_length(sha256) = 32),
  bytes bigint NOT NULL,
  mime text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (space_id, sha256)
);

-- content_tombstones: kind in ('project','note','task'), più space_id (lo space da cui il record è uscito),
-- chiave (kind, id, space_id), indice (space_id, revision). space_id non è una chiave esterna: la traccia
-- sopravvive allo space, come oggi quelle dei progetti di uno space eliminato.
```

`Store.Ready`, l'eliminazione dell'account e la tabella attesa nei test vanno estesi alle nuove tabelle.

## 4. Regole

### Chi vede che cosa

Un giro di pull per un account contiene:

- le righe (progetti, note, task) degli space di cui è membro, quando la revisione della riga **o** quella della sua
  membership supera `since`;
- le tombstone dei contenuti di quegli space, e degli space spariti per lui, con revisione oltre `since`, tranne
  quando può ancora vedere il record vivo (un record spostato fra due suoi space non è un'eliminazione);
- l'istantanea degli space: quelli di cui è membro, con ruolo e membri, e quelli spariti con il motivo.

Ogni scrittura in uno space porta `users.revision` di tutti i suoi membri alla nuova revisione: è ciò che sveglia
SSE e FCM, quando ci sono, e che fa da testa al cursore.

### Chi può fare che cosa

| Azione | owner | member |
| --- | --- | --- |
| Leggere, creare, modificare, eliminare progetti, note, task, immagini | sì | sì |
| Modificare nome, palette, prompt dello space | sì | no (decisione 2) |
| Invitare, revocare inviti, rimuovere membri | sì | no |
| Eliminare lo space | sì | no: può uscire |
| Cambiare il proprio nome nello space, uscire | no: l'owner non esce | sì |

Un'eliminazione dello space mandata da un membro in `deleted_spaces` viene ignorata, e lo space torna
nell'istantanea: l'app deve offrire «esci», non «elimina».

### Integrità

Valgono le regole di content-sync.md 4.5, più tre che nascono dalla condivisione:

- **Collegamenti solo dentro lo space.** Una task che cita una nota, un padre o un progetto di un altro space viene
  salvata senza quel collegamento: un membro non deve ricevere un riferimento a qualcosa che non può vedere.
- **Un record che esce da uno space** lascia lì una tombstone con lo `space_id` di partenza: chi non vede la
  destinazione lo perde, chi la vede riceve il record nel nuovo space e non la tombstone.
- **Una creazione non sposta mai un record esistente.** Una scrittura con `base_revision` zero per un ID che vive in
  un altro space riceve `id_taken`, anche se chi scrive è membro di entrambi: altrimenti la copia locale della demo
  di un membro porterebbe via la nota di un altro. Nello stesso space vale l'unione per ID di content-sync.md 5.5.

### Space che spariscono

| Evento | Sul server | Sul client del membro |
| --- | --- | --- |
| L'owner elimina lo space | tombstone dello space per ogni membro, `reason: deleted` | space e contenuto nel cestino locale |
| L'owner rimuove un membro | tombstone per quel membro, `reason: removed`; il contenuto resta nello space | decisione 5 |
| Un membro esce | tombstone per lui, `reason: left` | decisione 5 |
| L'owner elimina l'account | come l'eliminazione di ogni suo space, scritta prima della cascata | come sopra |

In nessuno di questi casi il client manda eliminazioni: riceverebbe `rejected` o `invalid_space`.

### Conflitti

Quelli di oggi per i progetti, su ogni tipo: `base_revision` uguale alla revisione corrente accetta la modifica;
altrimenti vince l'istante strettamente successivo, limitato all'orologio del server; a parità resta il server. Vale
anche per il testo delle note, che conserva revisione e impronta proprie (serve a non rimandare 500 KB per fissare
una nota, e a introdurre la copia in conflitto più avanti senza cambiare schema).

## 5. Endpoint della condivisione

| Metodo e percorso | Chi | Comportamento |
| --- | --- | --- |
| `POST /v1/spaces/{space}/invitations` | owner | `201 {id, link, expires_at}`; link monouso, 7 giorni, al massimo 20 attivi per space |
| `GET /v1/spaces/{space}/invitations` | owner | elenco senza segreti, con chi ha accettato |
| `DELETE /v1/spaces/{space}/invitations/{id}` | owner | revoca, `204` |
| `POST /v1/invitations/preview` | account | `{token}` → `{space_id, space_name, owner, expires_at}`; `410` se scaduto, usato o revocato |
| `POST /v1/invitations/accept` | account | `{token, name}` → lo space con `role: "member"`; `409 already_member`, `410` |
| `GET /v1/spaces/{space}/members` | membro | `[{id, user_id, username, name, role, joined_at}]` |
| `PATCH /v1/spaces/{space}/members/{id}` | owner o sé stesso | `{name}`, `204` |
| `DELETE /v1/spaces/{space}/members/{id}` | owner (rimuove) o sé stesso (esce) | `204`; l'owner non può uscire né essere rimosso |

- Il link è `PUBLIC_URL/invite#<segreto>`: il segreto sta nel fragment e non arriva nei log del server. Il server
  conserva solo la sua impronta. Un QR contiene esattamente quel link.
- `preview` e `accept` richiedono un account: non rivelano nulla a chi non è registrato, e condividono il limite per
  IP delle altre route con Bearer.
- L'anteprima mostra sempre il server e l'owner: chi accetta deve sapere dove sta entrando.
- Accettare, rimuovere e uscire sono scritture come le altre: nuova revisione, avviso ai membri.
- `PUBLIC_URL` torna nella configurazione (origine HTTP(S) senza percorso, default `http://localhost:8080`).

## 6. Sincronizzazione

`POST /v1/sync` resta l'unico scambio di contenuti, con la richiesta di content-sync.md 5.1 (`notes`, `tasks`,
`deleted` con `kind`, `epoch`, `page`). Con la condivisione cambia la risposta:

```json
{
  "epoch": "…", "revision": 131, "next_since": 131, "more": false,
  "spaces": {
    "spaces": [{"id": "…", "name": "Casa", "palette": 2, "prompt": "", "version": 4, "updated_at": "…",
                "role": "member", "membership_id": "…", "owner": "gabriele",
                "members": [{"id": "…", "name": "Gabriele", "role": "owner"},
                            {"id": "…", "name": "Anna", "role": "member"}]}],
    "deleted": [{"id": "…", "deleted_at": "…", "reason": "removed"}],
    "rejected": []
  },
  "projects": [], "notes": [], "tasks": [], "deleted": [],
  "outcomes": [{"kind": "note", "id": "…", "code": "id_taken"}]
}
```

- Uno space nuovo nell'istantanea porta tutto il suo contenuto nello stesso giro.
- Uno space in `deleted` con `reason` `removed` o `left` sparisce dal telefono senza che il client mandi nulla.
- Esito nuovo: `id_taken`. `foreign_id` resta per i progetti, con lo stesso significato.
- `invalid_space` vale anche per uno space di cui non si è più membri.

### Immagini

`PUT`, `GET` e `HEAD /v1/spaces/{space}/blobs/{sha256}`, per i membri dello space. Stanno nello space e non
nell'account, perché i membri devono poter scaricare le immagini delle note condivise. Il resto è content-sync.md 7:
il contenuto è la chiave, il server verifica impronta, dimensione e tipo, niente deduplicazione fra space diversi
visibile al client, `missing_blobs` nell'esito, worker proprio fuori dal giro di sync, directory dietro `BlobStore`.
Quando una nota cambia space il server copia i riferimenti alle sue immagini nello space di arrivo: il file è lo
stesso, il client non ricarica nulla.

### Capacità

`GET /v1/capabilities` annuncia in `sync` anche `sharing: true`, così un client non mostra gli inviti contro un
server che non li ha.

## 7. Che cosa chiede ai client

- **Cambiare ID** a una nota o task su `id_taken`, aggiornando i collegamenti locali.
- **Istantanea degli space:** ruolo, owner e membri per ogni space; uno space sparito con `reason` non è
  un'eliminazione da rimandare. Oggi uno space che il server non ha viene ricreato: con la condivisione, uno space
  da cui si è stati rimossi tornerebbe come `rejected` e l'app ne farebbe una copia con un nuovo ID. La decisione 5
  dice che cosa deve succedere invece.
- **Azioni per ruolo:** un membro vede «esci» al posto di «elimina», e non modifica i metadati dello space.
- **Inviti:** creare e mostrare link e QR, aprire `/invite#…` (gestore dei link su Android, pagina nella PWA),
  anteprima e conferma.
- **Persone:** vedi la decisione 4.
- Restano le richieste di content-sync.md: `epoch` e ripartenza su `reset_required`, esito `invalid`, bookkeeping di
  note e task, percorso a righe.

## 8. Fasi

Ogni fase è consegnabile da sola. Sostituiscono quelle di content-sync.md 10 dalla 1 in poi; la 0 (V1, V2, V3) è
fatta sul server nel commit `2d1f3dc`.

1. **Protocollo.** Contatore unico e revisione della membership, giro ordinato con `until` e `page`, `kind` nelle
   eliminazioni, `capabilities.sync`, limiti e scadenze per route, fixture di contratto. Nessun contenuto nuovo:
   space e progetti girano sul protocollo nuovo.
2. **Condivisione.** Inviti, membri, ruoli, space spariti con il motivo, tombstone con lo space di partenza. Con i
   soli progetti è già provabile da due account.
3. **Note.** Tabella, integrità, testo con revisione propria.
4. **Task.** Tabella e collegamenti.
5. **Immagini.** `BlobStore`, route nello space, worker, pulizia, quota.
6. **Luoghi.** Le persone arrivano con i membri nella fase 2.
7. **Scala.** Potatura delle tombstone, gzip, lock: quando le misure lo chiedono.

L'app segue fase per fase; il web può entrare dopo la fase 2.

## 9. Da decidere

| # | Decisione | Raccomandazione | Alternativa |
| --- | --- | --- | --- |
| 1 | Inviti | link monouso che un account registrato accetta direttamente | il flusso del commit `a3bc9b7`: approvazione dell'owner con codice di confronto e ospiti senza account. Più sicuro se il link trapela, molto più lavoro su server e app |
| 2 | Ruoli | `owner` e `member`; il membro modifica il contenuto ma non nome, prompt, membri ed eliminazione dello space | lasciare i metadati a ogni membership, come fa il codice oggi; un ruolo di sola lettura, più avanti |
| 3 | ID di note e task unici sul server | sì, con `id_taken` e nuovo UUID sul client | chiave per account o per space, con una mappa locale→remoto in ogni client |
| 4 | `who: "me"` nelle task | in uno space condiviso `who` porta l'ID della membership, che ogni client traduce in «me»; le persone dello space sono i membri più i nomi liberi | lasciare i nomi liberi: «me» sul telefono di un altro membro indicherebbe la persona sbagliata |
| 5 | Membro rimosso o uscito | space e contenuto nel cestino locale | restano al membro come copia privata, con un nuovo ID |

Da confermare anche la lettura di «sincronizzazione temporale» della sezione 1.
