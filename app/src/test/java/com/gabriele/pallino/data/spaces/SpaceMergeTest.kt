package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The rules of the sync on their own: ids for what the account doesn't know, and what its answer does here. */
class SpaceMergeTest {
    private val t0 = Instant.parse("2026-11-03T10:00:00Z")
    private val t1 = t0.plusSeconds(60)
    private val t2 = t0.plusSeconds(120)
    private fun local(id: String, name: String, remote: String? = null, at: Instant = t0) = LocalSpace(SpaceId(id), name, 1, "", remote, at)
    private fun remote(id: String, name: String, at: Instant = t0, palette: Int = 1) = RemoteSpace(id, name, palette, "", at)

    @Test fun aSpaceTakesTheIdOfTheAccountsSpaceWithItsNameOnce() {
        val here = LocalSpaces(null, listOf(local("a", " personal "), local("b", "Personal"), local("c", "Uni"), local("d", "Work", "W")), emptyList())
        val account = listOf(remote("P", "Personal"), remote("W", "Work"), remote("X", "Uni 2"))
        var n = 0
        val ids = remoteIdsFor(here, account) { "new${++n}" }
        assertEquals(mapOf(SpaceId("a") to "P", SpaceId("b") to "new1", SpaceId("c") to "new2"), ids)
    }

    @Test fun anIdKnownForADeletionIsNotTakenAgain() {
        val here = LocalSpaces(null, listOf(local("a", "Work")), listOf(LocalDeletion(SpaceId("old"), "W", t0, pending = true)))
        assertEquals(mapOf(SpaceId("a") to "fresh"), remoteIdsFor(here, listOf(remote("W", "Work"))) { "fresh" })
    }

    @Test fun theAnswerWinsForWhatWasSentAndAChangeSinceStays() {
        val sent = LocalSpaces("acc", listOf(local("a", "Uni", "A", t1), local("b", "Work", "B", t0)), emptyList())
        // b was renamed here while the answer travelled
        val now = sent.copy(spaces = listOf(local("a", "Uni", "A", t1), local("b", "Job", "B", t2)))
        val answer = RemoteSpaces(listOf(remote("A", "University", t0), remote("B", "Office", t1), remote("C", "New", t1)), emptyList(), emptySet())
        val steps = mergePlan(now, sent, answer) { it.value == "C" }
        assertEquals(
            listOf(
                SpaceSyncStep.Take(SpaceId("a"), remote("A", "University", t0)),
                SpaceSyncStep.Take(SpaceId("C"), remote("C", "New", t1)),
            ),
            steps,
        )
    }

    @Test fun aDeletionOnTheAccountRemovesWhatDidNotChangeAfterIt() {
        val here = LocalSpaces("acc", listOf(local("a", "Uni", "A", t0), local("b", "Work", "B", t2)), emptyList())
        val sent = here.copy(spaces = listOf(local("a", "Uni", "A", t0)))
        val answer = RemoteSpaces(emptyList(), listOf(RemoteDeletion("A", t1), RemoteDeletion("B", t1)), emptySet())
        assertEquals(listOf(SpaceSyncStep.Remove(SpaceId("a"), "A", t1)), mergePlan(here, sent, answer) { true })
    }

    @Test fun deletionsHereAreAcknowledgedAndRejectedIdsForgottenFirst() {
        val gone = LocalDeletion(SpaceId("g"), "G", t1, pending = true)
        val unknown = LocalDeletion(SpaceId("u"), "U", t1, pending = true)
        val here = LocalSpaces("acc", listOf(local("a", "Uni", "A", t0)), listOf(gone, unknown))
        val answer = RemoteSpaces(listOf(remote("A", "Uni", t0)), listOf(RemoteDeletion("G", t1)), setOf("A"))
        val steps = mergePlan(here, here, answer) { true }
        assertEquals(SpaceSyncStep.Forget(SpaceId("a")), steps.first())
        assertTrue(SpaceSyncStep.Acknowledge(SpaceId("g")) in steps)
        assertTrue(SpaceSyncStep.Acknowledge(SpaceId("u")) in steps)
        assertTrue(steps.none { it is SpaceSyncStep.Take || it is SpaceSyncStep.Settle })
    }

    @Test fun theSameFieldsSettleAtTheAccountsTime() {
        val here = LocalSpaces("acc", listOf(local("a", "Uni", "A", t2)), emptyList())
        // the account clamped a clock ahead to its own time
        val answer = RemoteSpaces(listOf(remote("A", "Uni", t1)), emptyList(), emptySet())
        assertEquals(listOf(SpaceSyncStep.Settle(SpaceId("a"), t1)), mergePlan(here, here, answer) { true })
    }
}
