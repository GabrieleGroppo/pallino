package me.pallino.logic.notes

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import org.junit.Assert.assertEquals
import org.junit.Test

/** A note in one project or in none, as core/contracts/note-projects.json has it for the web too. */
class NoteProjectsTest {
    private val contract = Json.parseToJsonElement(javaClass.getResource("/note-projects.json")!!.readText()).jsonObject
    private val space = SpaceId(contract.getValue("space").jsonPrimitive.content)
    private val projects = contract.getValue("projects").jsonArray.map { p -> p.jsonObject.let { Project(ProjectId(it.text("id")!!), SpaceId(it.text("space")!!), it.text("name")!!) } }

    private fun Map<String, JsonElement>.text(key: String) = getValue(key).jsonPrimitive.contentOrNull
    private fun places(e: JsonElement) = e.jsonObject.let { o -> NotePlaces(o.text("project")?.let(::ProjectId), o.getValue("tags").jsonArray.map { it.jsonPrimitive.content }, o.text("body")!!) }

    @Test fun aNoteIsInOneProjectOrInNone() = contract.getValue("cases").jsonArray.map { it.jsonObject }.forEach { case ->
        val name = case.text("name")
        val note = places(case.getValue("note"))
        assertEquals(name, case.text("is"), projectOfNote(space, note.project, note.tags, projects)?.id?.value)
        val then = case["then"] ?: return@forEach
        val here = projects.filter { it.space == space }
        val chosen = case["choose"]?.takeIf { it != JsonNull }?.let { id -> here.single { it.id.value == id.jsonPrimitive.content } }
        assertEquals(name, places(then), when {
            "leaves" in case -> outOfProjects(note, here)
            chosen != null -> inProject(note, chosen, here)
            else -> inNoProject(note, here)
        })
    }
}
