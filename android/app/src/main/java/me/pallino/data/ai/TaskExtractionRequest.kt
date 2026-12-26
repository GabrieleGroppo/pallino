package me.pallino.data.ai

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * A note to find tasks in, with what resolves it: the moment and time zone ("tomorrow", "stasera"), the times of the
 * parts of the day ("domani mattina") and the people of its space. Engines that take fewer fields
 * use only what they need.
 */
data class TaskExtractionRequest(
    /** Title and body. */
    val text: String,
    val now: LocalDateTime,
    val zone: ZoneId,
    val people: List<String> = emptyList(),
    val morning: LocalTime = LocalTime.of(10, 0),
    val afternoon: LocalTime = LocalTime.of(16, 0),
    val evening: LocalTime = LocalTime.of(21, 0),
    /** For what was dictated ([RamblerProtocol]): the spaces it can go to, among which each task's is chosen. Null for a note, whose tasks are where it is. */
    val spaces: List<AiSpace>? = null,
)
