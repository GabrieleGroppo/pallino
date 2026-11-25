package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickToggleOrderTest {
    @Test fun theUsualOrderIsProjectThenTheShortcutsAsOnAdd() {
        val order = QuickToggleOrder.read(null).order
        assertEquals(QuickToggle.entries.toList(), order)
        assertEquals(listOf(QuickToggle.Style, QuickToggle.Project, QuickToggle.Date, QuickToggle.Priority), order.take(4))
    }

    @Test fun aSavedOrderComesBackWithTheTogglesItDidNotKnow() {
        val saved = QuickToggleOrder(listOf(QuickToggle.Repeat, QuickToggle.Place)).encode()
        assertEquals("repeat,place,style,project", saved.split(',').take(4).joinToString(","))
        assertEquals(QuickToggleOrder.read(saved), QuickToggleOrder.read(saved).normalized())
        // an older order without the newer toggles, and keys this version doesn't know
        val read = QuickToggleOrder.read("todo, date,unknown,date").order
        assertEquals(listOf(QuickToggle.Todo, QuickToggle.Date, QuickToggle.Style), read.take(3))
        assertEquals(QuickToggle.entries.size, read.size)
    }

    @Test fun aToggleMovesOnePlaceAndStaysAtTheEnds() {
        val order = QuickToggleOrder()
        assertEquals(listOf(QuickToggle.Style, QuickToggle.Date, QuickToggle.Project), order.move(QuickToggle.Date, -1).order.take(3))
        assertEquals(listOf(QuickToggle.Project, QuickToggle.Style), order.move(QuickToggle.Style, 1).order.take(2))
        assertEquals(order, order.move(QuickToggle.Style, -1))
        assertEquals(order, order.move(QuickToggle.entries.last(), 1))
    }
}
