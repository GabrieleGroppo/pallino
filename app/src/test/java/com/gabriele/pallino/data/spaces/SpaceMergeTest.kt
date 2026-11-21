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
    private fun local(id: String, name: String, remote: String? = null, at: Instant = t0, empty: Boolean = false) = LocalSpace(SpaceId(id), name, 1, "", remote, at, empty)
    private fun remote(id: String, name: String, at: Instant = t0, palette: Int = 1) = RemoteSpace(id, name, palette, "", at)

    @Test fun aNameAloneJoinsNothing() {
        val here = LocalSpaces(null, listOf(local(U1, "Personal"), local("not-a-uuid", "Uni"), local("d", "Work", "W")), emptyList())
        val account = listOf(remote("P", "Personal"), remote("W", "Work"), remote("X", "Uni"))
        var n = 0
        val ids = remoteIdsFor(here, account) { "new${++n}" }
        // each goes with its own id when that can be one on the account, so that a backup restored finds it again
        assertEquals(mapOf(SpaceId(U1) to U1, SpaceId("not-a-uuid") to "new1"), ids)
    }

    @Test fun theSameIdIsTheSameSpaceWhateverItsName() {
        val here = LocalSpaces(null, listOf(local(U1, "Renamed here")), emptyList())
        assertEquals(mapOf(SpaceId(U1) to U1), remoteIdsFor(here, listOf(remote(U1, "Uni"), remote(U2, "Renamed here"))) { "new" })
    }

    @Test fun anEmptySpaceTakesTheAccountsWithItsNameOnce() {
        val here = LocalSpaces(null, listOf(local(U1, " personal ", empty = true), local(U2, "Personal", empty = true)), emptyList())
        assertEquals(mapOf(SpaceId(U1) to "P", SpaceId(U2) to U2), remoteIdsFor(here, listOf(remote("P", "Personal"))) { "new" })
    }

    @Test fun anEmptySpaceDoesNotTakeTheOneAnotherSpaceHereIs() {
        val here = LocalSpaces(null, listOf(local(U2, "Uni", empty = true), local(U1, "Uni")), emptyList())
        assertEquals(mapOf(SpaceId(U1) to U1, SpaceId(U2) to U2), remoteIdsFor(here, listOf(remote(U1, "Uni"))) { "new" })
    }

    @Test fun anIdAlreadyInUseHereIsNotUsedAgain() {
        // this space's id is what another space here is known by on the account
        val here = LocalSpaces(null, listOf(local(U1, "Uni"), local("b", "Work", U1)), emptyList())
        assertEquals(mapOf(SpaceId(U1) to "new"), remoteIdsFor(here, listOf(remote(U1, "Work"))) { "new" })
    }

    @Test fun whoTakesANumberDependsOnlyOnTheIds() {
        val a = remote("a", "Uni")
        val b = remote("b", " uni ")
        val c = remote("c", "UNI")
        val taken = remote("d", "Uni 2")
        val expected = mapOf("b" to TwinName("uni 3", "a"), "c" to TwinName("UNI 4", "a"))
        assertEquals(expected, twinNames(listOf(a, b, c, taken)))
        assertEquals(expected, twinNames(listOf(taken, c, b, a)))
        assertTrue(twinNames(listOf(a, remote("e", "Work"))).isEmpty())
    }

    @Test fun aSpaceSharedByAnotherAccountKeepsItsNameAndOneOfOursTakesTheNumber() {
        // "a" would keep the name by its id; it is this account's, and "b" isn't
        val ours = remote("a", "Personal")
        val shared = remote("b", "Personal").copy(owned = false)
        assertEquals(mapOf("a" to TwinName("Personal 2", "b")), twinNames(listOf(ours, shared)))
        assertEquals(mapOf("a" to TwinName("Personal 2", "b")), twinNames(listOf(shared, ours)))
    }

    @Test fun aNumberStaysWithinWhatTheAccountAccepts() {
        val long = "L".repeat(100)
        val name = twinNames(listOf(remote("a", long), remote("b", long))).getValue("b").name
        assertTrue(name, name.length <= 100)
        assertEquals("L".repeat(94), name)
    }

    @Test fun ofTwoWithOneNameTheHigherIdTakesANumber() {
        val here = LocalSpaces("acc", listOf(local("a", "Uni", "A"), local("b", "Uni 2", "B")), emptyList())
        val answer = RemoteSpaces(listOf(remote("B", "Uni"), remote("A", "Uni")), emptyList(), emptySet())
        assertEquals(
            listOf(SpaceSyncStep.Take(SpaceId("b"), remote("B", "Uni"), "Uni 2", "A"), SpaceSyncStep.Settle(SpaceId("a"), t0)),
            mergePlan(here, here, answer) { true },
        )
    }

    @Test fun whatArrivesWithANumberItNeedsNoLongerIsSetRight() {
        // "Uni" was taken here when this came; at the same instant the account's stands
        val here = LocalSpaces("acc", listOf(local("a", "Uni 2", "A", t1)), emptyList())
        val answer = RemoteSpaces(listOf(remote("A", "Uni", t1)), emptyList(), emptySet())
        assertEquals(listOf(SpaceSyncStep.Take(SpaceId("a"), remote("A", "Uni", t1))), mergePlan(here, here.copy(spaces = emptyList()), answer) { true })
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

    private companion object {
        const val U1 = "11111111-1111-4111-8111-111111111111"
        const val U2 = "22222222-2222-4222-8222-222222222222"
    }
}
