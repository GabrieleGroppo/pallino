package com.gabriele.pallino.ui.account

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeAccountRepository
import com.gabriele.pallino.data.FakeSettingsRepository
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.account.CloudProfile
import com.gabriele.pallino.data.settings.AppSettings
import com.gabriele.pallino.logic.account.SyncProfile
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val ada = CloudProfile("ada@example.com", "Ada", "Lovelace")
    private lateinit var messages: Messages

    private fun TestScope.model(account: FakeAccountRepository, settings: FakeSettingsRepository): AccountViewModel {
        messages = Messages(backgroundScope)
        val model = AccountViewModel(settings, account, SyncProfile(account, settings), messages, backgroundScope)
        models.put("account", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    @Test fun savingTheNameSendsItToTheAccountWhenSignedIn() = runTest {
        val account = FakeAccountRepository(ada)
        val settings = FakeSettingsRepository().apply { this.settings.value = AppSettings(firstName = "Ada", lastName = "Lovelace") }
        val model = model(account, settings)
        model.onAction(AccountAction.NameSaved(" Ada ", "Byron"))
        runCurrent()
        assertEquals("Profile saved", messages.current.value?.text) // signed out: only here
        account.signIn("http://10.0.2.2:8080", ada.email, account.password)
        model.onAction(AccountAction.NameSaved("Ada", "King"))
        runCurrent()
        assertEquals("King", account.onServer!!.lastName)
        assertEquals("Profile saved, in Pallino Cloud too", messages.current.value?.text)
        // the server can't be reached: saved here all the same
        account.failNext = CloudError.Unreachable
        model.onAction(AccountAction.NameSaved("Ada", "Byron"))
        runCurrent()
        assertEquals("Byron", settings.settings.value.lastName)
        assertEquals("Saved on this phone. Pallino Cloud: The server can't be reached", messages.current.value?.text)
    }
}
