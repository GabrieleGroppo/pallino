package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.ai.TaskReading
import com.gabriele.pallino.logic.TaskParse
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PrettifiedTextTest {
    // a Thursday
    private val now = LocalDateTime.of(2026, 12, 10, 10, 49)
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)
    private val friday = LocalDate.of(2026, 12, 11)
    private val monday = LocalDate.of(2026, 12, 14)

    /** What the rules read in [written], as Add sends it to the AI: in Personal, with its "&project". */
    private fun rules(written: String, places: List<String> = emptyList()): TaskReading {
        val parse = TaskParse(written, places, now)
        return Prettified.readingOf(parse.toTask(SpaceId("p"))).copy(space = "Personal", project = parse.projectToken)
    }

    private fun text(written: String, ai: (TaskReading) -> TaskReading, places: List<String> = emptyList(), aiSpace: SpaceId? = null, aiProject: ProjectId? = null): String {
        val rules = rules(written, places)
        return Prettified(written, rules, ai(rules), aiSpace, aiProject).textOnAdd(places, now)
    }

    /** [text] as the rules of Add read it again. */
    private fun read(text: String, places: List<String> = emptyList()) = Prettified.readingOf(TaskParse(text, places, now).toTask(SpaceId("p")))

    @Test fun whereTheyAgreeTheMarksStayAsTheyWereWrittenAfterTheAiTitle() {
        assertEquals("Ritira il pane domani alle 7", text("devo ritirare il pane domani alle 7", { it.copy(title = "Ritira il pane") }))
        // tags, people, durations, reminders and repeats are the rules' alone: they stay
        val written = "comprare il latte #spesa @anna ~15m ;stasera ogni lunedì"
        val tidied = text(written, { it.copy(title = "Compra il latte") })
        assertEquals("Compra il latte #spesa @anna ~15m ;stasera ogni lunedì", tidied)
        val again = TaskParse(tidied, now = now).toTask(SpaceId("p"))
        val before = TaskParse(written, now = now).toTask(SpaceId("p"))
        assertEquals(before.copy(title = "Compra il latte"), again)
    }

    @Test fun whatTheAiReadsOtherwiseIsWrittenAsTheBarsShortcutsWriteIt() {
        // "per domani": by tomorrow, not on it
        val gift = text("comprare il regalo per domani", { it.copy(title = "Compra il regalo", day = null, deadline = tomorrow) })
        assertEquals("Compra il regalo by tomorrow", gift)
        assertEquals(TaskReading("Compra il regalo", deadline = tomorrow), read(gift))
        // "urgente" is a priority; the place known stays as written
        val cheque = text("devo andare a versare l'assegno urgente in banca", { it.copy(title = "Versa l'assegno", priority = 1, location = "banca") }, listOf("Banca"))
        assertEquals("Versa l'assegno in banca !!!", cheque)
        assertEquals(TaskReading("Versa l'assegno", priority = 1, location = "Banca"), read(cheque, listOf("Banca")))
        // a time and a deadline with its own
        val bill = text("pagare la bolletta", { it.copy(title = "Paga la bolletta", day = tomorrow, time = LocalTime.of(19, 30), deadline = monday, deadlineTime = LocalTime.of(17, 0)) })
        assertEquals("Paga la bolletta tomorrow at 19:30 by mon 17:00", bill)
        assertEquals(TaskReading("Paga la bolletta", tomorrow, LocalTime.of(19, 30), monday, LocalTime.of(17, 0)), read(bill))
    }

    @Test fun aDayIsWrittenAsTheDateMenuWritesIt() {
        // within the week its day, further on its date
        val inAWeek = today.plusDays(7)
        assertEquals("Prenota la visita sat", text("prenotare la visita", { it.copy(title = "Prenota la visita", day = today.plusDays(2)) }))
        val later = text("prenotare la visita", { it.copy(title = "Prenota la visita", day = inAWeek) })
        assertEquals("Prenota la visita 17/12", later)
        assertEquals(inAWeek, read(later).day)
    }

    @Test fun aTimeAfterADeadlineWouldBeItsOwnSoItGoesBefore() {
        val call = text("chiamare Bob oggi entro venerdì", { it.copy(title = "Chiama Bob", time = LocalTime.of(21, 0)) })
        assertEquals(TaskReading("Chiama Bob", today, LocalTime.of(21, 0), friday), read(call))
        assertTrue(call, call.indexOf("21:00") < call.indexOf("entro"))
    }

    @Test fun aPartOfTheDayGoesWithItsDayWhenTheDayChanges() {
        // "domani sera" is the day after tomorrow's evening for the AI: "sera" can't stay alone
        val after = tomorrow.plusDays(1)
        val t = text("chiamare la nonna domani sera", { it.copy(title = "Chiama la nonna", day = after) })
        assertEquals(TaskReading("Chiama la nonna", after, rules("chiamare la nonna domani sera").time), read(t))
    }

    @Test fun putInAnotherSpaceOrProjectTheProjectWrittenGoes() {
        val thesis = text(
            "rivedere il capitolo 2 della tesi &casa entro venerdì",
            { it.copy(title = "Rivedi il capitolo 2 della tesi", space = "University", project = "Tesi") },
            aiSpace = SpaceId("uni"), aiProject = ProjectId("tesi"),
        )
        assertEquals("Rivedi il capitolo 2 della tesi entro venerdì", thesis)
        // in the same space, the one it agrees with stays
        assertEquals("Rivedi il capitolo 2 &casa", text("rivedere il capitolo 2 &casa", { it.copy(title = "Rivedi il capitolo 2") }))
    }

    @Test fun aTitleTheRulesWouldReadOtherwiseIsGivenAllTheSame() {
        // "domani" in the AI's title is a day for the rules: what Add shows is what it saves
        val t = text("telefonare", { it.copy(title = "Telefona domani") })
        assertEquals("Telefona domani", t)
    }
}
