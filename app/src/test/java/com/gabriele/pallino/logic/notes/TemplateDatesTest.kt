package com.gabriele.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class TemplateDatesTest {
    private val now = LocalDateTime.of(2026, 11, 5, 14, 30)

    @Test fun theDateShortcutsInATemplateBecomeTheDate() {
        assertEquals(
            "# Meeting 2026-11-05\n\nStarted 2026-11-05 14:30.\n- [ ] Minutes by 2026-11-05",
            fillTemplateDates("# Meeting @date\n\nStarted @datetime.\n- [ ] Minutes by @DATE", now),
        )
    }

    @Test fun onlyTheShortcutsAsWordsOfTheirOwn() {
        assertEquals("@dates, @date-night, ada@date.it and @event stay", fillTemplateDates("@dates, @date-night, ada@date.it and @event stay", now))
        assertEquals("(2026-11-05)", fillTemplateDates("(@date)", now))
    }
}
