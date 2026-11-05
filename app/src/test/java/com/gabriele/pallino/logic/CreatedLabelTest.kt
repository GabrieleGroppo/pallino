package com.gabriele.pallino.logic

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CreatedLabelTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 11, 5)

    @Test fun whenANoteWasMadeInTheLocalTime() {
        assertEquals("Created today, 2:07 PM", createdLabel(Instant.parse("2026-11-05T13:07:00Z"), rome, today))
        // just after midnight in Rome is still the day before in UTC
        assertEquals("Created today, 12:30 AM", createdLabel(Instant.parse("2026-11-04T23:30:00Z"), rome, today))
        assertEquals("Created yesterday, 9:15 AM", createdLabel(Instant.parse("2026-11-04T08:15:00Z"), rome, today))
        assertEquals("Created Mon 2 Nov, 6:00 PM", createdLabel(Instant.parse("2026-11-02T17:00:00Z"), rome, today))
        assertEquals("Created 5 Nov 2025, 2:07 PM", createdLabel(Instant.parse("2025-11-05T13:07:00Z"), rome, today))
    }
}
