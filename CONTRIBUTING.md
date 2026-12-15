# Contribuire a Pallino

Grazie dell'interesse! Pallino è un progetto personale in beta (versioni `0.x`): segnalazioni, idee e pull request sono
benvenute. Le issue e le pull request possono essere in italiano o in inglese.

## Segnalare un bug o proporre un'idea

- Prima cerca tra le [issue](../../issues) se c'è già.
- Per un bug scrivi la versione di Pallino (Profilo), il telefono e la versione di Android, i passi per riprodurlo,
  cosa ti aspettavi e cosa è successo. Uno screenshot aiuta molto.
- Non incollare nelle issue dati personali, note private, token o password.
- Una vulnerabilità non va in una issue pubblica: segui [SECURITY.md](SECURITY.md).

## Compilare

Servono il JDK 25 e l'Android SDK. Il flavor `foss` non usa i servizi Google e non chiede nessuna configurazione:

```bash
./gradlew assembleFossDebug
scripts/check.sh   # test e lint, da far passare prima di ogni pull request
```

Tutto il resto (flavor, firma, emulatori, CI) è in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

## Una pull request

Il progetto segue **GitFlow**: `main` contiene solo le versioni rilasciate, il lavoro entra in `dev`.

1. Fai un fork e crea un branch `feature/<cosa-fa>` da `dev`, in kebab-case (es. `feature/note-history`).
2. Una modifica per pull request, piccola quando si può. Per cambiamenti grandi apri prima una issue per parlarne.
3. Rispetta l'architettura descritta in [docs/MVVM.md](docs/MVVM.md) e nella skill
   [`architecture`](.claude/skills/architecture/SKILL.md): codice diviso per livello e poi per dominio
   (`ui/notes`, `logic/notes`, `data/notes`), la persistenza dietro interfacce di repository.
4. Aggiungi o aggiorna i test della logica che cambi.
5. Se l'utente nota il cambiamento, aggiungi una riga in [CHANGELOG.md](CHANGELOG.md) sotto `[Unreleased]`, nella
   sezione giusta (Added, Changed, Fixed, ...). Test, documentazione e refactor non hanno riga.
6. Le modifiche al database, al formato dei file `.pallino` e dei backup, al protocollo di sync o alla sintassi di Add
   devono restare compatibili con i dati esistenti: vedi la skill [`semver`](.claude/skills/semver/SKILL.md).
7. Apri la pull request verso `dev` e spiega cosa cambia e come l'hai provato (meglio con uno screenshot, se tocca
   la UI).

## Licenza

Contribuendo accetti che il tuo codice sia distribuito con la licenza del progetto,
**GNU AGPL v3.0 o successiva** ([LICENSE](LICENSE)), con il permesso aggiuntivo in
[LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md). Il nome "Pallino" e il logo non sono coperti dalla licenza.
