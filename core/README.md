# Add, recurring tasks, reminders and Tidy on Android and Pallino Web

Android consumes the JVM 17 artifact of this Kotlin Multiplatform module through `implementation(project(":core"))`. The Svelte client can load its ES module at runtime. Both compile the same sources under `src/commonMain`. There is no Android SDK, Compose, SQL, network or browser dependency in the rules. The two targets currently configured are JVM and JavaScript.

- Edit the rules in [TaskParse.kt](src/commonMain/kotlin/me/pallino/logic/add/TaskParse.kt) and its helpers. The host supplies the current local time, the saved places, the user's day parts and the calendar primitives. Dates are epoch days and moments are local epoch minutes. No time zone conversion takes place.
- [Android](../app/src/main/java/me/pallino/logic/tasks/TaskParse.kt) maps the reading to the app's types, including `java.time`. [AddReading](src/jsMain/kotlin/AddReading.kt) exports plain values, arrays and end-exclusive UTF-16 offsets. Existing callers keep their APIs. Each client resolves people and projects, schedules notifications and saves the result.
- [Recurrence](src/commonMain/kotlin/me/pallino/logic/recurrence/Recurrence.kt) computes the next date and habit statistics. The result tells the client which subtasks to reopen and how to shift their dates. [RepeatSchedule](src/jsMain/kotlin/RepeatSchedule.kt) exposes these rules to the browser. The client applies the changes atomically and keeps the original rows for Undo.
- [contracts/recurrence.json](contracts/recurrence.json) covers fixed dates, completion dates, weekends, short months, leap years, late completions and streaks. Android also checks 50,000 schedules against a step-by-step calculation with `java.time`.
- [ReminderSchedule](src/commonMain/kotlin/me/pallino/logic/reminders/ReminderSchedule.kt) calculates unique local reminder minutes per task and evaluates deadlines. [TaskReminders](src/jsMain/kotlin/TaskReminders.kt) is the browser adapter. Hosts resolve local minutes in their own time zone before deciding what to deliver. [contracts/reminders.json](contracts/reminders.json) has 22 cases, including midnight, daylight saving transitions, unassigned tasks and older stored time labels.
- [TidyReview](src/commonMain/kotlin/me/pallino/logic/tidy/TidyReview.kt) compares validated readings and decides which changes take effect. [TidyText](src/commonMain/kotlin/me/pallino/logic/tidy/TidyText.kt) rebuilds the preview and checks it with Add. [TidyDecision](src/jsMain/kotlin/TidyDecision.kt) exports these operations. The clients handle providers, validation, IDs and persistence. [contracts/tidy.json](contracts/tidy.json) contains 20 synthetic protocol v2 responses and expected results for offline replay.
- [MistralChat](src/commonMain/kotlin/me/pallino/logic/ai/MistralChat.kt) is Mistral's API for AI in the cloud: its addresses, what is asked and what is read in an answer. [AiStatus](src/commonMain/kotlin/me/pallino/logic/ai/AiStatus.kt) says what an HTTP status means, for every service. [MistralAi](src/jsMain/kotlin/MistralAi.kt) exports it. The host makes the exchange, with `HttpURLConnection` on Android and `fetch` in the browser, and keeps the user's key. The JSON is read and written by a small reader of its own ([Json](src/commonMain/kotlin/me/pallino/logic/ai/Json.kt)), as `org.json` is only Android's.
- Add portable parser cases in `src/commonTest`. Add regression examples and their expected saved fields to [contracts/add.json](contracts/add.json). Android tests read that file as a test resource. Web tests use a copy produced with the same build. The fixtures are excluded from the APK and the browser bundle.

## Build and check

Use the repository Gradle wrapper and Android's JDK. The existing Kotlin Gradle plugin supplies Multiplatform. Only the core tests depend on `kotlin("test")`. Full JS tests use system Node and npm with the test runner locked in `kotlin-js-store/package-lock.json`. Building the app and running `:core:exportAdd` do not require npm.

```sh
./gradlew :core:check :core:exportAdd
./gradlew :app:testPlayDebugUnitTest --tests '*AddContractTest' --tests '*Recurrence*' --tests '*HabitsTest' --tests '*Reminder*' --tests '*Tidy*' --tests '*Tidied*' :app:assemblePlayDebug
scripts/check.sh
```

## Update the optional web core

The export in `core/build/web/` contains `dist/add.mjs`, `dist/add.d.mts`, `contracts/add.json`, `contracts/recurrence.json`, `contracts/reminders.json`, `contracts/tidy.json` and the license. The web checkout builds from its last export. Refresh it explicitly when changing the shared rules. No registry or publishing step is required.

```sh
cd ../pallino-web
npm run build:core
npm run check
npm run test:recurrence
npm run test:tidy
npm run test:reminders
npm test
npm run build
npm run check:size
npx playwright test tests/core.spec.ts tests/reminders.spec.ts
```

In **Add → Core · TypeScript**, compare the current draft or select **Kotlin/JS**. The selection also applies to calendar projections, task completion, reminders and deadline checks. Compare shows the next date assuming on-time completion. Reloading returns the web tab to TypeScript. Android always uses the shared rules.
