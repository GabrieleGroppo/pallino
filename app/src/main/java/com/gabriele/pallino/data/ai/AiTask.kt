package com.gabriele.pallino.data.ai

import java.time.LocalDate

data class AiTask(
    val title: String,
    val day: LocalDate? = null,
    val deadline: LocalDate? = null,
    val parent: Int? = null,
    val evidence: String,
)
