package com.gabriele.pallino.logic.account

import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.settings.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SyncProfileTest {
    private val ada = CloudProfile("ada@example.com", "Ada", "Lovelace")

    private fun setUp(local: AppSettings): Triple<FakeAccountRepository, FakeSettingsRepository, SyncProfile> = runBlocking {
        val account = FakeAccountRepository(ada)
        val settings = FakeSettingsRepository().apply { this.settings.value = local }
        account.signIn("http://server", ada.email, account.password)
        Triple(account, settings, SyncProfile(account, settings))
    }

    @Test fun aNameChangedHereGoesToTheServer() = runBlocking {
        val (account, settings, sync) = setUp(AppSettings(firstName = "Ada", lastName = "Byron"))
        assertNull(sync())
        assertEquals("Byron", account.onServer!!.lastName)
        assertEquals("Byron", settings.settings.value.lastName)
    }

    @Test fun aNameChangedOnTheServerComesHereAndWinsOverOneChangedHereToo() = runBlocking {
        val (account, settings, sync) = setUp(AppSettings(firstName = "Ada", lastName = "Lovelace"))
        account.onServer = ada.copy(firstName = "Augusta")
        assertNull(sync())
        assertEquals("Augusta", settings.settings.value.firstName)
        // both changed: the server's wins
        account.onServer = ada.copy(firstName = "Augusta Ada")
        settings.updateSettings { it.copy(lastName = "King") }
        assertNull(sync())
        assertEquals(listOf("Augusta Ada", "Lovelace"), settings.observeSettings().first().let { listOf(it.firstName, it.lastName) })
        assertEquals("Lovelace", account.onServer!!.lastName)
    }

    @Test fun anEmptyLastNameStaysHereAndSignedOutNothingHappens() = runBlocking {
        val (account, settings, sync) = setUp(AppSettings(firstName = "Ada", lastName = ""))
        assertTrue(sync() is CloudError.Rejected)
        assertEquals("Lovelace", account.onServer!!.lastName)
        assertEquals("", settings.settings.value.lastName)
        account.signOut()
        assertNull(sync())
        account.failNext = CloudError.Unreachable
        account.signIn("http://server", ada.email, account.password)
        assertNull(sync()) // still signed out: the failed sign-in changed nothing
    }

    @Test fun signingInGivesProfileTheAccountsName() = runBlocking {
        val (_, settings, sync) = setUp(AppSettings(firstName = "A", lastName = ""))
        sync.takeFromServer(ada)
        assertEquals(listOf("Ada", "Lovelace"), settings.settings.value.let { listOf(it.firstName, it.lastName) })
    }
}
