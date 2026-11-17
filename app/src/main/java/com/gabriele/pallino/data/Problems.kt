package com.gabriele.pallino.data

import java.util.logging.Level
import java.util.logging.Logger

private val log: Logger = Logger.getLogger("Pallino")

/**
 * Writes [error] down in the system log (logcat on the phone), with [what] was being done: a failure the app gets past
 * (a trash entry it can't read, a backup it can't write) can still be found. Not for what is expected to fail, as a
 * date typed wrong.
 */
fun logProblem(what: String, error: Throwable) = log.log(Level.WARNING, what, error)

/** The value, or null once the failure is written down ([logProblem]). */
fun <T> Result<T>.orNullLogged(what: String): T? = getOrElse { logProblem(what, it); null }
