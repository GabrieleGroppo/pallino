package com.gabriele.pallino

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The layers depend on each other only as the architecture says (docs/MVVM.md, .claude/skills/architecture): the UI and
 * the application logic never reach the database, the store or its adapters; logic and data never use Compose. The
 * code written before the migration is listed by name and leaves the lists as its screens move; nothing new may join.
 */
class ArchitectureTest {
    private val root = File("src/main/java/com/gabriele/pallino")

    private fun sources(dir: String) = File(root, dir).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    private fun File.path() = relativeTo(root).path
    private fun File.imports() = readLines().filter { it.startsWith("import ") }

    /** Screens still built on AppStore and the shared globals; they leave this list as they move to ViewModels. */
    private val legacyScreens = setOf(
        "ui/App.kt", "ui/CaptureScreen.kt", "ui/FocusScreen.kt", "ui/ImportFlow.kt", "ui/MeetingScreen.kt", "ui/NotesScreen.kt",
        "ui/PallinoInfoSheet.kt", "ui/ProfileScreen.kt", "ui/SpaceSchedulesSheet.kt", "ui/SpaceScreen.kt", "ui/TaskScreen.kt",
        "ui/TasksScreen.kt", "ui/TrashDialog.kt", "ui/WelcomeScreen.kt", "ui/NoteShortcuts.kt", "ui/NoteViews.kt",
        "ui/SpaceNavigation.kt", "ui/TaskEditor.kt",
    )

    @Test
    fun theUiNeverReachesTheDatabaseOrTheStore() {
        val forbidden = Regex("^import (com\\.gabriele\\.pallino\\.data\\.(AppStore|Spaces|local\\.|legacy\\.)|com\\.gabriele\\.pallino\\.data\\.\\w+\\.store\\.|androidx\\.room|android\\.database)")
        val offenders = sources("ui").filter { it.path() !in legacyScreens }
            .filter { f -> f.imports().any(forbidden::containsMatchIn) || f.readText().contains("AppStore") }
        assertTrue("UI files reaching the store or the database: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun viewModelsUseRepositoriesOnly() {
        val offenders = sources("ui").filter { it.name.endsWith("ViewModel.kt") }
            .filter { f -> f.readText().let { "AppStore" in it || Regex("\\bSpaces\\b|Appearance\\.").containsMatchIn(it) || "android.content.Context" in it } }
        assertTrue("ViewModels using the store, globals or a Context: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun logicIsPlainKotlin() {
        val allowed = setOf("logic/NoteLanguage.kt") // continueLists edits a TextFieldValue: it goes to the UI with the note editor
        val offenders = sources("logic").filter { it.path() !in allowed }
            .filter { f -> f.imports().any { it.startsWith("import androidx.") || it.startsWith("import android.") } }
        assertTrue("Logic using Android or Compose: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun dataUsesComposeOnlyInTheStoreAdapters() {
        val allowed = setOf("data/AppStore.kt", "data/Models.kt")
        val offenders = sources("data").filter { it.path() !in allowed && "/store/" !in it.path() }
            .filter { f -> f.imports().any { it.startsWith("import androidx.compose") } }
        assertTrue("Data using Compose: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun roomStaysInTheDataLayer() {
        val offenders = (sources("ui") + sources("logic") + sources("notify"))
            .filter { f -> f.imports().any { it.startsWith("import androidx.room") || it.contains(".data.local.") } }
        assertTrue("Room outside the data layer: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun theLegacyListOnlyShrinks() {
        val missing = legacyScreens.filter { !File(root, it).exists() }
        assertTrue("Files gone from the code but still listed as legacy (take them out): $missing", missing.isEmpty())
    }
}
