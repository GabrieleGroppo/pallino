package com.gabriele.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteListsTest {
    private fun text(items: List<NoteListItem>) = items.joinToString("\n") { it.lines.joinToString("\n") }

    @Test fun listsAreTheRunsOfItemsInTheText() {
        val text = "# Shop\n- milk\n- [x] bread\n  - brown\nwords\n\n1. one\n2. two\n\n- [ ] alone"
        val lists = noteLists(text)
        assertEquals(3, lists.size)
        val (shop, numbers, alone) = lists
        assertEquals(1, shop.firstLine)
        assertEquals("- milk\n- [x] bread\n  - brown", text.substring(shop.start, shop.end))
        assertEquals(listOf(0, 0, 1), shop.items.map { it.depth })
        assertEquals(listOf("milk", "bread", "brown"), shop.items.map { it.words })
        assertEquals(1 to 1, shop.todos to shop.done)
        assertEquals(listOf(1, 2), numbers.items.map { it.number })
        assertEquals(1 to 0, alone.todos to alone.done)
        assertEquals(text.length, alone.end)
    }

    @Test fun codeRulesAndWordsAreNotItems() {
        val text = "```\n- not an item\n```\n---\n* * *\n**bold**\n-dash\n- real"
        val lists = noteLists(text)
        assertEquals(listOf("real"), lists.single().items.map { it.words })
    }

    @Test fun anIndentedLineGoesOnWithTheItemsWords() {
        val text = "- first\n  more of it\n- second\nnot in the list"
        val list = noteLists(text).single()
        assertEquals(listOf(listOf("- first", "  more of it"), listOf("- second")), list.items.map { it.lines })
        assertEquals("- first\n  more of it\n- second", text.substring(list.start, list.end))
    }

    @Test fun anItemMovesWithTheItemsUnderIt() {
        val items = noteLists("- a\n  - a1\n  - a2\n- b\n- c").single().items
        val down = movedItem(items, 0, down = true)!!
        assertEquals("- b\n- a\n  - a1\n  - a2\n- c", text(down))
        val up = movedItem(items, 3, down = false)!!
        assertEquals("- b\n- a\n  - a1\n  - a2\n- c", text(up))
        // a sub-item stays under its item
        assertEquals("- a\n  - a2\n  - a1\n- b\n- c", text(movedItem(items, 1, down = true)!!))
        assertNull(movedItem(items, 2, down = true))
        assertNull(movedItem(items, 1, down = false))
        assertNull(movedItem(items, 0, down = false))
        assertNull(movedItem(items, 4, down = true))
    }

    @Test fun aMoveSaysWhatTheItemWentPast() {
        // a, a1, b, b1, b2, c
        val depths = listOf(0, 1, 0, 1, 1, 0)
        assertEquals(ListMove(listOf(2, 3, 4, 0, 1, 5), 2..4), listMove(depths, 0, down = true))
        assertEquals(ListMove(listOf(2, 3, 4, 0, 1, 5), 0..1), listMove(depths, 2, down = false))
        assertEquals(ListMove(listOf(0, 1, 2, 4, 3, 5), 4..4), listMove(depths, 3, down = true))
    }

    @Test fun numbersFollowTheNewOrder() {
        val items = noteLists("1. one\n   1. inner\n   2. other\n2. two\n3. three").single().items
        val moved = movedItem(items, 3, down = false)!!
        assertEquals("1. two\n2. one\n   1. inner\n   2. other\n3. three", text(moved))
        val inner = movedItem(items, 1, down = true)!!
        assertEquals("1. one\n   1. other\n   2. inner\n2. two\n3. three", text(inner))
        // a list that starts from 3 still does
        val from3 = noteLists("3. c\n4. d").single().items
        assertEquals("3. d\n4. c", text(movedItem(from3, 0, down = true)!!))
        assertEquals("5) y\n6) x", text(movedItem(noteLists("5) x\n6) y").single().items, 0, down = true)!!))
    }

    @Test fun everyBoxCanBeUnticked() {
        val text = "Before\n- [x] milk\n- [X] bread\n  - [x] brown\n- eggs\n- [ ] jam\nAfter"
        val list = noteLists(text).single()
        assertEquals(4 to 3, list.todos to list.done)
        val written = withList(text, list, allUnticked(list.items))
        assertEquals("Before\n- [ ] milk\n- [ ] bread\n  - [ ] brown\n- eggs\n- [ ] jam\nAfter", written)
        assertEquals(0, noteLists(written).single().done)
    }

    @Test fun anItemWithNothingWrittenIsStillOne() {
        val list = noteLists("- a\n-\n- [ ]").single()
        assertEquals(3, list.items.size)
        assertEquals(1, list.todos)
        assertEquals("", list.items[2].words)
    }

    @Test fun aListAtTheStartOfTheTextAfterAnotherIsItsOwn() {
        val text = "- a\n\n- b"
        assertEquals(2, noteLists(text).size)
        val (a, b) = noteLists(text)
        assertEquals("- b", text.substring(b.start, b.end))
        assertEquals("- a", text.substring(a.start, a.end))
    }

    @Test fun numbersWrittenTheSameStayTheSame() {
        val ones = noteLists("1. a\n1. b\n1. c").single().items
        assertEquals("1. c\n1. a\n1. b", text(movedItem(movedItem(ones, 2, down = false)!!, 1, down = false)!!))
        // numbers out of order stay where they were written: only the words move
        val mixed = noteLists("1. a\n3. b\n2. c").single().items
        assertEquals("1. b\n3. a\n2. c", text(movedItem(mixed, 0, down = true)!!))
        // a dot between numbers keeps its place, the numbers theirs
        val between = noteLists("1. a\n   - note\n2. b").single().items
        assertEquals("1. b\n2. a\n   - note", text(movedItem(between, 0, down = true)!!))
    }

    @Test fun anotherMarkStartsAnotherList() {
        val text = "- a\n- b\n1. x\n2. y\n* p\n+ q\n3) r"
        val lists = noteLists(text)
        assertEquals(listOf(listOf("a", "b"), listOf("x", "y"), listOf("p"), listOf("q"), listOf("r")), lists.map { l -> l.items.map { it.words } })
        assertEquals("1. x\n2. y", text.substring(lists[1].start, lists[1].end))
        // under an item, another mark is still under it
        assertEquals(3, noteLists("- a\n  1. x\n  * y").single().items.size)
    }

    @Test fun toDosAndDotsWithTheSameMarkAreOneList() {
        val text = "- [ ] milk\n- bread\n- [x] eggs"
        val list = noteLists(text).single()
        assertEquals(2 to 1, list.todos to list.done)
        assertEquals("- [ ] milk\n- bread\n- [ ] eggs", withList(text, list, allUnticked(list.items)))
        assertEquals("- bread\n- [ ] milk\n- [x] eggs", text(movedItem(list.items, 0, down = true)!!))
    }
}
