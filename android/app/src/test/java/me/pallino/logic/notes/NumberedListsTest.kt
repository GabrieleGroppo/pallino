package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Test

/** The numbered lists around what is typed count on (the web's numberedLists.test.ts, and codemirror.ts's rules). */
class NumberedListsTest {
    /** [old] became [new], the cursor at the "|" of [new]: the text then, with the cursor. */
    private fun typed(old: String, new: String): String {
        val e = renumbered(old, new.replace("|", ""), new.indexOf('|'))
        return e.text.substring(0, e.cursor) + "|" + e.text.substring(e.cursor)
    }

    @Test
    fun anItemPutInMovesTheOnesAfterIt() =
        assertEquals("1. One\n2. |\n3. Two\n4. Three", typed("1. One\n2. Two\n3. Three", "1. One\n2. |\n2. Two\n3. Three"))

    @Test
    fun anItemTakenOutToo() {
        assertEquals("1. One\n|2. Three", typed("1. One\n2. Two\n3. Three", "1. One\n|3. Three"))
        // the first gone, the next counts from its number
        assertEquals("|1. Two\n2. Three", typed("1. One\n2. Two\n3. Three", "|2. Two\n3. Three"))
    }

    @Test
    fun theNumberWrittenOnTheFirstIsWhereItStarts() =
        assertEquals("5|. One\n6. Two", typed("1. One\n2. Two", "5|. One\n2. Two"))

    @Test
    fun theCursorFollowsNumbersThatGrow() =
        assertEquals("9. a\n10. b\n11. |", typed("9. a\n9. b", "9. a\n9. b\n10. |"))

    @Test
    fun otherListsWordsAndCodeStay() {
        assertEquals("1. Ones|\n3. Two", typed("1. One\n3. Two", "1. Ones|\n3. Two"))
        assertEquals("1. A\n2. |\n\n7. Other", typed("1. A\n\n7. Other", "1. A\n2. |\n\n7. Other"))
        assertEquals("1. A\n   1. a\n   2. b\n2. |\n3. B", typed("1. A\n   1. a\n   2. b\n2. B", "1. A\n   1. a\n   2. b\n2. |\n2. B"))
        assertEquals("```\n1. a\n|\n1. b\n```", typed("```\n1. a\n1. b\n```", "```\n1. a\n|\n1. b\n```"))
    }
}
