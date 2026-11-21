package com.gabriele.pallino.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Order keys: the rows keep their order, and adding or moving one changes as few keys as can be. */
class OrderKeysTest {
    private fun keysOf(ids: List<String>, old: Map<String, Long>) = orderKeys(ids) { old[it] }.toList()

    private fun assertOrdered(keys: List<Long>) = assertTrue(keys.toString(), keys.zipWithNext().all { (a, b) -> a < b })

    /** How many keys differ from [old] in the order [ids]. */
    private fun changed(ids: List<String>, old: Map<String, Long>, keys: List<Long>) = ids.indices.count { old[ids[it]] != keys[it] }

    @Test
    fun aNewListIsSpreadOut() {
        assertEquals(listOf(0L, ORDER_STEP, 2 * ORDER_STEP), keysOf(listOf("a", "b", "c"), emptyMap()))
        assertEquals(emptyList<Long>(), keysOf(emptyList(), emptyMap()))
    }

    @Test
    fun addingOrMovingOneChangesOneKey() {
        val ids = (0 until 50).map { "n$it" }
        val old = ids.mapIndexed { i, id -> id to i * ORDER_STEP }.toMap()
        // a new note at the top, as Notes adds it
        val top = listOf("new") + ids
        keysOf(top, old).let { assertOrdered(it); assertEquals(1, changed(top, old, it)) }
        // one in the middle, at the end
        val middle = ids.take(20) + "new" + ids.drop(20)
        keysOf(middle, old).let { assertOrdered(it); assertEquals(1, changed(middle, old, it)) }
        keysOf(ids + "new", old).let { assertOrdered(it); assertEquals(1, changed(ids + "new", old, it)) }
        // one moved from the end to the top
        val moved = listOf(ids.last()) + ids.dropLast(1)
        keysOf(moved, old).let { assertOrdered(it); assertEquals(1, changed(moved, old, it)) }
        // one deleted: nothing else changes
        val deleted = ids - "n7"
        keysOf(deleted, old).let { assertOrdered(it); assertEquals(0, changed(deleted, old, it)) }
    }

    @Test
    fun whenThereIsNoRoomLeftTheKeysAreGivenAnew() {
        var ids = listOf("a", "b")
        var old = mapOf("a" to 0L, "b" to 1L)
        ids = listOf("a", "new", "b")
        keysOf(ids, old).let { assertEquals(listOf(0L, ORDER_STEP, 2 * ORDER_STEP), it) }
        // twenty in the same place, one at a time, fit before the keys are given anew
        ids = listOf("a", "b")
        old = mapOf("a" to 0L, "b" to ORDER_STEP)
        repeat(20) { n ->
            ids = listOf("a", "x$n") + ids.drop(1)
            val keys = keysOf(ids, old)
            assertOrdered(keys)
            assertEquals(1, changed(ids, old, keys))
            old = ids.zip(keys).toMap()
        }
    }

    @Test
    fun anyChangeKeepsTheOrder() {
        val random = Random(7)
        var ids = (0 until 30).map { "n$it" }
        var old = ids.zip(orderKeys(ids) { null }.toList()).toMap()
        var next = 30
        repeat(2000) {
            val list = ids.toMutableList()
            when (random.nextInt(3)) {
                0 -> list.add(random.nextInt(list.size + 1), "n${next++}")
                1 -> if (list.size > 1) list.removeAt(random.nextInt(list.size))
                else -> if (list.size > 1) list.add(random.nextInt(list.size), list.removeAt(random.nextInt(list.size)))
            }
            val keys = keysOf(list, old)
            assertOrdered(keys)
            ids = list
            old = ids.zip(keys).toMap()
        }
    }
}
