package com.gabriele.pallino.data

import com.gabriele.pallino.logic.buildNote
import org.junit.Assert.assertEquals
import org.junit.Test

/** A title left empty is taken from the text, and keeps following it however the text changes. */
class AutoTitleTest {
    @Test fun anEmptyTitleFollowsTheText() {
        val s = editor()
        val n = s.addNote(buildNote(sid(0), "", "Buy bread"))
        assertEquals("Buy bread", n.title)
        s.updateNote(s.note(n.id)!!.copy(body = "# Groceries\nBuy bread"))
        assertEquals("Groceries", s.note(n.id)!!.title)
        // a written title stays, whatever the text says
        s.updateNote(s.note(n.id)!!.copy(title = "Saturday"))
        s.updateNote(s.note(n.id)!!.copy(body = "# Market\nBuy bread"))
        assertEquals("Saturday", s.note(n.id)!!.title)
    }

    @Test fun aListsTitleFollowsItsItemsWhenOneIsTicked() {
        val s = editor()
        val list = s.addNote(buildNote(sid(0), "", "- [ ] milk\n- [ ] bread", NoteType.List))
        assertEquals("milk, bread", list.title)
        s.toggleTodo(list.id, 0)
        assertEquals("bread, milk", s.note(list.id)!!.title)
    }
}
