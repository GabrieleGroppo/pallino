package com.gabriele.pallino.data.ai

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * A note to find tasks in, with what resolves it: the moment and time zone ("tomorrow", "stasera"), the times of the
 * parts of the day ("domani mattina"), the people of its space and the known places. Engines that take fewer fields
 * use only what they need.
 */
data class TaskExtractionRequest(
    /** Title and body. */
    val text: String,
    val now: LocalDateTime,
    val zone: ZoneId,
    val people: List<String> = emptyList(),
    val places: List<String> = emptyList(),
    val morning: LocalTime = LocalTime.of(10, 0),
    val afternoon: LocalTime = LocalTime.of(16, 0),
    val evening: LocalTime = LocalTime.of(21, 0),
)
