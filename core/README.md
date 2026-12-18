# Add shared by Android and Pallino Web

Android consumes the JVM 17 artifact of this Kotlin Multiplatform module through `implementation(project(":core"))`. The Svelte client can load its ES module at runtime. Both compile the same sources under `src/commonMain`. There is no Android SDK, Compose, SQL, network or browser dependency in the rules. The two targets currently configured are JVM and JavaScript.

- Edit the rules in [TaskParse.kt](src/commonMain/kotlin/me/pallino/logic/add/TaskParse.kt) and its helpers. The host supplies the current local time, the saved places, the user's day parts and the calendar primitives. Dates are epoch days and moments are local epoch minutes. No time zone conversion takes place.
- [Android](../app/src/main/java/me/pallino/logic/tasks/TaskParse.kt) maps the reading to the app's types, including `java.time`. [AddReading](src/jsMain/kotlin/AddReading.kt) exports plain values, arrays and end-exclusive UTF-16 offsets. Existing callers keep their APIs. Completing an occurrence, scheduling notifications, choosing a project and writing the result still belong to each client.
- Add portable parser cases in `src/commonTest`. Add regression examples and their expected saved fields to [contracts/add.json](contracts/add.json). Android tests read that file as a test resource. Web tests use a copy produced with the same build. The fixtures are excluded from the APK and the browser bundle.

## Build and check

Use the repository Gradle wrapper and Android's JDK. The existing Kotlin Gradle plugin supplies Multiplatform. Only the core tests depend on `kotlin("test")`. Full JS tests use system Node and npm with the test runner locked in `kotlin-js-store/package-lock.json`. Building the app and running `:core:exportAdd` do not require npm.

```sh
./gradlew :core:check :core:exportAdd
./gradlew :app:testPlayDebugUnitTest --tests '*AddContractTest' :app:assemblePlayDebug
scripts/check.sh
```

## Update the optional web parser

The export in `core/build/web/` contains `dist/add.mjs`, `dist/add.d.mts`, `contracts/add.json` and the license. The web checkout builds from its last export. Refresh it explicitly when changing the shared rules. No registry or publishing step is required.

```sh
cd ../pallino-web
npm run build:core
npm run check
npm test
npm run build
npm run check:size
npx playwright test tests/core.spec.ts
```

In **Add → Core · TypeScript**, compare the current draft or select **Kotlin/JS**. Only the chosen parser runs during normal typing. Reloading returns the web tab to TypeScript. Android uses the shared parser directly.
