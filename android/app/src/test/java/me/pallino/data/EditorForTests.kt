package me.pallino.data

/* What tests ask of the data, which no page does. */

/** Says who the user is, as the welcome screen does. */
fun DataEditor.isUsedBy(first: String, last: String) {
    firstName = first.trim()
    lastName = last.trim()
}

/** The note a task belongs to, if it still exists. */
fun DataEditor.noteForTask(taskId: TaskId): Note? = note(task(taskId)?.noteId)

fun DataEditor.tasksForNote(noteId: NoteId): List<Task> = tasks.filter { it.noteId == noteId }

/** The person of [space] called [name], with their role there. */
fun DataEditor.personIn(space: SpaceId, name: String): Person? = spaceOf(space)?.people?.firstOrNull { it.name == name }

/** A new name for a person of the space, keeping their role. */
fun DataEditor.renamePerson(space: SpaceId, old: String, name: String): Boolean = editPerson(space, old, name, personIn(space, old)?.role.orEmpty())
