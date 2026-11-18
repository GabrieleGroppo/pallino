# Proposta: space condivisi (rinviata)

Aggiornamento del 14 novembre 2026: la condivisione rientra nel progetto con un piano più semplice, in
[shared-content.md](shared-content.md). Questo documento resta come riferimento per il flusso di abbinamento e gli
ospiti senza account, lì rimandati.

Rinviata il 2026-11-03. In questa iterazione ogni space appartiene soltanto
all'account che lo crea. La condivisione descritta qui era già implementata e
testata: il codice completo è nel commit `a3bc9b7` sul branch `dev`, preceduto
da `e5b2b22`. Lo schema è ancora in `migrations/002_collaboration.sql`; la `004`
lo ha poi ridotto al solo owner.

Lo space attuale è già predisposto: l'accesso passa sempre da `space_memberships`,
la creazione produce la membership `owner`, la modifica è concessa a qualsiasi
membership e l'eliminazione solo all'owner. La risposta contiene già `role` e
`membership_id`. Riattivare la condivisione aggiunge righe `member` e route, senza
riscrivere le letture.

## Recuperare il codice

```sh
git show a3bc9b7:internal/postgres/pairings.go
git show a3bc9b7:internal/postgres/collaboration.go
git show a3bc9b7:internal/httpapi/collaboration.go
git show a3bc9b7:internal/httpapi/collaboration_test.go
git show a3bc9b7:docs/API.md
git ls-tree --name-only a3bc9b7 "bruno/Pallino Cloud/Spaces/"
```

`git diff a3bc9b7 <commit di rimozione>` mostra esattamente cosa è stato tolto.

## Modello

- **Membership.** Appartiene a uno space e contiene nome e ruolo (`owner` o
  `member`). Può riferire un account oppure essere **autonoma** (`user_id` NULL):
  un ospite senza account riceve credenziali valide per quel solo space, senza
  creare un utente con email o password fittizie.
- **Sessioni.** `auth_sessions` ha esattamente un soggetto: `user_id` oppure
  `membership_id`. Rotazione e revoca restano per sessione.
- **Inviti.** `space_invitations` conserva il digest del link, la scadenza e lo
  stato attivo. Per un recupero contiene anche la membership autonoma da ricollegare.
- **Richieste.** `pairings` contiene richieste protette da un segreto distinto, un
  codice di confronto e uno stato.

Il codice breve serve al confronto umano. Il link apre una richiesta e non concede
direttamente accesso. L'approvazione dell'owner consuma il link in una transazione.
Una richiesta autenticata collega l'account esistente senza emettere sue
credenziali; una richiesta anonima crea una membership autonoma e consente un solo
ritiro della sessione. Il recupero può sostituire solo le credenziali di una
membership autonoma, mai quelle di un account.

La rimozione di una membership revoca per cascata le sessioni autonome; per un
account rimuove solo l'appartenenza. I server non conservano credenziali di server
esterni. Il client mantiene sessioni per account/server e per membership autonoma,
senza inoltrare token fra origini. Il modello non garantisce anonimato rispetto a
correlazioni tramite metadati.

## Contratto API

### Membri

| Metodo e percorso | Body / comportamento |
| --- | --- |
| `GET /v1/spaces/{space}/members` | Array di membri |
| `PATCH /v1/spaces/{space}/members/{id}` | Solo owner: `name`; `204` |
| `DELETE /v1/spaces/{space}/members/{id}` | Owner o propria uscita; `204` |

Il membro contiene `id`, `name`, `role` e, per gli account, `user_id`. Un token di
membership autonoma vede un solo space e non può creare space, gestire inviti né
usare le API account (`/v1/users/me` → `403`). I membri modificano i metadati
condivisi; solo l'owner gestisce membri e inviti. L'owner non può uscire né essere
rimosso (`404`). Rimuovere un account dallo space non revoca le sue sessioni account
né le altre membership. La versione dello space aumenta anche per i cambi ai membri,
così gli stream segnalano che va riletto l'elenco.

### Inviti e abbinamento

| Metodo e percorso | Comportamento |
| --- | --- |
| `POST /v1/spaces/{space}/invitations` | Owner: crea link, `201` |
| `GET /v1/spaces/{space}/invitations` | Owner: ultimi 100 inviti, senza segreti |
| `DELETE /v1/spaces/{space}/invitations/{id}` | Owner: revoca, `204` |
| `POST /v1/pairings/preview` | `invitation_token`; anteprima pubblica |
| `POST /v1/pairings` | `invitation_token`, `request_secret`; crea richiesta |
| `GET /v1/pairings/{id}` | Header `X-Pairing-Secret`; esito |
| `GET /v1/spaces/{space}/pairings` | Owner: richieste pendenti valide |
| `POST /v1/spaces/{space}/pairings/{id}/approve` | Owner: `name`; membership ID |
| `POST /v1/spaces/{space}/pairings/{id}/reject` | Owner: rifiuta, `204` |
| `POST /v1/pairings/{id}/claim` | Header `X-Pairing-Secret`; ritira token |
| `POST /v1/spaces/{space}/members/{id}/recovery` | Owner: crea link di recupero, `201` |

L'invito restituisce `id`, `expires_at`, `active`, `link` e, se presente,
`recovery_membership_id`. Il link è `PUBLIC_URL/invite#<segreto>`, dura 7 giorni ed
è consumato da una sola approvazione. Un QR contiene esattamente quel link. Il
client estrae il fragment e chiama preview. `PUBLIC_URL` è un'origine HTTP(S) senza
credenziali, percorso, query o fragment (default `http://localhost:8080`).

L'anteprima contiene `space_id`, `space_name`, `sender` (username dell'owner),
`expires_at` e `recovery`. Mostrare sempre anche il server al destinatario.

Il client genera un `request_secret` casuale di 256 bit, in base64url senza padding
(43 caratteri), e lo conserva prima di creare la richiesta. Il server conserva solo
il digest; riusare lo stesso segreto per un'altra richiesta dà `409`. Una richiesta
contiene `id`, un `name` temporaneo, un `code` numerico di 8 cifre (stringa: gli zeri
iniziali contano), `status` ed `expires_at`. Dopo l'approvazione aggiunge
`membership_id` e `claim_until`. Scade dopo 10 minuti, comunque entro la scadenza
dell'invito.

L'owner confronta il codice attraverso un canale riconosciuto con il destinatario,
poi approva la richiesta giusta assegnando il nome nello space. Il codice da solo
non autentica nessuno. Per gli account la lista pendente include anche `username`.
Non servono email o notifiche.

Se la creazione parte con una sessione account valida, la membership viene aggiunta
all'account e `claim` non rilascia credenziali (`409`). Se l'account è già membro,
la risposta è `{"status":"already_member","membership_id":"..."}` e l'invito non
viene consumato. L'owner riceve `403`. Un Authorization presente ma non valido dà
`401`, senza diventare una richiesta anonima. Una credenziale di membership non può
chiedere accesso ad altri space (`403`).

Senza Authorization nasce una richiesta autonoma. Dopo l'approvazione si consulta
l'esito con `X-Pairing-Secret` e si ritirano i token con `claim`, una sola volta ed
entro 10 minuti. Gli stati sono `pending`, `approved`, `claimed`, `rejected` ed
`expired`, quest'ultimo calcolato alla lettura. Un link scaduto, revocato o
consumato restituisce `410`; decisioni o ritiri non più validi restituiscono `409`.
All'approvazione le altre richieste pendenti dello stesso invito vengono rifiutate.

### Recupero e membership autonome senza credenziali

Il recupero vale solo per le membership autonome. Dopo il confronto e la nuova
approvazione conserva l'ID del membro e revoca tutte le vecchie sessioni e i ritiri
precedenti non ancora eseguiti. Il nome può essere riassegnato all'approvazione;
fino a quel momento il vecchio dispositivo resta autorizzato. L'owner non può
recuperare account con questo meccanismo.

Una membership autonoma possiede solo le credenziali ritirate. Dopo un logout, un
ritiro non eseguito entro 10 minuti o 90 giorni senza refresh resta nello space
senza accesso, finché l'owner non avvia un recupero o la rimuove. Il client deve
proporre l'uscita dallo space (`DELETE …/members/{id}`), non il logout.

### SSE e limiti

Per gli aggiornamenti dei membri si rilegge anche l'elenco membri. L'app aggrega
gli snapshot di account e credenziali autonome, ciascuno sul proprio server. La
rimozione di una membership chiude il suo stream.

Le route pubbliche (anteprima, creazione, esito e ritiro delle richieste) condividono
con il refresh il budget di 20 richieste al minuto per IP e per route. Il polling
consigliato è ogni 5 secondi e si ferma allo stato terminale. Ogni invito ammette al
massimo 10 richieste pendenti valide e 100 totali; ogni space ha al massimo 20 inviti
attivi. La pulizia oraria elimina richieste e inviti scaduti da oltre un giorno. Le
letture (membri, inviti, richieste, anteprima, esito) seguivano il percorso read-only
senza lock delle letture sugli space.

## Questioni aperte

- **Credenziali autonome.** Indicare in `members` se una membership autonoma ha una
  sessione attiva, così l'owner sa quando serve un recupero. Valutare la rimozione
  automatica delle approvazioni mai ritirate e il passaggio da membership autonoma
  ad account.
- **Proprietà.** Recupero account e trasferimento della proprietà, riconciliando
  `spaces.owner_id` con la membership owner.
- **Versioni.** Separare la versione dei membri da quella dei metadati, per evitare
  `409` spuri sulle PATCH concorrenti.
- **Schema.** Aggiungere `created_at` alle tabelle di collaborazione.
- **Backup delle credenziali.** Backup cifrato lato client, compatibile con rotazione
  e revoca. Nel frattempo il recupero passa dall'owner.
- **Client.** Link/QR con confronto e approvazione, recupero della membership,
  pagina `/invite` o gestore dei link Android, credenziali autonome nel Keystore.

## Come reintrodurla

1. Nuova migrazione: ricreare `space_invitations` e `pairings` come nella `002`.
   Riaggiungere `auth_sessions.membership_id` (FK `ON DELETE CASCADE`, indice), poi
   togliere `NOT NULL` da `auth_sessions.user_id` e ripristinare il CHECK sul
   soggetto unico. Per le membership autonome togliere `NOT NULL` anche da
   `space_memberships.user_id`.
2. Store: ripristinare `pairings.go`, i case `members.*`, `invitations.*`,
   `pairings.*` e `bump`, `Principal.MembershipID` nelle query di principal,
   membership e snapshot, e le op pubbliche in `Execute`.
3. HTTP: route, `publicOps` con il budget pubblico per route, parsing di preview e
   pair.\*, `X-Pairing-Secret`, `ErrExpired`/`ErrLimited`.
4. Aggiungere le letture a `readOnlyOps`, le pulizie a `PruneSessions`, i pairing al
   controllo `Ready`, `PUBLIC_URL` in config, `.env.example` e Compose.
5. Ripristinare dal checkpoint i test e il flusso Bruno di abbinamento.
