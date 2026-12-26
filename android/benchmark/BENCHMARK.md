# Baseline Profile e Macrobenchmark

Il modulo `:benchmark` misura l'app di release (R8 attivo) e genera il suo Baseline Profile: il codice dell'avvio, di
Notes e di una nota pesante, compilato in anticipo all'installazione. Punto 13 di `docs/PERFORMANCE.md`.

## Prima di tutto: i dati

I percorsi lavorano sulla nota di prova. Sul dispositivo (un solo dispositivo collegato ad `adb`):

1. installa una build dell'app firmata con la stessa chiave che userai (senza `~/.android/pallino-release.properties`
   anche la release è firmata con la chiave di debug, e si installa sopra la debug senza perdere i dati);
2. completa il benvenuto (un nome basta, offline);
3. Profilo → Import → `android/demo/pallino-heavy.json`;
4. lascia scelti tutti gli spazi, così "Analisi – appunti" è fra le note.

## Comandi

```bash
# il profilo, scritto in android/app/src/playRelease/generated/baselineProfiles/ (va committato)
./gradlew :app:generatePlayReleaseBaselineProfile

# i benchmark: avvio a freddo con e senza profilo, apertura di Notes, scrittura nella nota pesante
./gradlew :benchmark:connectedPlayBenchmarkReleaseAndroidTest
```

I risultati sono in `android/benchmark/build/outputs/connected_android_test_additional_output/`, un JSON per dispositivo; le
tracce Perfetto accanto. Sull'emulatore i benchmark girano (l'errore `EMULATOR` è soppresso in
`android/benchmark/build.gradle.kts`), ma i numeri servono a confrontare due build sulla stessa macchina, non a dire quanto è
veloce un telefono.

## Percorsi

| Test | Cosa misura |
|------|-------------|
| `StartupBenchmark.coldStartWithoutProfile` | Avvio a freddo fino alla lista delle task, senza compilazione anticipata |
| `StartupBenchmark.coldStartWithProfile` | Lo stesso con il Baseline Profile |
| `NotesBenchmark.openNotes` | Dito verso sinistra fino alle note, quella pesante a schermo, lista scorsa giù e su: durata dei frame |
| `NotesBenchmark.writeInTheHeavyNote` | Dieci lettere scritte e cancellate nella nota da 150 KB: durata dei frame |

La scrittura cancella ciò che scrive: la nota di prova resta com'è.
