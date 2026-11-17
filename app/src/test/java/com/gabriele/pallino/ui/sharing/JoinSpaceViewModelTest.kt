package com.gabriele.pallino.ui.sharing

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.sharing.FakeSharingRepository
import com.gabriele.pallino.data.sharing.SharingRefusal
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JoinSpaceViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val link = "https://cloud.example.org/invite#" + "s".repeat(43)
    private val sharing = FakeSharingRepository()
    private lateinit var messages: Messages

    private fun TestScope.model(link: String): JoinSpaceViewModel {
        messages = Messages(backgroundScope)
        val account = FakeAccountRepository().apply { account.value = CloudAccount.SignedIn("https://cloud.example.org", CloudProfile("anna@example.org", "Anna", "B")) }
        return JoinSpaceViewModel(sharing, account, messages, backgroundScope, link).also { models.put("join", it); runCurrent() }
    }

    @Test fun anOpenedLinkShowsWhereItLeadsAndTheNameIsTheAccounts() = runTest {
        val state = model(link).uiState.value
        assertEquals("Casa", state.preview?.spaceName)
        assertEquals("Anna", state.name)
        assertNull(state.problem)
    }

    @Test fun joiningAsksTheAccountWithTheNameAndSaysSo() = runTest {
        val model = model(link)
        model.onAction(JoinSpaceAction.NameChanged("Anna B."))
        model.onAction(JoinSpaceAction.Join)
        runCurrent()
        assertTrue(model.uiState.value.joined)
        assertEquals("accept $link as Anna B.", sharing.calls.last())
        assertEquals("You are in Casa", messages.current.value?.text)
    }

    @Test fun aScannedQrCodeIsTheLinkOnTheAccountsServer() = runTest {
        val model = model("pallino://invite#" + "s".repeat(43))
        assertEquals(link, model.uiState.value.link)
        assertEquals("preview $link", sharing.calls.last())
        model.onAction(JoinSpaceAction.Join)
        runCurrent()
        assertEquals("accept $link as Anna", sharing.calls.last())
    }

    @Test fun aPastedLinkIsLookedAtOnlyWhenAsked() = runTest {
        val model = model("")
        assertTrue(sharing.calls.isEmpty())
        model.onAction(JoinSpaceAction.LinkChanged(link))
        model.onAction(JoinSpaceAction.Look)
        runCurrent()
        assertEquals("Casa", model.uiState.value.preview?.spaceName)
    }

    @Test fun aUsedInvitationSaysWhatToDo() = runTest {
        sharing.refusal = SharingRefusal.Gone
        val state = model(link).uiState.value
        assertNull(state.preview)
        assertEquals("The invitation was used, revoked or is past its seven days: ask for a new one", state.problem)
    }
}
