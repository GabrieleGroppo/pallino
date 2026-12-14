package me.pallino.logic.tasks

import me.pallino.data.FakeSettingsRepository
import me.pallino.data.FakeSpaceRepository
import me.pallino.data.ME
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.sharing.FakeSharingRepository
import me.pallino.data.sharing.SpaceMember
import me.pallino.data.sharing.SpaceRole
import me.pallino.data.sharing.SpaceSharing
import me.pallino.data.tid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OthersTasksTest {
    private val home = SpaceId("home")
    private val club = SpaceId("club")
    private fun task(who: String, space: SpaceId = home) = Task(tid(1), space, "Buy bread", who = who)

    @Test fun someoneElsesTaskIsLeftOutUnlessTheOwnerWantsIt() {
        val hidden = OthersTasks()
        assertTrue(hidden.hides(task("Luca")))
        // yours and nobody's stay
        assertFalse(hidden.hides(task(ME)))
        assertFalse(hidden.hides(task("")))
        // in a space you own, if you ask for them
        assertFalse(OthersTasks(showWhereOwner = true).hides(task("Luca")))
        // in one shared with you, never
        assertTrue(OthersTasks(memberOf = setOf(club), showWhereOwner = true).hides(task("Luca", club)))
        assertFalse(OthersTasks(memberOf = setOf(club), showWhereOwner = true).hides(task(ME, club)))
    }

    @Test fun theSpacesSharedWithYouAreThoseWhereYouAreAMember() = runTest {
        val spaces = FakeSpaceRepository(listOf(Space("Home", id = home), Space("Club", id = club), Space("Mine", id = SpaceId("mine"))))
        val sharing = FakeSharingRepository()
        val settings = FakeSettingsRepository()
        val observe = ObserveOthersTasks(spaces, sharing, settings)
        assertEquals(OthersTasks(), observe().first())
        sharing.spaces.value = mapOf(
            home to SpaceSharing(SpaceRole.Owner, "m1", "ada", listOf(SpaceMember("m1", "Ada", SpaceRole.Owner), SpaceMember("m2", "Luca", SpaceRole.Member))),
            club to SpaceSharing(SpaceRole.Member, "m3", "bea", listOf(SpaceMember("m4", "Bea", SpaceRole.Owner), SpaceMember("m3", "Ada", SpaceRole.Member))),
        )
        settings.updateSettings { it.copy(othersTasks = true) }
        assertEquals(OthersTasks(memberOf = setOf(club), showWhereOwner = true), observe().first())
        // without Pallino Cloud every space is yours
        assertEquals(OthersTasks(showWhereOwner = true), ObserveOthersTasks(spaces, null, settings)().first())
    }
}
