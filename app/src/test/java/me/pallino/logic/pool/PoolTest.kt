package me.pallino.logic.pool

import me.pallino.data.Person
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.settings.TaskGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class PoolTest {
    private val now = LocalDateTime.of(2026, 12, 23, 9, 0)
    private val today: LocalDate = now.toLocalDate()
    private val uni = SpaceId("uni")
    private val home = SpaceId("home")
    private val club = SpaceId("club")
    private val spaces = listOf(
        Space("Club", 2, id = club, people = listOf(Person("Luca"), Person("Marta"))), Space("University", 0, id = uni), Space("Personal", 1, id = home),
    )
    private val thesis = Project(ProjectId("p1"), uni, "Thesis")
    private val dinner = Project(ProjectId("p2"), club, "Charity dinner")
    private val dinnerHome = Project(ProjectId("p3"), home, "Charity dinner")
    private val exam = Project(ProjectId("p4"), uni, "Exam")
    private var n = 0
    private fun task(title: String, space: SpaceId = home, day: LocalDate? = null, project: Project? = null, tags: List<String> = emptyList(), done: Boolean = false) =
        Task(TaskId("t${n++}"), space, title, day = day, projectId = project?.id, tags = tags, done = done)

    private val tasks = listOf(
        task("Finish the chapter", uni, today, thesis),
        task("Print the poster", uni, project = thesis, tags = listOf("urgent")),
        task("Book the room", club, today.plusDays(1), dinner),
        task("Buy a present", home, project = dinnerHome),
        task("Call the plumber", home, today.minusDays(2)),
        task("Old thing", home, tags = listOf("gone"), done = true),
    )
    private val pool = Pool(spaces, listOf(exam, thesis, dinner, dinnerHome), tasks, firstName = "Ada")
    private fun line(text: String) = PoolLine(text, now)
    private fun target(text: String, place: PoolPlace = PoolPlace(), picked: SpaceId? = null) = pool.targetOf(line(text), place, picked)!!

    @Test fun theHashtagsAreTheProjectsAndThoseOfOneNameAreOne() {
        val t = pool.tags.associateBy { it.key }
        // the tags of before, and the ones of tasks all done, are not among them
        assertEquals(setOf("thesis", "charitydinner", "exam"), t.keys)
        assertEquals(listOf(club, home), t.getValue("charitydinner").spaces)
        assertEquals(2, t.getValue("charitydinner").openIn(null))
        assertEquals(1, t.getValue("charitydinner").openIn(home))
        assertEquals("Charity-dinner", t.getValue("charitydinner").slug)
    }

    @Test fun theProjectWithMostToDoIsFirstThereWhereOneIs() {
        fun order(tasks: List<Task>, place: PoolPlace = PoolPlace()) = Pool(spaces, listOf(exam, thesis, dinner, dinnerHome), tasks).tagsIn(place).map { it.key }
        val studying = tasks + List(3) { task("Exercise $it", uni, project = exam) }
        assertEquals(listOf("exam", "thesis", "charitydinner"), order(studying))
        // done, they give way
        assertEquals("exam", order(studying.map { if (it.projectId == exam.id) it.copy(done = true) else it }).last())
        assertEquals(listOf("exam", "thesis"), order(studying, PoolPlace(uni)))
    }

    @Test fun aTagCountsWhatItsPageLists() {
        val sub = task("Draw the figures", uni, project = thesis).copy(parentId = tasks[0].id)
        val counted = Pool(spaces, listOf(thesis), tasks + sub, firstName = "Ada")
        assertEquals(2, counted.tag("thesis")!!.openIn(null))
        assertEquals(2, counted.tasksIn(PoolPlace(tag = "thesis")).size)
    }

    @Test fun aTaskIsUnderItsProjectOnly() {
        assertEquals(2, pool.tasksIn(PoolPlace(tag = "thesis")).size)
        assertEquals(1, pool.tasksIn(PoolPlace(home, "charitydinner")).size)
        assertTrue(pool.tasksIn(PoolPlace(tag = "urgent")).isEmpty())
    }

    @Test fun aLineGoesWhereItsTagIs() {
        assertEquals(uni, target("Read #thesis").space.id)
        assertEquals("Thesis", target("Read #thesis").name)
        assertFalse(target("Read #thesis").fresh)
        // a tag in more than one space goes to a private one: never by chance where others see it
        assertEquals(home, target("Wine #charity-dinner").space.id)
        // unless one is there, or says so
        assertEquals(club, target("Wine #charity-dinner", PoolPlace(club)).space.id)
        assertEquals(club, target("Wine #charity-dinner", picked = club).space.id)
        // a tag that isn't used where one is goes to its own space
        assertEquals(uni, target("Read #thesis", PoolPlace(home)).space.id)
    }

    @Test fun withNothingSaidItGoesToAPrivateSpace() {
        assertEquals(uni, target("Buy milk").space.id)
        assertEquals(home, pool.targetOf(line("Buy milk"), PoolPlace(), usual = home)!!.space.id)
        assertEquals(uni, pool.targetOf(line("Buy milk"), PoolPlace(), usual = club)!!.space.id)
        assertEquals(club, target("Buy milk", PoolPlace(club)).space.id)
        assertNull(target("Buy milk").name)
    }

    @Test fun aNewTagIsFreshAndAPersonSaysTheSpace() {
        assertTrue(target("Skis #winter").fresh)
        assertEquals("winter", target("Skis #winter").name)
        assertEquals(club, target("Poster @luca").space.id)
        // the user is in every space
        assertEquals(uni, target("Poster @ada").space.id)
    }

    @Test fun aHashIsAProjectEvenCalledLikeASpace() {
        val t = target("Buy milk #personal")
        assertEquals("personal" to true, t.name to t.fresh)
        assertNull(pool.placeNamed(line("#personal")))
        // its name alone, without the sign, opens it
        assertEquals(PoolPlace(home), pool.placeNamed(line("personal")))
    }

    @Test fun onATagPageALineIsAboutIt() {
        val t = target("Buy glasses", PoolPlace(tag = "thesis"))
        assertEquals(uni, t.space.id)
        assertEquals("Thesis", t.name)
    }

    @Test fun aNameAloneOpensItsPlace() {
        assertEquals(PoolPlace(tag = "thesis"), pool.placeNamed(line("#thesis")))
        assertEquals(PoolPlace(tag = "charitydinner"), pool.placeNamed(line("charity dinner")))
        assertEquals(PoolPlace(uni), pool.placeNamed(line("university")))
        assertNull(pool.placeNamed(line("thesis tomorrow")))
        assertNull(pool.placeNamed(line("Call the thesis office")))
    }

    @Test fun whatIsWrittenIsLookedForWhereOneIsThenElsewhere() {
        assertEquals(PoolFinding.Kind.Here, pool.find(line("plumb"), PoolPlace()).kind)
        val elsewhere = pool.find(line("plumber"), PoolPlace(uni))
        assertEquals(PoolFinding.Kind.Elsewhere, elsewhere.kind)
        assertEquals(listOf("Call the plumber"), elsewhere.tasks.map { it.title })
        assertEquals(PoolFinding.Kind.Near, pool.find(line("ask plumber again"), PoolPlace()).kind)
        assertEquals(PoolFinding.Kind.Nothing, pool.find(line("Skis"), PoolPlace()).kind)
        // the space and the tag are words of a task too; accents and capitals don't matter
        assertEquals(1, pool.find(line("chàpter university"), PoolPlace()).tasks.size)
        assertEquals(listOf("thesis"), pool.find(line("the"), PoolPlace()).tags.map { it.key })
        assertEquals(listOf("University"), pool.find(line("uni"), PoolPlace()).spaces.map { it.name })
    }

    @Test fun aDayAloneShowsWhatIsOnIt() {
        assertEquals(listOf("Book the room"), pool.find(line("tomorrow"), PoolPlace()).tasks.map { it.title })
    }

    @Test fun theNumbersAreTheOnesOfTheList() {
        val s = pool.stats(today)
        assertEquals(listOf(1, 1, 5, 1), listOf(s.today, s.overdue, s.toDo, s.done))
        assertEquals(listOf("Club" to "0/1", "University" to "0/2", "Personal" to "1/3"), s.spaces.map { it.space.name to "${it.done}/${it.all}" })
    }

    @Test fun theProjectChosenStaysAmongTheOthers() {
        assertEquals(pool.tagsIn(PoolPlace()), pool.tagsIn(PoolPlace(tag = "thesis")))
        assertEquals(setOf("thesis", "exam"), pool.tagsIn(PoolPlace(uni)).map { it.key }.toSet())
        assertEquals(PoolPlace(uni, "exam"), pool.stillThere(PoolPlace(uni, "exam")))
        // gone, or of another space: there is no such chip to take the filter off
        assertEquals(PoolPlace(), pool.stillThere(PoolPlace(tag = "gone")))
        assertEquals(PoolPlace(home), pool.stillThere(PoolPlace(home, "thesis")))
    }

    @Test fun aSubtaskIsWithItsTaskUnlessItHasItsOwnDay() {
        val parent = task("Move house")
        val same = task("Boxes").copy(parentId = parent.id)
        val own = task("Van", day = today).copy(parentId = parent.id)
        val p = Pool(spaces, emptyList(), listOf(parent, same, own))
        assertEquals(listOf("Move house", "Van"), p.tasksIn(PoolPlace()).map { it.title })
        assertEquals(listOf("Boxes", "Van"), p.subtasksOf(parent.id).map { it.title })
    }

    @Test fun theListIsByTime() {
        val list = listOf(
            task("done", done = true), task("none"), task("feb", day = LocalDate.of(2027, 2, 1)), task("next", day = today.plusDays(8)),
            task("sunday", day = today.plusDays(4)), task("later today", day = today).copy(time = "6:00 PM"), task("urgent today", day = today).copy(prio = 1),
            task("early today", day = today).copy(time = "9:00 AM"), task("late", day = today.minusDays(1)),
            task("due", day = null).copy(deadline = today.plusDays(1)),
        )
        val s = poolSections(list, today)
        assertEquals(
            listOf(PoolTime.Overdue, PoolTime.Today, PoolTime.Tomorrow, PoolTime.ThisWeek, PoolTime.NextWeek, PoolTime.Month, PoolTime.NoDate, PoolTime.Done),
            s.map { it.time },
        )
        assertEquals(listOf("early today", "later today", "urgent today"), s[1].tasks.map { it.title })
        assertEquals(listOf("due"), s[2].tasks.map { it.title })
        assertEquals(PoolGroup.When(PoolTime.Month, YearMonth.of(2027, 2)), s[5].group)
    }

    private fun Pool.said(by: TaskGrouping, place: PoolPlace = PoolPlace()) = sections(place, by, today).map { s ->
        when (val g = s.group) {
            is PoolGroup.When -> g.time.name
            is PoolGroup.Of -> "#" + g.tag?.key.orEmpty()
            is PoolGroup.Urgency -> "!" + g.priority
            is PoolGroup.For -> "@" + g.person.orEmpty()
        } to s.tasks.size
    }

    @Test fun dividedByProjectTheOnesWithMostToDoAreFirstAndNothingIsLeftOut() {
        val list = listOf(
            task("Exercise", uni, project = exam), task("Chapter 1", uni, project = thesis), task("Chapter 2", uni, project = thesis),
            task("Milk"), task("Bread"), task("Eggs"), task("Cover", uni, project = thesis, done = true),
        )
        val p = Pool(spaces, listOf(exam, thesis, dinner, dinnerHome), list)
        assertEquals(listOf("#thesis" to 2, "#exam" to 1, "#" to 3, "Done" to 1), p.said(TaskGrouping.Project))
        // one more of the other, and they change places
        val more = Pool(spaces, listOf(exam, thesis, dinner, dinnerHome), list + List(2) { task("Exercise $it", uni, project = exam) })
        assertEquals(listOf("#exam" to 3, "#thesis" to 2, "#" to 3, "Done" to 1), more.said(TaskGrouping.Project))
        TaskGrouping.entries.forEach { by -> assertEquals(list.size, p.sections(PoolPlace(), by, today).sumOf { it.tasks.size }) }
    }

    @Test fun dividedByPriorityOrPersonEachSectionGoesByDay() {
        val list = listOf(
            task("Someday").copy(prio = 1), task("Late", day = today.minusDays(1)).copy(prio = 1), task("Plain"),
            task("Hall", club, day = today).copy(who = "Luca"), task("Wine", club).copy(who = "Marta", prio = 2), task("Glasses", club).copy(who = "Marta"),
        )
        val p = Pool(spaces, emptyList(), list)
        assertEquals(listOf("!1" to 2, "!2" to 1, "!4" to 3), p.said(TaskGrouping.Priority))
        assertEquals(listOf("Late", "Someday"), p.sections(PoolPlace(), TaskGrouping.Priority, today).first().tasks.map { it.title })
        assertEquals(listOf("@" to 3, "@Marta" to 2, "@Luca" to 1), p.said(TaskGrouping.Person))
    }

    @Test fun onlyWhatDividesTheListIsOffered() {
        assertEquals(TaskGrouping.entries, pool.groupingsIn(PoolPlace()))
        // of one project there are no projects; a space of one's own has nobody else
        assertEquals(listOf(TaskGrouping.Day, TaskGrouping.Priority), pool.groupingsIn(PoolPlace(home, "charitydinner")))
        assertEquals(listOf(TaskGrouping.Day, TaskGrouping.Project, TaskGrouping.Priority), pool.groupingsIn(PoolPlace(uni)))
        assertEquals(listOf(TaskGrouping.Day, TaskGrouping.Priority), Pool(spaces.filter { it.id != club }).groupingsIn(PoolPlace()))
    }

    @Test fun suggestionsFollowWhatIsWritten() {
        fun labels(text: String, place: PoolPlace = PoolPlace()) = line(text).let { l -> pool.suggestionsFor(l, place, pool.targetOf(l, place)?.space, today).map { it.label } }
        assertEquals(listOf("Today", "Tomorrow", "Saturday"), labels("Finish the chapter").take(3))
        assertEquals("#Thesis", labels("Finish the chapter")[3])
        assertEquals(listOf("9:00", "13:00"), labels("Print tomorrow").take(2))
        assertEquals(listOf("#Charity-dinner"), labels("Wine #cha"))
        assertTrue("@Luca" in labels("Poster", PoolPlace(club)))
        assertEquals(listOf("@Marta"), labels("Poster @ma", PoolPlace(club)))
        val time = line("Print tomorrow").let { pool.suggestionsFor(it, PoolPlace(), null, today).first { s -> s.label == "18:00" } }
        assertEquals("Print tomorrow 18:00", time.line)
    }
}
