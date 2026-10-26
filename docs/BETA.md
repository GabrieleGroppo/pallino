# Pallino: verso la prima beta offline

Stato alla versione **0.12-beta**. La beta è *offline*: niente account, niente server, niente permesso di
rete. Tutto sta nel database SQLite del telefono, e si esporta o importa a mano.

Questo documento elenca cosa manca, in ordine di priorità. Va ricontrollato a mano sul telefono:
le schermate sono verificate su un simulatore desktop, ma gesti, tastiera, vibrazione, file picker e
menu vanno provati sul dispositivo.

## Cosa c'è già

- **Add**: linguaggio naturale (`tomorrow 5pm`, `by fri`, `!!!`, `#tag`, `&progetto`, `@nome`, `at luogo`),
  suggerimenti inline per i progetti, Preview di task e note, quick toggles disattivabili, spazi con
  swipe o pallini (con vibrazione).
- **Task**: modifica completa, subtask a due livelli per associazione, collegamento a una nota, progetto.
- **Note**: Markdown con preview, `#tag` e `&progetto` che si spostano sotto la nota, note simili e unione,
  estrazione di task, export `.md` / `.zip`.
- **Spazi**: creazione, colore, prompt, progetti, eliminazione (con spostamento o cancellazione del contenuto).
- **Focus**: classifica a regole (priorità, date, scadenze, prompt dello spazio) e Review today.
- **Dati**: backup `.json` completo, import di backup / `.md` / `.zip`, Erase all data, preferenze nel DB,
  migrazioni del database testate da v2 a v5.
- **Test**: 40 test JVM/Robolectric (parser, database, backup, spazi, subtask); CI su GitHub che fa build e test.

## Da fare prima della beta (bloccanti)

| # | Cosa | Perché | Note |
|---|------|--------|------|
| 1 | **Firma di release vera** | Oggi la release è firmata con la chiave di debug: chi installa la beta non potrà aggiornare a una build firmata bene senza disinstallare (e perdere i dati). | Creare un keystore, tenerlo fuori dal repo, usare i secret di GitHub nella CI. |
| 2 | **Voce reale o niente microfono** | Il microfono oggi inserisce una frase d'esempio: in una beta è un comportamento falso. | `SpeechRecognizer` di Android con `EXTRA_PREFER_OFFLINE` (sul Pixel funziona sul telefono), permesso `RECORD_AUDIO`. In alternativa nascondere il pulsante. |
| 3 | **Assegnatari veri** | "Luca" e "Marta" sono persone d'esempio fisse nel codice (`People`); `@nome` salva solo l'iniziale. | In una beta per una persona sola: togliere l'assegnazione o renderla testo libero (`@Luca` → "Luca"). |
| 4 | **Notifiche locali** per orari e scadenze | Un'app di task senza promemoria non è usabile ogni giorno. | WorkManager/AlarmManager, canali separati, permesso `POST_NOTIFICATIONS` (Android 13+), impostazioni nel Profilo. Già nel backlog, con le notifiche a tutto schermo. |
| 5 | **Lingua** | L'interfaccia è in inglese e il parser capisce solo l'inglese (`tomorrow`, `fri`). | Spostare i testi in `strings.xml` (oggi sono nel codice), aggiungere l'italiano e le parole italiane al parser (`domani`, `venerdì`, `entro`). |
| 6 | **Backup automatico locale** | Oggi il backup è solo manuale: un telefono perso o un errore ed è tutto perso. | Un backup `.json` giornaliero in una cartella scelta dall'utente (Storage Access Framework), gli ultimi N. È il primo passo verso l'export su Drive del backlog. Attenzione: `android:allowBackup="true"` fa già il backup automatico di Android su Google, da decidere se tenerlo e dichiararlo. |
| 7 | **Annulla per le azioni distruttive** | Unire due note cancella quella assorbita senza ritorno; anche eliminare una nota o uno spazio è definitivo. | Un cestino (archivio) per note e spazi, con "Annulla" nel toast. |
| 8 | **Prova su dispositivo dei punti nuovi** | La UI con la tastiera (quick toggles, suggerimenti `&`, menu che non chiudono la tastiera) e i pallini con vibrazione non sono verificabili sul simulatore. | Checklist manuale qui sotto. |

## Importanti, subito dopo

- **Task ricorrenti** ("ogni lunedì"), anche per le abitudini.
- **Scrittura per riga nel database** invece di riscrivere tutta la tabella a ogni modifica: va bene per
  centinaia di elementi, non per migliaia, e pesa sulla batteria.
- **Tema scuro.**
- **Task completate**: archivio o "Clear completed"; oggi restano per sempre nella lista.
- **Condividi verso Pallino**: ricevere testo da altre app (`ACTION_SEND`) come task o nota.
- **Onboarding della sintassi**: dopo il benvenuto, una schermata breve su `!!!`, `#`, `&`, `by`.
- **Ricerca**: "Ask" risponde con regole fisse; per la beta va detto chiaramente o limitato alla ricerca testuale.
- **Focus**: dire nell'interfaccia che la classifica è a regole (non un'AI).
- **Accessibilità**: TalkBack su tutte le schermate, target da 48dp, contrasto dei testi chiari sul colore.
- **Test strumentali** (Compose UI test sul telefono) per Add, Tasks e Note.
- **Crash e log locali**: senza rete, almeno un registro esportabile insieme al backup.

## Fuori dalla beta offline

- Pallino Cloud, Meeting (oggi in *Labs*, simulato e spento di default), sync, spazi condivisi, push e cron.
- AI vera: prompt dello spazio letto da un modello, Focus con l'AI, Ask semantico, chat; Gemini Nano sul Pixel 10a.
- UUID per le task, `updatedAt`/`deletedAt`, outbox: le basi per la sync.
- Export giornaliero su Google Drive.

## Checklist manuale sul telefono (0.12)

- [ ] Add, task: scrivere, aprire Date e Priority **dalla riga sopra la tastiera**: la tastiera resta su, il menu non salta.
- [ ] Add: scrivere `&` → compaiono i progetti; scegliere uno; scrivere `&nuovo` e salvare → nasce il progetto.
- [ ] Add, note: `&progetto` nel testo → la nota finisce nel progetto e la parola sparisce dal testo.
- [ ] Pallini a destra: tap e trascinamento cambiano spazio con una vibrazione per cambio; lo swipe sullo sfondo non scatta insieme.
- [ ] Profilo → Quick toggles: spegnere i tre interruttori uno per volta.
- [ ] Pagina task: *Make it a subtask of…*, *Change*, *Remove*; dal genitore *Attach a task as subtask*.
- [ ] Eliminare una nota (conferma), uno spazio pieno spostando il contenuto, uno spazio pieno eliminando tutto.
- [ ] Aggiornamento da 0.11 senza perdere dati; backup e ripristino.
- [ ] `!!!` / `!!` / `!` riconosciuti, `Ciao!` no.
