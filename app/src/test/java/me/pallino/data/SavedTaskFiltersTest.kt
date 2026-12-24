package me.pallino.data

import me.pallino.data.settings.SavedTaskFilter
import me.pallino.data.settings.SavedTaskFilters
import me.pallino.data.tasks.TaskStatus
import me.pallino.logic.DayFilter
import me.pallino.logic.TaskFilters
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedTaskFiltersTest {
    private val urgent = SavedTaskFilter("Urgent now", TaskFilters(prio = 1, day = DayFilter.Week), id = "1")
    private val lucas = SavedTaskFilter("Luca's", TaskFilters(who = "Luca", status = TaskStatus.InProgress), id = "2")
    private val both = SavedTaskFilters().with(urgent).with(lucas)

    @Test fun whatIsKeptIsReadBackAsItWas() {
        val nobodys = both.with(SavedTaskFilter("Nobody's", TaskFilters(who = ""), id = "3"))
        assertEquals(nobodys, SavedTaskFilters.read(nobodys.encode()))
    }

    @Test fun whatCantBeReadIsLeftOut() {
        assertEquals(SavedTaskFilters(), SavedTaskFilters.read(null))
        assertEquals(SavedTaskFilters(), SavedTaskFilters.read("not json"))
        // a choice of a later version counts as any, and with nothing left there is no filter
        val read = SavedTaskFilters.read("""[{"id":"8","name":"New","day":"Someday","prio":2},{"id":"9","name":"Empty","day":"Someday","prio":9},{"id":"7","name":" ","prio":1},3]""")
        assertEquals(listOf(SavedTaskFilter("New", TaskFilters(prio = 2), id = "8")), read.all)
    }

    @Test fun aNameIsThereOnceAndTheProjectIsntKept() {
        val again = SavedTaskFilter("urgent NOW", TaskFilters(prio = 1, project = "p"), id = "4")
        assertEquals(listOf(again.copy(filters = TaskFilters(prio = 1)), lucas), both.with(again).all)
        assertEquals(both, both.with(SavedTaskFilter("Nothing", TaskFilters(project = "p"))))
        assertEquals(listOf(lucas), both.without("1").all)
        assertEquals(both, both.without("1").with(urgent, at = 0))
    }
}
