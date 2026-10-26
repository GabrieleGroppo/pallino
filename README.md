# Capture – prototype Android (Kotlin + Jetpack Compose)

Prototipo nativo del design "Task app – Capture & Tasks". Nessun backend: i dati
sono in memoria e si azzerano quando l'app viene chiusa.

## Cosa funziona

**Capture**
- Campo task con riconoscimento del linguaggio naturale (in inglese, come nel design):
  `tomorrow 5pm`, `by friday`, `p1`…`p4`, `#tag`, `@nome`, `at luogo`.
  I chip sotto il campo e i tile si accendono man mano che scrivi.
- Pulsante unico: con testo diventa invio e salva il task nella lista Tasks.
- Doppio tap per passare da task a nota; anche i pulsanti Task / Note.
- Swipe verticale per cambiare spazio (University / Personal / Rotaract), il colore cambia.
- Swipe verso destra (o tap sulla barra di ricerca) per aprire Search.
- Note in Markdown: `# titolo`, `- elenco`, `- [ ] to-do`, `> citazione`, `**grassetto**`, `_corsivo_`;
  tile Checklist / Heading / Bold / List / Pin e anteprima con to-do spuntabili.
- Barra sopra la tastiera durante la scrittura, in due varianti (A: riga scorrevole,
  B: tile in alto + suggerimenti). Si cambia dal pulsante **G** → Prototype settings.

**Voce (simulata)**: tieni premuto il microfono e rilascia, oppure scorri in su per
bloccarlo, o tocca una volta per la modalità mani libere. Viene inserita una frase di esempio.

**Search**: ricerca testuale su task e note, filtri Tutti/Task/Note e per spazio,
domande tipo "What's due this week?", "Rotaract tasks assigned to me".
Swipe a sinistra o il tasto indietro per tornare.

**Tasks**: elenco raggruppato per giorno, filtro per spazio, task spuntabili,
foglio Filtri (priorità, "Assigned to me", "Hide completed").

**Non implementato**: impostazioni spazio, profilo, riconoscimento vocale reale, persistenza.

## Compilare l'APK

Serve JDK 17+ e l'Android SDK (API 35).

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Oppure, fai push del repository su GitHub: il workflow `.github/workflows/build-apk.yml`
compila l'APK e lo pubblica come artifact `taskapp-prototype-apk` della run.

## Anteprime

Rese con Compose Desktop, quindi il font differisce leggermente da quello di Android.

| Capture | Task riconosciuto | Nota |
|---|---|---|
| ![](docs/preview/1_capture.png) | ![](docs/preview/2_capture_text.png) | ![](docs/preview/3_note_preview.png) |
| **Ascolto** | **Search** | **Tasks** |
| ![](docs/preview/4_listening.png) | ![](docs/preview/5_search.png) | ![](docs/preview/6_tasks.png) |
