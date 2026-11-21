package com.gabriele.pallino.ui.keys

import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.keys.ApiKey
import com.gabriele.pallino.data.keys.KeyAction
import com.gabriele.pallino.data.keys.KeyKind
import com.gabriele.pallino.data.keys.KeyRefusal
import com.gabriele.pallino.data.keys.KeyResult
import com.gabriele.pallino.ui.common.text
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What to tell the user when the account didn't do what was asked; null when it did. */
fun KeyResult<*>.problem(): String? = when (this) {
    is KeyResult.Done -> null
    is KeyResult.Failed -> error.text()
    is KeyResult.Refused -> when (reason) {
        KeyRefusal.WrongPassword -> "Wrong password"
        KeyRefusal.TooManyKeys -> "The account has as many keys as it can: revoke one first"
        KeyRefusal.NotFound -> "The key, or a space it reaches, isn't on the account any more"
        KeyRefusal.NotOnAccount -> "A space reaches your account at the next sync: try again in a moment"
        KeyRefusal.NotAvailable -> "This server has no API keys"
    }
}

fun KeyKind.label(): String = when (this) {
    KeyKind.Task -> "Tasks"
    KeyKind.Note -> "Notes"
    KeyKind.Project -> "Projects"
}

/** The server's name of an action, for a person; one the app doesn't know yet as the server writes it. */
fun KeyAction.label(): String = when (name) {
    "read" -> "Read"
    "create" -> "Create"
    "edit" -> "Edit"
    "organize" -> "Organize"
    "rename" -> "Rename"
    "complete" -> "Complete"
    "reschedule" -> "Reschedule"
    "delete" -> "Delete"
    else -> name.replaceFirstChar { it.uppercase() }
}

fun KeyExpiry.label(): String = when (this) {
    KeyExpiry.Never -> "Never"
    KeyExpiry.Month -> "30 days"
    KeyExpiry.Quarter -> "90 days"
    KeyExpiry.Year -> "1 year"
}

/** Where [key] reaches and what: "Casa: tasks, notes · Lavoro: tasks", the spaces in the order of [spaces]. */
fun reachOf(key: ApiKey, spaces: List<Space>): String {
    val access = key.access()
    val here = spaces.filter { it.id in access }.map { s ->
        s.name + ": " + KeyKind.entries.filter { it in access.getValue(s.id) }.joinToString(", ") { it.label().lowercase() }
    }
    val elsewhere = key.otherSpaces + access.keys.count { id -> spaces.none { it.id == id } }
    val others = when (elsewhere) {
        0 -> null
        1 -> "1 space not on this phone"
        else -> "$elsewhere spaces not on this phone"
    }
    return (here + listOfNotNull(others)).joinToString(" · ").ifEmpty { "No spaces" }
}

/** When [key] was last used and until when it works: "Used today · Expires 18 Dec 2026". */
fun usageOf(key: ApiKey, today: LocalDate, zone: ZoneId): String {
    val used = key.lastUsedAt?.let { "Used " + dayOf(it, today, zone) } ?: "Never used"
    val until = when {
        key.expired -> "Expired"
        key.expiresAt != null -> "Expires " + dayOf(key.expiresAt, today, zone)
        else -> null
    }
    return listOfNotNull(used, until).joinToString(" · ")
}

/** "Made 12 Nov 2026 · Doesn't expire", for a key being changed. */
fun madeOf(key: ApiKey, today: LocalDate, zone: ZoneId): String {
    val until = when {
        key.expired -> "Expired"
        key.expiresAt != null -> "Expires " + dayOf(key.expiresAt, today, zone)
        else -> "Doesn't expire"
    }
    return "Made " + dayOf(key.createdAt, today, zone) + " · " + until
}

private fun dayOf(at: Instant, today: LocalDate, zone: ZoneId): String {
    val day = at.atZone(zone).toLocalDate()
    return when (day) {
        today -> "today"
        today.minusDays(1) -> "yesterday"
        today.plusDays(1) -> "tomorrow"
        else -> day.format(if (day.year == today.year) SAME_YEAR else OTHER_YEAR)
    }
}

private val SAME_YEAR = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val OTHER_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
