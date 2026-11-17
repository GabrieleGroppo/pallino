package com.gabriele.pallino

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The layers depend on each other only as the architecture says (docs/MVVM.md, .claude/skills/architecture): the UI and
 * the application logic never reach the database or the rules that edit it (DataEditor, Room); logic and data never
 * use Compose.
 */
class ArchitectureTest {
    private val root = File("src/main/java/com/gabriele/pallino")

    private fun sources(dir: String) = File(root, dir).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    private fun File.path() = relativeTo(root).path
    private fun File.imports() = readLines().filter { it.startsWith("import ") }

    /** Screens still built on DataEditor and the shared globals: none left. */
    private val legacyScreens = emptySet<String>()

    @Test
    fun theUiNeverReachesTheDatabaseOrTheStore() {
        val forbidden = Regex("^import (com\\.gabriele\\.pallino\\.data\\.(DataEditor|Spaces|spaceOf|spaceFor|spaceIndex|local\\.|legacy\\.)|com\\.gabriele\\.pallino\\.data\\.\\w+\\.store\\.|androidx\\.room|android\\.database)")
        val offenders = (sources("ui") + sources("logic") + sources("notify") + sources("background")).filter { it.path() !in legacyScreens }
            .filter { f -> f.imports().any(forbidden::containsMatchIn) || f.readText().contains("DataEditor") }
        assertTrue("UI files reaching the store or the database: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun viewModelsUseRepositoriesOnly() {
        val offenders = sources("ui").filter { it.name.endsWith("ViewModel.kt") }
            .filter { f -> f.readText().let { "DataEditor" in it || Regex("\\bSpaces\\b|Appearance\\.").containsMatchIn(it) || "android.content.Context" in it } }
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
    fun dataNeverUsesCompose() {
        val offenders = sources("data").filter { f -> f.imports().any { it.startsWith("import androidx.compose") } }
        assertTrue("Data using Compose: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun roomStaysInTheDataLayer() {
        val offenders = (sources("ui") + sources("logic") + sources("notify") + sources("background"))
            .filter { f -> f.imports().any { it.startsWith("import androidx.room") || it.contains(".data.local.") } }
        assertTrue("Room outside the data layer: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test
    fun theLegacyListOnlyShrinks() {
        val missing = legacyScreens.filter { !File(root, it).exists() }
        assertTrue("Files gone from the code but still listed as legacy (take them out): $missing", missing.isEmpty())
    }
    @Test fun aiRuntimeAndRawProtocolStayInsideTheLocalImplementation() {
        val offenders = sources("").filter { file ->
            !file.path().startsWith("data/ai/local/") && file.imports().any { it.contains("com.google.ai.edge.litertlm") }
        }
        assertTrue("AI runtime outside implementation: ${offenders.map { it.path() }}", offenders.isEmpty())
        val contracts = sources("data/ai").filter { !it.path().contains("/local/") }
        assertTrue(contracts.all { file -> file.imports().none { it.startsWith("import android.") || it.startsWith("import androidx.") } })
    }

    @Test fun theAiEnginesAndTheKeyStayBehindTheContracts() {
        val implementation = Regex("^import com\\.gabriele\\.pallino\\.data\\.(ai\\.(local|remote)|remote|secure)\\.")
        val offenders = (sources("ui") + sources("logic") + sources("notify") + sources("background")).filter { f -> f.imports().any(implementation::containsMatchIn) }
        assertTrue("AI engines, HTTP or the Keystore reached outside the data layer: ${offenders.map { it.path() }}", offenders.isEmpty())
    }

    @Test fun pallinoCloudIsKnownByItsInterfaces() {
        val cloud = "account|spaces|sync|push"
        val inRemote = Regex("^data/($cloud)/remote/")
        val remote = Regex("^import com\\.gabriele\\.pallino\\.data\\.($cloud)\\.remote\\.")
        val store = Regex("^import com\\.gabriele\\.pallino\\.data\\.(spaces|sync)\\.local\\.")
        // the root (PallinoApp) makes each part once; everything else sees contracts and models, never an API, a DTO
        // or the session's keeper
        val reaching = sources("").filter { it.path().contains(File.separatorChar) && !inRemote.containsMatchIn(it.path()) }
            .filter { f -> f.imports().any(remote::containsMatchIn) }
        assertTrue("Pallino Cloud's remote sources reached outside them: ${reaching.map { it.path() }}", reaching.isEmpty())
        // and what talks to the account works on the stores' interfaces, not on Room
        val onRoom = sources("data").filter { inRemote.containsMatchIn(it.path()) }.filter { f -> f.imports().any(store::containsMatchIn) }
        assertTrue("Pallino Cloud's sync reaching the Room stores: ${onRoom.map { it.path() }}", onRoom.isEmpty())
    }
}
