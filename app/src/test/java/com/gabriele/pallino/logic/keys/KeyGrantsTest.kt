package com.gabriele.pallino.logic.keys

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.keys.KeyAction
import com.gabriele.pallino.data.keys.KeyKind
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyGrantsTest {
    private val read = KeyAction.Read
    private val create = KeyAction.Create
    private val complete = KeyAction("complete")
    private val delete = KeyAction("delete")

    @Test fun readAndCreateGoOnAlone() {
        assertEquals(setOf(read), toggled(emptySet(), read))
        assertEquals(setOf(create), toggled(emptySet(), create))
    }

    @Test fun anyOtherActionBringsRead() {
        assertEquals(setOf(complete, read), toggled(emptySet(), complete))
        assertEquals(setOf(create, delete, read), toggled(setOf(create), delete))
    }

    @Test fun readOffLeavesOnlyCreate() {
        assertEquals(setOf(create), toggled(setOf(read, create, complete, delete), read))
        assertEquals(emptySet<KeyAction>(), toggled(setOf(read, complete), read))
    }

    @Test fun anotherActionOffLeavesRead() {
        assertEquals(setOf(read), toggled(setOf(read, complete), complete))
    }

    @Test fun whatIsLeftEmptyGoesSpaceBySpace() {
        val casa = SpaceId("casa")
        val lavoro = SpaceId("lavoro")
        val one = emptyMap<SpaceId, Map<KeyKind, Set<KeyAction>>>().toggled(casa, KeyKind.Task, complete)
        assertEquals(mapOf(casa to mapOf(KeyKind.Task to setOf(complete, read))), one)
        val two = one.toggled(casa, KeyKind.Note, read).toggled(lavoro, KeyKind.Project, create)
        assertEquals(setOf(KeyKind.Task, KeyKind.Note), two.getValue(casa).keys)
        // the task's read off: only the notes stay in Casa
        assertEquals(mapOf(KeyKind.Note to setOf(read)), two.toggled(casa, KeyKind.Task, read).getValue(casa))
        // nothing left in Lavoro: it goes
        assertEquals(setOf(casa), two.toggled(lavoro, KeyKind.Project, create).keys)
    }
}
