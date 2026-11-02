package com.gabriele.pallino.data.ai

data class ModelState(
    val totalBytes: Long,
    val installedBytes: Long = 0,
    val downloadedBytes: Long? = null,
    val error: String? = null,
)
