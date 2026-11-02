package com.gabriele.pallino.data.ai.local

import com.gabriele.pallino.data.ai.LocalModel

/** Immutable revisions and LFS SHA-256s, verified against the publishers' catalog on 2026-11-02. */
internal data class ModelArtifact(val repo: String, val revision: String, val filename: String, val bytes: Long, val sha256: String) {
    val url get() = "https://huggingface.co/$repo/resolve/$revision/$filename"
}

internal fun LocalModel.artifact() = when (this) {
    LocalModel.Gemma4E2B -> ModelArtifact(
        "litert-community/gemma-4-E2B-it-litert-lm", "1caa527c1e88b55f046fcd8d2b4265606680663d",
        "gemma-4-E2B-it.litertlm", 2588147712L, "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
    )
    LocalModel.Qwen3Small -> ModelArtifact(
        "litert-community/Qwen3-0.6B", "722a0a54c1301a4b07a9856a9590d56362f0969b",
        "Qwen3-0.6B.litertlm", 613722264L, "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108",
    )
}
