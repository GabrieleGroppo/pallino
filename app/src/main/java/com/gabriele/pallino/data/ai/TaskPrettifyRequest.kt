package com.gabriele.pallino.data.ai

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * A task to tidy: what was written on Add ([written], as typed or heard) and what the rules of Add read in it
 * ([rules]), with what resolves it: the moment and time zone ("domani"), the times of the parts of the day ("stasera"),
 * the known places, and the user's spaces with what they are about, to tell where it belongs.
 */
data class TaskPrettifyRequest(
    val written: String,
    val rules: TaskReading,
    val now: LocalDateTime,
    val zone: ZoneId,
    val places: List<String> = emptyList(),
    val morning: LocalTime = LocalTime.of(10, 0),
    val afternoon: LocalTime = LocalTime.of(16, 0),
    val evening: LocalTime = LocalTime.of(21, 0),
    val spaces: List<PrettifySpace> = emptyList(),
)

/**
 * A space as the AI sees it to tell where a task belongs: its [name], its [prompt] (what matters there, in the user's
 * words; in a shared space, its owner's) and the names of its [projects].
 */
data class PrettifySpace(val name: String, val prompt: String = "", val projects: List<String> = emptyList())
