package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickToggleOrderTest {
    @Test fun theUsualOrderIsProjectThenTheShortcutsAsOnAdd() {
        val order = QuickToggleOrder.read(null).order
        assertEquals(QuickToggle.entries.toList(), order)
        assertEquals(listOf(QuickToggle.Project, QuickToggle.Date, QuickToggle.Priority), order.take(3))
    }

    @Test fun aSavedOrderComesBackWithTheTogglesItDidNotKnow() {
        val saved = QuickToggleOrder(listOf(QuickToggle.Repeat, QuickToggle.Place)).encode()
        assertEquals("repeat,place,project,date", saved.split(',').take(4).joinToString(","))
        assertEquals(QuickToggleOrder.read(saved), QuickToggleOrder.read(saved).normalized())
        // an older order without the newer toggles, and keys this version doesn't know (a list's Style, gone with
        // Add's List mode)
        val read = QuickToggleOrder.read("todo, date,unknown,style,date").order
        assertEquals(listOf(QuickToggle.Todo, QuickToggle.Date, QuickToggle.Project), read.take(3))
        assertEquals(QuickToggle.entries.size, read.size)
    }

    @Test fun aToggleMovesOnePlaceAndStaysAtTheEnds() {
        val order = QuickToggleOrder()
        assertEquals(listOf(QuickToggle.Date, QuickToggle.Project, QuickToggle.Priority), order.move(QuickToggle.Date, -1).order.take(3))
        assertEquals(listOf(QuickToggle.Date, QuickToggle.Project), order.move(QuickToggle.Project, 1).order.take(2))
        assertEquals(order, order.move(QuickToggle.Project, -1))
        assertEquals(order, order.move(QuickToggle.entries.last(), 1))
    }
}
