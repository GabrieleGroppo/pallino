package me.pallino.logic.pool

import me.pallino.data.ME
import me.pallino.data.Note
import me.pallino.data.notes.NoteHeader
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.personKey
import me.pallino.logic.firstDay
import me.pallino.logic.personFor
import me.pallino.logic.projectSlug

/**
 * Everything the user has to do, as one pool: [spaces] say with whom, "#" ([tags]) says about what. It is worked out from
 * the same tasks, notes and projects the other pages show, and keeps nothing of its own.
 */
class Pool(
    val spaces: List<Space> = emptyList(),
    val projects: List<Project> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val notes: List<NoteHeader> = emptyList(),
    private val firstName: String = "",
) {
    private val projectById = projects.associateBy { it.id }
    private val spaceById = spaces.associateBy { it.id }

    fun space(id: SpaceId): Space? = spaceById[id]

    /** Others see what is in it, so nothing goes there unless the user says so. */
    private fun shared(id: SpaceId) = spaceById[id]?.people?.isNotEmpty() == true

    /** What calls [task] up: the key of its project, then those of its tags. */
    fun keysOf(task: Task): List<String> =
        (listOfNotNull(task.projectId?.let { projectById[it]?.name }) + task.tags).map(::tagKey).distinct()

    /** The name [task] is shown under after "#": its project's, or else its first tag. */
    fun nameOf(task: Task): String? = task.projectId?.let { projectById[it]?.name } ?: task.tags.firstOrNull()

    /**
     * What "#" can call up, the ones with most to do first; the projects with nothing left follow, as there is their note,
     * but not the tags of tasks all done.
     */
    val tags: List<PoolTag> by lazy {
        class Making(val name: String) {
            val projects = mutableListOf<Project>()
            val spaces = mutableSetOf<SpaceId>()
            val open = mutableMapOf<SpaceId, Int>()
        }
        val making = LinkedHashMap<String, Making>()
        projects.forEach { p -> making.getOrPut(tagKey(p.name)) { Making(p.name) }.let { it.projects += p; it.spaces += p.space } }
        tasks.filter { !it.done }.forEach { t ->
            t.tags.forEach { making.getOrPut(tagKey(it)) { Making(it) } }
            keysOf(t).forEach { key ->
                making[key]?.let {
                    it.spaces += t.space
                    if (onItsOwn(t) { parent -> key in keysOf(parent) }) it.open[t.space] = (it.open[t.space] ?: 0) + 1
                }
            }
        }
        val order = spaces.map { it.id }
        making.map { (key, m) -> PoolTag(key, m.name, m.projects, order.filter { it in m.spaces }, m.open) }.sortedByDescending { it.openIn(null) }
    }
    private val tagByKey by lazy { tags.associateBy { it.key } }

    fun tag(key: String?): PoolTag? = key?.let { tagByKey[it] }

    /** The tags to go to from [place]: those of its space, but the one it is on. */
    fun tagsIn(place: PoolPlace): List<PoolTag> =
        if (place.tag != null) emptyList() else tags.filter { place.space == null || place.space in it.spaces }.sortedByDescending { it.openIn(place.space) }

    /** [place] if it is still there, or as much of it as is: a space deleted, or a tag no longer used, has nothing to show. */
    fun stillThere(place: PoolPlace): PoolPlace =
        PoolPlace(place.space?.takeIf { it in spaceById }, place.tag?.takeIf { it in tagByKey || tasks.any { t -> it in keysOf(t) } })

    private fun has(place: PoolPlace, t: Task) = (place.space == null || t.space == place.space) && (place.tag == null || place.tag in keysOf(t))

    /** The tasks of [place] as its list shows them: a subtask is with its task, unless it has a day of its own. */
    fun tasksIn(place: PoolPlace): List<Task> = tasks.filter { t -> has(place, t) && onItsOwn(t) { has(place, it) } }

    private val byId by lazy { tasks.associateBy { it.id } }

    /** [t] has a row of its own where [shown] says which tasks are: its parent isn't there, or is on another day. */
    private inline fun onItsOwn(t: Task, shown: (Task) -> Boolean): Boolean {
        val parent = t.parentId?.let(byId::get) ?: return true
        return !shown(parent) || (!t.done && t.firstDay() != null && t.firstDay() != parent.firstDay())
    }

    /**
     * The notes of tag [key] in [space]: the one called like it first, which is its note, then the last ones written.
     * They are notes like any other, so they sync and are found in Notes.
     */
    fun notesOf(key: String, space: SpaceId): List<NoteHeader> {
        val project = tagByKey[key]?.projectIn(space)
        return notes.filter { n -> n.space == space && !n.isTemplate && !n.archived && ((project != null && n.projectId == project.id) || n.tags.any { tagKey(it) == key }) }
            .sortedWith(compareByDescending<NoteHeader> { tagKey(it.title) == key }.thenByDescending { it.updatedAt ?: it.createdAt })
    }

    /**
     * Where [line] goes. The space the user [picked]; or one named after "#"; or the only one the person it is for is in;
     * or the one shown, if the tag is used there or nowhere; or the tag's own, a private one first. With nothing to say,
     * [usual] or the first private one: never by chance where others would see it.
     */
    fun targetOf(line: PoolLine, place: PoolPlace, picked: SpaceId? = null, usual: SpaceId? = null): PoolTarget? {
        val named = line.name?.takeIf { tagKey(it) !in tagByKey }?.let { n -> spaces.firstOrNull { tagKey(it.name) == tagKey(n) } }
        val names = if (named != null) line.names.drop(1) else line.names
        val tag = names.firstOrNull()?.let { tagByKey[tagKey(it)] } ?: if (names.isEmpty()) tag(place.tag) else null
        val homes = tag?.spaces.orEmpty()
        val space = picked ?: named?.id ?: line.who?.let(::onlySpaceOf)
            ?: place.space?.takeIf { homes.isEmpty() || it in homes }
            ?: homes.firstOrNull { !shared(it) } ?: homes.firstOrNull()
            ?: usual?.takeIf { it in spaceById && !shared(it) } ?: spaces.firstOrNull { !shared(it.id) }?.id ?: spaces.firstOrNull()?.id
        return space?.let(spaceById::get)?.let { s ->
            PoolTarget(s, tag?.projectIn(s.id)?.name ?: tag?.name ?: names.firstOrNull(), fresh = names.isNotEmpty() && tag == null, tags = names.drop(1))
        }
    }

    /** The one space [who] (as written after "@") is in; null for the user, for someone new or in several. */
    private fun onlySpaceOf(who: String): SpaceId? =
        spaces.filter { s -> personFor(s, firstName, who).let { p -> p != ME && s.people.any { it.name == p } } }.singleOrNull()?.id

    /** Only a tag or a space is written: Enter opens it instead of adding a task called like it. */
    fun placeNamed(line: PoolLine): PoolPlace? {
        if (line.hasDay || line.hasPriority || line.hasDuration || line.who != null) return null
        val key = tagKey(if (line.title.isEmpty()) line.names.singleOrNull() ?: return null else line.title.takeIf { line.names.isEmpty() } ?: return null)
        val space = spaces.firstOrNull { tagKey(it.name) == key }
        return if (key in tagByKey) PoolPlace(tag = key) else space?.let { PoolPlace(it.id) }
    }

    /** What is looked for in a task: worked out once, and kept while the user goes on typing. */
    private class Words(val all: List<String>, val title: List<String>, val keys: List<String>)
    private val words by lazy {
        tasks.associate { t ->
            val title = wordsOf(t.title)
            val keys = keysOf(t)
            val around = listOfNotNull(spaceById[t.space]?.name, nameOf(t), t.who.takeIf { it != ME })
            t.id to Words(title + around.flatMap(::wordsOf) + t.tags.flatMap(::wordsOf) + wordsOf(t.desc), title, keys)
        }
    }

    /** What there is already like [line], first in [place], then anywhere; [bodies] are the notes to look through, if any. */
    fun find(line: PoolLine, place: PoolPlace, bodies: List<Note> = emptyList()): PoolFinding {
        val asked = wordsOf(line.title)
        val names = line.names.map(::tagKey)
        val who = line.who?.let(::personKey)
        val day = if (asked.isEmpty() && names.isEmpty() && who == null && line.hasDay) line.task(SpaceId("")).day else null
        if (asked.isEmpty() && names.isEmpty() && who == null && day == null) return PoolFinding()
        fun hit(t: Task): Boolean {
            val w = words.getValue(t.id)
            return names.all { n -> w.keys.any { it.startsWith(n) } || spaceById[t.space]?.let { tagKey(it.name).startsWith(n) } == true } &&
                (who == null || isFor(t, who)) && (day == null || (!t.done && t.firstDay() == day)) &&
                asked.all { a -> w.all.any { it.startsWith(a) } }
        }
        val all = tasks.filter(::hit)
        val here = if (place.isAll) all else all.filter { has(place, it) }
        val near = if (all.isEmpty() && asked.size > 1) near(asked, names) else emptyList()
        val notes = if (asked.isEmpty()) emptyList() else bodies.filter { n ->
            if (n.isTemplate) return@filter false
            val title = folded(n.title)
            val body by lazy { folded(n.body) }
            asked.all { it in title || it in body }
        }.sortedWith(compareBy({ it.archived }, { n -> asked.count { it !in folded(n.title) } })).take(MAX_NOTES)
        val only = asked.singleOrNull()?.takeIf { names.isEmpty() } ?: names.singleOrNull()?.takeIf { asked.isEmpty() }
        val kind = when {
            here.isNotEmpty() -> PoolFinding.Kind.Here
            all.isNotEmpty() -> PoolFinding.Kind.Elsewhere
            near.isNotEmpty() -> PoolFinding.Kind.Near
            else -> PoolFinding.Kind.Nothing
        }
        return PoolFinding(
            kind, here.ifEmpty { all }.ifEmpty { near }.sortedWith(compareBy({ it.done }, { t -> asked.count { a -> words.getValue(t.id).title.none { it.startsWith(a) } } })),
            notes,
            tags = if (only == null) emptyList() else tags.filter { it.key != place.tag && it.key.startsWith(only) }.take(MAX_PLACES),
            spaces = if (only == null) emptyList() else spaces.filter { it.id != place.space && tagKey(it.name).startsWith(only) }.take(MAX_PLACES),
            words = asked,
        )
    }

    private fun isFor(t: Task, who: String): Boolean =
        if (t.who == ME) who == "me" || who == "io" || (firstName.isNotBlank() && personKey(firstName).startsWith(who)) else personKey(t.who).startsWith(who) && t.who.isNotEmpty()

    /** The tasks with the most of [asked], a word few of them have counting more: "call the plumber again" finds the plumber. */
    private fun near(asked: List<String>, names: List<String>): List<Task> {
        val telling = asked.filter { it.length > 3 || it.all(Char::isDigit) }.distinct()
        if (telling.isEmpty()) return emptyList()
        val having = telling.associateWith { w -> tasks.count { w in words.getValue(it.id).title } }
        return tasks.map { t ->
            val w = words.getValue(t.id)
            t to telling.filter { it in w.title }.sumOf { if (having.getValue(it) <= FEW) 2 else 1 } * 2 + (if (names.any { it in w.keys }) 1 else 0)
        }.filter { it.second >= NEAR_ENOUGH }.sortedWith(compareBy({ it.first.done }, { -it.second })).take(MAX_NEAR).map { it.first }
    }

    /**
     * The tags [line] may be about, the likeliest first: the ones being typed after "#"; or the ones of the tasks with
     * its words, then the most used, when it has none yet.
     */
    fun tagsFor(line: PoolLine, place: PoolPlace, picked: SpaceId? = null): List<PoolTag> {
        line.typing?.let { typed -> return tags.filter { it.key.startsWith(projectKeyOrEmpty(typed)) && it.key != projectKeyOrEmpty(typed) } }
        if (line.names.isNotEmpty() || place.tag != null || line.title.isEmpty()) return emptyList()
        val asked = wordsOf(line.title).filter { it.length > 3 }
        val score = mutableMapOf<String, Int>()
        if (asked.isNotEmpty()) tasks.forEach { t ->
            val n = words.getValue(t.id).title.let { title -> asked.count { a -> title.any { it.startsWith(a) } } }
            if (n > 0) keysOf(t).forEach { score[it] = (score[it] ?: 0) + n }
        }
        val at = picked ?: place.space
        return tags.filter { at == null || at in it.spaces }.sortedByDescending { score[it.key] ?: 0 }
    }

    private fun projectKeyOrEmpty(typed: String) = if (typed.isEmpty()) "" else tagKey(typed)

    /** The subtasks of [task], in their order. */
    fun subtasksOf(task: TaskId): List<Task> = tasks.filter { it.parentId == task }

    private companion object {
        const val MAX_PLACES = 3
        const val MAX_NOTES = 8
        const val MAX_NEAR = 12
        const val FEW = 6
        /** One telling word that few tasks have, or two of any. */
        const val NEAR_ENOUGH = 4
    }
}

/** What to write after "#" for [this]: "Charity dinner" → "Charity-dinner". */
val PoolTag.slug: String get() = projectSlug(name)
