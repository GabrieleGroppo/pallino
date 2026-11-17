package com.gabriele.pallino.data

import android.content.Context
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.local.RoomPersistence
import java.time.Clock

/**
 * The editor a test works on: the last one made with [editor]. The app has no such thing (each change loads its own
 * [DataEditor]); tests written when the spaces were a global keep reading them through [Spaces] and [sid].
 */
private var current: DataEditor? = null

/** A [DataEditor] that becomes the test's current one. */
fun editor(persistence: Persistence? = null, clock: Clock = Clock.systemDefaultZone()): DataEditor =
    DataEditor(persistence, clock).also { current = it }

/**
 * [editor] on [persistence] as the app has it once started on it ([com.gabriele.pallino.data.local.RoomStore.prepare]):
 * what older versions left is fixed and saved.
 */
fun started(persistence: Persistence, clock: Clock = Clock.systemDefaultZone()): DataEditor =
    editor(persistence, clock).apply { startUp() }

/** The current editor's spaces, in order. */
val Spaces: List<Space> get() = current?.spaces.orEmpty()

/** The id of the space at position [n] among the current editor's spaces (a made-up one when there is none there). */
fun sid(n: Int): SpaceId = Spaces.getOrNull(n)?.id ?: SpaceId("space-$n")

/** A task id for tests written with numbers. */
fun tid(n: Int) = TaskId("$n")

/** The database on a file, as on the phone: a new instance on the same file is the app started again. */
fun testPersistence(context: Context) = RoomPersistence(PallinoDatabase.open(context, mainThreadQueries = true))

/** The space with [id] among the current editor's spaces. */
fun spaceOf(id: SpaceId?): Space? = Spaces.firstOrNull { it.id == id }

/** The space with [id], or the current editor's first. */
fun spaceFor(id: SpaceId): Space = spaceOf(id) ?: Spaces.first()

/** Where space [id] is among the current editor's spaces, or -1. */
fun spaceIndex(id: SpaceId?): Int = Spaces.indexOfFirst { it.id == id }
