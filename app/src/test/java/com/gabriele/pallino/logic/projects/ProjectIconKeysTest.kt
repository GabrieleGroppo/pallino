package com.gabriele.pallino.logic.projects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectIconKeysTest {
    @Test fun aNameSuggestsTheIconOfItsFirstWordThatHasOne() {
        assertEquals("school", ProjectIconKeys.suggest("Exams"))
        assertEquals("school", ProjectIconKeys.suggest("Tesi magistrale"))
        assertEquals("travel", ProjectIconKeys.suggest("Viaggio a Lisbona"))
        assertEquals("heart", ProjectIconKeys.suggest("charity-dinner budget")) // the first word that has one
        assertEquals("money", ProjectIconKeys.suggest("Budget 2027"))
        assertEquals("briefcase", ProjectIconKeys.suggest("Paperwork"))
        assertEquals("people", ProjectIconKeys.suggest("Rotaract"))
        assertEquals("code", ProjectIconKeys.suggest("Pallino app"))
        assertNull(ProjectIconKeys.suggest("Misc"))
        assertNull(ProjectIconKeys.suggest(""))
    }

    @Test fun everySuggestionIsAnIconAndNoKeyIsThereTwice() {
        val all = ProjectIconKeys.all
        assertEquals(all.size, all.toSet().size)
        assertTrue("" !in all)
        val words = "book school work code lab ideas data money team events home health gym garden music photo art travel shopping gift languages startup goals"
        words.split(' ').forEach { assertTrue(it, ProjectIconKeys.suggest(it) in all) }
    }
}
