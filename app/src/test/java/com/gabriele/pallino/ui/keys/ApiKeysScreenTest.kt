package com.gabriele.pallino.ui.keys

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.keys.ApiKey
import com.gabriele.pallino.data.keys.ApiKeyId
import com.gabriele.pallino.data.keys.FakeApiKeyRepository
import com.gabriele.pallino.data.keys.KeyAction
import com.gabriele.pallino.data.keys.KeyGrant
import com.gabriele.pallino.data.keys.KeyKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ApiKeysScreenTest {
    @get:Rule val rule = createComposeRule()

    private val casa = Space("Casa", id = SpaceId("casa"))
    private val claude = ApiKey(ApiKeyId("k1"), "Claude", Instant.parse("2026-11-17T10:00:00Z"), null, null, false,
        listOf(KeyGrant(casa.id, mapOf(KeyKind.Task to setOf(KeyAction.Read)))))
    private val listed = ApiKeysUiState(isLoading = false, keys = listOf(claude), offer = FakeApiKeyRepository.OFFER, spaces = listOf(casa),
        today = LocalDate.of(2026, 11, 18))
    private val sent = mutableListOf<ApiKeysAction>()

    @Test fun theListSaysWhatEachKeyReachesAndOpensIt() {
        rule.setContent { ApiKeysScreen(listed, { sent += it }, onBack = {}) }
        rule.onNodeWithText("Casa: tasks").assertExists()
        rule.onNodeWithText("Never used").assertExists()
        rule.onNodeWithText("Claude").performClick()
        rule.onNodeWithText("New").performClick()
        assertEquals(listOf(ApiKeysAction.Open(claude.id), ApiKeysAction.NewKey), sent)
    }

    @Test fun aNewKeyShowsEveryActionOfEachKindAndAsksThePassword() {
        val editor = KeyEditor(access = mapOf(casa.id to mapOf(KeyKind.Task to setOf(KeyAction.Read))))
        rule.setContent { ApiKeysScreen(listed.copy(editor = editor), { sent += it }, onBack = {}) }
        rule.onNodeWithText("New key").assertExists()
        rule.onNodeWithText("Password").assertExists()
        rule.onNodeWithContentDescription("Casa, Tasks: Read").assertIsOn()
        rule.onNodeWithContentDescription("Casa, Projects: Rename").assertIsOff()
        rule.onNodeWithContentDescription("Casa, Tasks: Complete").performClick()
        assertEquals(listOf(ApiKeysAction.ActionToggled(casa.id, KeyKind.Task, KeyAction("complete"))), sent)
    }

    @Test fun aKeyBeingChangedCanBeRevokedAfterConfirming() {
        rule.setContent { ApiKeysScreen(listed.copy(editor = KeyEditor(claude)), { sent += it }, onBack = {}) }
        rule.onNodeWithText("Made yesterday · Doesn't expire").assertExists()
        rule.onNodeWithText("Password").assertDoesNotExist()
        rule.onNodeWithText("Revoke key").performClick()
        assertTrue(sent.isEmpty())
        rule.onNodeWithText("Revoke").performClick()
        assertEquals(listOf(ApiKeysAction.Revoke(claude.id)), sent)
    }

    @Test fun theSecretJustMadeStaysUntilDone() {
        rule.setContent { ApiKeysScreen(listed.copy(secret = "pallino_abc"), { sent += it }, onBack = {}) }
        rule.onNodeWithText("pallino_abc").assertExists()
        rule.onNodeWithText("Done").performClick()
        assertEquals(listOf(ApiKeysAction.SecretShown), sent)
    }
}
