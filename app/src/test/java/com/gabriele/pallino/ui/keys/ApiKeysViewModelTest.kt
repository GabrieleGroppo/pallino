package com.gabriele.pallino.ui.keys

import androidx.lifecycle.ViewModelStore
import com.gabriele.pallino.data.FakeSpaceRepository
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudError
import com.gabriele.pallino.data.keys.ApiKey
import com.gabriele.pallino.data.keys.ApiKeyId
import com.gabriele.pallino.data.keys.FakeApiKeyRepository
import com.gabriele.pallino.data.keys.KeyAction
import com.gabriele.pallino.data.keys.KeyGrant
import com.gabriele.pallino.data.keys.KeyKind
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ApiKeysViewModelTest {
    private val models = ViewModelStore()
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun cleanUp() { models.clear(); Dispatchers.resetMain() }

    private val now = Instant.parse("2026-11-18T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val casa = Space("Casa", id = SpaceId("casa"))
    private val local = Space("Only here", id = SpaceId("local"))
    private val keys = FakeApiKeyRepository().apply { grantable.value = setOf(casa.id) }
    private val claude = ApiKey(ApiKeyId("k0"), "Claude", now.minusSeconds(86_400), null, null, false,
        listOf(KeyGrant(casa.id, mapOf(KeyKind.Task to setOf(KeyAction.Read)))))
    private lateinit var messages: Messages

    private fun TestScope.model(): ApiKeysViewModel {
        messages = Messages(backgroundScope)
        val model = ApiKeysViewModel(keys, FakeSpaceRepository(listOf(casa, local)), messages, backgroundScope, clock)
        models.put("keys", model)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect {} }
        runCurrent()
        return model
    }

    /** [actions] one after the other, each seen in the state before the next. */
    private fun TestScope.act(model: ApiKeysViewModel, vararg actions: ApiKeysAction) = actions.forEach {
        model.onAction(it)
        runCurrent()
    }

    @Test fun theKeysAreListedWhenThePageOpensAndOnlySpacesOnTheAccountAreOffered() = runTest {
        keys.keys.value = listOf(claude)
        val state = model().uiState.value
        assertFalse(state.isLoading)
        assertEquals(listOf(claude), state.keys)
        assertEquals(listOf(casa), state.spaces)
        assertEquals(LocalDate.of(2026, 11, 18), state.today)
    }

    @Test fun aKeyIsMadeWithWhatWasChosenAndItsSecretIsShownUntilDone() = runTest {
        val model = model()
        act(model, ApiKeysAction.NewKey, ApiKeysAction.NameChanged("Claude\nDesktop"),
            ApiKeysAction.ActionToggled(casa.id, KeyKind.Task, KeyAction("complete")), ApiKeysAction.ExpiryChanged(KeyExpiry.Month))
        val editor = model.uiState.value.editor!!
        assertEquals("Claude Desktop", editor.name)
        assertEquals(mapOf(casa.id to mapOf(KeyKind.Task to setOf(KeyAction("complete"), KeyAction.Read))), editor.access)
        // making a key asks for the password
        assertTrue(editor.needsPassword)
        assertFalse(editor.canSave)
        act(model, ApiKeysAction.PasswordChanged(keys.password), ApiKeysAction.Save)
        val state = model.uiState.value
        assertNull(state.editor)
        assertEquals("pallino_secret1", state.secret)
        assertEquals("Claude Desktop", state.keys.single().name)
        assertEquals("create Claude Desktop until ${now.plusSeconds(30L * 86_400)} with " +
            listOf(KeyGrant(casa.id, mapOf(KeyKind.Task to setOf(KeyAction("complete"), KeyAction.Read)))), keys.calls.last())
        act(model, ApiKeysAction.SecretShown)
        assertNull(model.uiState.value.secret)
    }

    @Test fun aWrongPasswordStaysInTheEditorAndIsTypedAgain() = runTest {
        val model = model()
        act(model, ApiKeysAction.NewKey, ApiKeysAction.NameChanged("Claude"), ApiKeysAction.PasswordChanged("wrong"), ApiKeysAction.Save)
        runCurrent()
        val editor = model.uiState.value.editor!!
        assertEquals("Wrong password", editor.problem)
        assertEquals("", editor.password)
        assertFalse(editor.working)
        assertNull(model.uiState.value.secret)
        act(model, ApiKeysAction.PasswordChanged("again"))
        assertNull(model.uiState.value.editor!!.problem)
    }

    @Test fun renamingAsksNoPassword() = runTest {
        keys.keys.value = listOf(claude)
        val model = model()
        act(model, ApiKeysAction.Open(claude.id), ApiKeysAction.NameChanged("Claude Code"))
        val editor = model.uiState.value.editor!!
        assertFalse(editor.needsPassword)
        assertTrue(editor.canSave)
        act(model, ApiKeysAction.Save)
        runCurrent()
        assertEquals("edit k0 name Claude Code grants null", keys.calls.last())
        assertEquals("Claude Code", model.uiState.value.keys.single().name)
        assertNull(model.uiState.value.editor)
        assertEquals("“Claude Code” saved", messages.current.value?.text)
    }

    @Test fun changingWhatAKeyMayDoAsksThePassword() = runTest {
        keys.keys.value = listOf(claude)
        val model = model()
        act(model, ApiKeysAction.Open(claude.id))
        assertFalse(model.uiState.value.editor!!.canSave)
        act(model, ApiKeysAction.ActionToggled(casa.id, KeyKind.Note, KeyAction.Create))
        assertTrue(model.uiState.value.editor!!.needsPassword)
        assertFalse(model.uiState.value.editor!!.canSave)
        // put back as it was: nothing to save
        act(model, ApiKeysAction.ActionToggled(casa.id, KeyKind.Note, KeyAction.Create))
        assertFalse(model.uiState.value.editor!!.accessChanged)
        act(model, ApiKeysAction.ActionToggled(casa.id, KeyKind.Task, KeyAction("delete")), ApiKeysAction.PasswordChanged(keys.password), ApiKeysAction.Save)
        runCurrent()
        assertEquals(setOf(KeyAction.Read, KeyAction("delete")), model.uiState.value.keys.single().grants.single().actions[KeyKind.Task])
    }

    @Test fun revokingTakesTheKeyAway() = runTest {
        keys.keys.value = listOf(claude)
        val model = model()
        act(model, ApiKeysAction.Open(claude.id), ApiKeysAction.Revoke(claude.id))
        runCurrent()
        assertTrue(model.uiState.value.keys.isEmpty())
        assertNull(model.uiState.value.editor)
        assertEquals("“Claude” revoked", messages.current.value?.text)
    }

    @Test fun aListThatCantBeReadSaysWhyAndIsAskedAgain() = runTest {
        keys.failure = CloudError.Unreachable
        keys.keys.value = listOf(claude)
        val model = model()
        assertEquals("The server can't be reached", model.uiState.value.problem)
        keys.failure = null
        act(model, ApiKeysAction.Reload)
        runCurrent()
        assertNull(model.uiState.value.problem)
        assertEquals(listOf(claude), model.uiState.value.keys)
    }

    @Test fun whatAKeyReachesAndWhenItWasUsedAreSaid() {
        val today = LocalDate.of(2026, 11, 18)
        val key = claude.copy(
            grants = listOf(KeyGrant(casa.id, mapOf(KeyKind.Note to setOf(KeyAction.Read), KeyKind.Task to setOf(KeyAction.Read)))),
            otherSpaces = 1, lastUsedAt = now, expiresAt = Instant.parse("2027-01-05T10:00:00Z"),
        )
        assertEquals("Casa: tasks, notes · 1 space not on this phone", reachOf(key, listOf(casa)))
        assertEquals("Used today · Expires 5 Jan 2027", usageOf(key, today, ZoneOffset.UTC))
        assertEquals("Never used · Expired", usageOf(key.copy(lastUsedAt = null, expired = true), today, ZoneOffset.UTC))
        assertEquals("No spaces", reachOf(key.copy(grants = emptyList(), otherSpaces = 0), listOf(casa)))
        assertEquals("Made yesterday · Doesn't expire", madeOf(claude, today, ZoneOffset.UTC))
    }
}
