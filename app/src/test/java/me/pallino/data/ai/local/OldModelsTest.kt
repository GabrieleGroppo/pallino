package me.pallino.data.ai.local

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OldModelsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun theModelsGoWithADownloadLeftHalfwayAndNothingElse() {
        folder.newFolder("ai-models")
        listOf("ai-models/Qwen3-0.6B.litertlm", "ai-models/gemma-4-E2B-it.litertlm.part", "add-draft.json").forEach { folder.root.resolve(it).writeText("x") }
        OldModels.forget(folder.root)
        assertEquals(listOf("add-draft.json"), folder.root.list()!!.toList())
        // at every start after that there is nothing to do
        OldModels.forget(folder.root)
        assertEquals(listOf("add-draft.json"), folder.root.list()!!.toList())
    }
}
