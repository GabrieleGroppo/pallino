# R8 for the release build (android/app/build.gradle.kts). The libraries bring their own rules (Room, kotlinx.serialization,
# WorkManager, Coil, OkHttp, Firebase); these are for what is reached by name or from native code. Each rule was needed:
# a release build was used on the emulator before and after (docs/PERFORMANCE.md, point 13).

# Debugging a crash from the field: keep the line numbers, hide the file names
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
