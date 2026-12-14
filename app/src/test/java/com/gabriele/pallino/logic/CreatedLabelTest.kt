package com.gabriele.pallino.logic

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CreatedLabelTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 11, 5)

    @Test fun noteCardsUseRelativeDaysForThePastWeekAndShortDatesAfterThat() {
        assertEquals("Today", noteDateLabel(today, today))
        assertEquals("Yesterday", noteDateLabel(today.minusDays(1), today))
        assertEquals("2 days ago", noteDateLabel(today.minusDays(2), today))
        assertEquals("6 days ago", noteDateLabel(today.minusDays(6), today))
        assertEquals("29 Oct", noteDateLabel(today.minusDays(7), today))
        assertEquals("5 Nov 2025", noteDateLabel(today.minusYears(1), today))
    }

    @Test fun whenANoteWasMadeInTheLocalTime() {
        assertEquals("Created today, 2:07 PM", createdLabel(Instant.parse("2026-11-05T13:07:00Z"), rome, today))
        // just after midnight in Rome is still the day before in UTC
        assertEquals("Created today, 12:30 AM", createdLabel(Instant.parse("2026-11-04T23:30:00Z"), rome, today))
        assertEquals("Created yesterday, 9:15 AM", createdLabel(Instant.parse("2026-11-04T08:15:00Z"), rome, today))
        assertEquals("Created Mon 2 Nov, 6:00 PM", createdLabel(Instant.parse("2026-11-02T17:00:00Z"), rome, today))
        assertEquals("Created 5 Nov 2025, 2:07 PM", createdLabel(Instant.parse("2025-11-05T13:07:00Z"), rome, today))
    }
}
