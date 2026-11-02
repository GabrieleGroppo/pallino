package com.gabriele.pallino.ui.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.ModelState
import com.gabriele.pallino.ui.ai.LocalModelsCard
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalModelsCardTest {
    @get:Rule val rule = createComposeRule()

    @Test fun interruptedDownloadOffersCancelAndErrorsOfferRetry() {
        var cancelled: LocalModel? = null; var retried: LocalModel? = null
        val states = mutableStateOf(mapOf(
                LocalModel.Gemma4E2B to ModelState(100, downloadedBytes = 50),
                LocalModel.Qwen3Small to ModelState(100, error = "Download failed"),
            ))
        rule.setContent { MaterialTheme {
            LocalModelsCard(states.value, { retried = it }, { model ->
                cancelled = model
                states.value = states.value + (model to states.value.getValue(model).copy(downloadedBytes = null))
            }, {})
        } }
        rule.onNodeWithText("Cancel download").performClick()
        assertEquals(LocalModel.Gemma4E2B, cancelled)
        rule.onNodeWithText("Download failed").assertExists()
        rule.onNodeWithText("Download Qwen3 0.6B").performClick()
        assertEquals(LocalModel.Qwen3Small, retried)
    }
}
