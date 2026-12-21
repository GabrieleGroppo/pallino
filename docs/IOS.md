# Piano di portabilità iOS (Kotlin Multiplatform)

Data: 5 novembre 2026. Obiettivo: riutilizzare l'architettura MVVM e i contratti esistenti (`docs/MVVM.md`) per portare Pallino su iOS con **Kotlin Multiplatform (KMP)** e **Compose Multiplatform**, senza regressioni di prestazioni, sicurezza o stabilità su Android.

L'AI on-device (`litertlm`) è fuori dal perimetro iniziale su iOS (`AiExtraction.RuntimeUnavailable`); le regole locali e l'AI Cloud (`CloudAiProvider`) restano invece attive e condivise su entrambe le piattaforme.

---

## 1. Sintesi di riuso del codice

Su ~26.800 righe in 228 file Kotlin:

| Layer | Dimensione attuale | Riuso su iOS | Note |
| :--- | :--- | :--- | :--- |
| **`logic/`** | 38 file (~3.530 righe) | **~98%** | Già privo di import Android (`ArchitectureTest.logicIsPlainKotlin`). |
| **`data/`** | 110 file (~7.490 righe) | **~85%** | Contratti, `DataEditor`, Room (`androidx.room` 2.8 KMP), sync, DTO e Gemini già isolati. |
| **`ui/` (ViewModel)** | 14 file (~2.230 righe) | **~95%** | Già privi di `Context` e Room (`ArchitectureTest.viewModelsUseRepositoriesOnly`). |
| **`ui/` (Compose)** | 57 file (~12.600 righe) | **~85%** | 47 file su 57 usano solo Compose standard; 10 file richiedono `expect`/`actual`. |
| **Totale condivisibile** | **219 file (~25.800 righe)** | **~85–90%** | Con Compose Multiplatform (~45–50% se si opta per UI in SwiftUI). |

Il codice specifico iOS (`iosMain`) da scrivere ex novo è inferiore a **700 righe** ed è confinato dietro interfacce già esistenti.

---

## 2. Dipendenze, performance e sicurezza

Nessuna libreria ridondante in parallelo; si consolida ciò che è già nel progetto (`gradle/libs.versions.toml`):

1. **Unificazione JSON su `kotlinx-serialization-json` (già presente)**
   - Sostituire `org.json.JSONObject` / `JSONArray` in `Backup.kt`, `DataEditor.kt`, `Recurrence.kt`, `SpaceSchedules.kt`, `Trash.kt`, `TaskExtractionProtocol.kt`, `AiHttp.kt`, `MistralApi.kt` e `GeminiApi.kt` con `kotlinx.serialization.json`.
   - *Effetto*: parsing tipizzato a compile-time, zero allocazioni di `HashMap` intermedie, migliore velocità su Android e compatibilità nativa iOS.
2. **Rimozione di `org.jsoup:jsoup` (0 dipendenze sostitutive)**
   - Usato solo in `WebBookmarkPreviewRepository.kt` per leggere `<title>` e i tag `<meta>` OpenGraph/Twitter nell'`<head>`.
   - Sostituire con un estrattore Kotlin puro (~40 righe) sui primi KB dell'HTML: superficie di attacco ridotta a zero e nessuna dipendenza Java/terze parti.
3. **Standard library Kotlin 2.x (0 dipendenze nuove)**
   - `java.util.UUID` → `kotlin.uuid.Uuid`.
   - `java.time.Instant`, `java.time.Duration` → `kotlin.time.Instant`, `kotlin.time.Duration`.
4. **Calendario multiplatform (`org.jetbrains.kotlinx:kotlinx-datetime`)**
   - Unica libreria JetBrains da aggiungere per `LocalDate`, `LocalTime`, `LocalDateTime`, `DayOfWeek`, `MonthDay` e `TimeZone`.
   - Su Android è una `value class` inline sopra `java.time.*` (zero impatto su CPU e memoria).
5. **Archivi `.zip` per export/import `.pallino`**
   - Isolare la compressione/decompressione zip (`ImportFiles.kt`, `Exporter.kt`) dietro un'interfaccia `ZipArchive` (implementata con `java.util.zip` in `androidMain` e `okio` o `zlib` di sistema in `iosMain`).
6. **Sicurezza e Rete native del sistema operativo**
   - **Segreti**: Android mantiene `KeystoreCipher` (Android Keystore hardware AES-GCM); iOS usa il **Keychain** nativo (`SecItemAdd` / `SecItemCopyMatching`).
   - **Rete / TLS**: Android mantiene `HttpURLConnection`; iOS usa `NSURLSession` dietro le stesse interfacce `HttpTransport` ed `EventStream`.

---

## 3. Fasi di lavoro

Le **Fasi 1–4** si eseguono e verificano interamente su Linux (test unitari + emulatore `Pixel_10`), mantenendo l'app Android funzionante a ogni passo. La **Fase 5** richiede macOS con Xcode per la compilazione e prova su simulatore iOS.

### Fase 1 — Pulizia di `logic/` per `commonMain` (eseguibile su Linux)
- Spostare `continueLists` (che usa `TextFieldValue` di Compose) da `logic/NoteLanguage.kt` al package `ui/notes`, rimuovendo l'unica eccezione in `ArchitectureTest.logicIsPlainKotlin`.
- Migrare date e orari in `logic/` e nei modelli di `data/` da `java.time.*` a `kotlinx-datetime` + un'interfaccia `AppClock` multiplatform.
- Estrarre la lettura/scrittura zip da `logic/transfer/ImportFiles.kt` dietro un contratto multiplatform.
- Sostituire `java.net.URI` nei bookmark (`logic/bookmarks`) con un parser URL in Kotlin puro.
- **Verifica**: suite test completa (`./gradlew testPlayDebugUnitTest`), lint e verifica su `Pixel_10`.

### Fase 2 — Pulizia di `data/` per `commonMain` (eseguibile su Linux)
- Convertire tutti gli usi di `org.json.*` (`Backup.kt`, `DataEditor.kt`, `Recurrence.kt`, `SpaceSchedules.kt`, `Trash.kt`, `TaskExtractionProtocol.kt`, `GeminiApi.kt`, `AiHttp.kt`, `MistralApi.kt`) a `kotlinx.serialization.json`.
- Sostituire `org.jsoup` in `WebBookmarkPreviewRepository.kt` con un parser Kotlin puro per `<title>` e `<meta>` e rimuovere `jsoup` da `gradle/libs.versions.toml`.
- Sostituire `java.util.UUID` con `kotlin.uuid.Uuid` e `java.security.MessageDigest` (se usato solo nei modelli locali) con implementazione `expect`/`actual`.
- Isolare `PallinoDatabase` builder con `BundledSQLiteDriver` / factory per piattaforma, lasciando `Entities.kt`, `DataDao.kt`, `RoomPersistence.kt`, `RoomStore.kt` e `DataEditor.kt` privi di import `android.*`.
- Lasciare `data/legacy/` (`LegacyImporter`, `LegacyDatabase`) e `data/ai/local/LiteRtAiProvider.kt` nel solo source set Android.
- Aggiornare `ArchitectureTest.kt` per vietare nuovi import `java.*`, `android.*` e `org.json.*` nei file destinati a `commonMain`.
- **Verifica**: tutti i test di backup (v1–v8), sync, merge e Room verdi; prova su `Pixel_10`.

### Fase 3 — Astrazione dei 10 file `ui/` con dipendenze Android (eseguibile su Linux)
Separare le chiamate Android dirette nei 10 file UI tramite interfacce / funzioni `expect`/`actual`:
- `ui/Exporter.kt`: condivisione e salvataggio file.
- `ui/ProfilePhoto.kt`: decodifica e ridimensionamento immagine avatar.
- `ui/notes/ExtractionWaitingMascot.kt`: animazione di attesa (vector Android su Android, animazione Compose su iOS).
- `ui/App.kt`, `ui/capture/CaptureScreen.kt`, `ui/profile/ProfileScreen.kt`: apertura impostazioni di sistema, richiesta permessi microfono/notifiche e formato orario 12/24h.
- `ui/common/EntryScope.kt`: ciclo di vita dello scope per voce senza dipendere direttamente da `android.app.Activity`.
- **Verifica**: test Compose/Robolectric e prova su `Pixel_10`.

### Fase 4 — Riorganizzazione dei source set KMP (`commonMain`, `androidMain`, `iosMain`)
- Configurare il modulo condiviso con `commonMain`, `commonTest`, `androidMain` e `iosMain`.
- Spostare `logic/`, `data/` (esclusi `legacy`, `secure` e `ai/local`), ViewModel e schermate Compose in `commonMain`.
- Mantenere in `androidMain`: `MainActivity`, `PallinoApp`, `KeystoreCipher`, `LiteRtAiProvider`, `LegacyImporter`, `HttpURLConnection` transport, `AlarmManager`/`Notifier`, `WorkManager` (`SyncWorker`) e `SpeechRecognizer`.
- **Verifica**: build Play/FOSS Android identiche alle attuali, tutti i test e controllo su `Pixel_10`.

### Fase 5 — Implementazioni native iOS (`iosMain`) e target Xcode (richiede macOS)
Implementare i contratti di piattaforma in `iosMain` (~600–700 righe totali):
1. **Sicurezza (`SessionVault`, `AiKeyVault`)**: wrapper sul Keychain iOS (`Security.framework`).
2. **Rete (`HttpTransport`, `EventStream`, `NetworkMonitor`)**: `NSURLSession` per richieste REST e stream SSE `/v1/events`; `NWPathMonitor` per lo stato della connessione.
3. **Database (`PallinoDatabase`)**: istanziazione Room su `NSDocumentDirectory` con `BundledSQLiteDriver`.
4. **Notifiche e Promemoria (`Notifier`, `ReminderAlarms`)**: `UNUserNotificationCenter` con azioni interattive (`Done` / `Snooze`) registrate sulle categorie iOS.
5. **Background Sync e Push**: `BGAppRefreshTaskRequest` (`BGTaskScheduler`) e registrazione token APNs verso `/v1/devices/me`.
6. **Voce (`SpeechCapture`)**: `SFSpeechRecognizer` + `AVAudioEngine`.
7. **AI Locale (`LocalModelRepository`, `AiProvider`)**: stub che restituisce `AiExtraction.RuntimeUnavailable` (mentre regole e Gemini Cloud funzionano da `commonMain`).
8. **Target iOS (`iosApp`)**: `MainViewController` con `ComposeUIViewController` e verifica su iOS Simulator.
