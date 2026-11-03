package com.gabriele.pallino.data.remote

import java.io.BufferedReader
import java.io.Closeable
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** An answer that stays open and is read line by line (Server-Sent Events); [close] ends it from any thread. */
interface OpenStream : Closeable {
    /** The answer's status: lines follow only for 2xx. */
    val status: Int

    /** The body of an answer that isn't 2xx. */
    val errorBody: String

    /** The next line, or null when the server has closed the stream; throws [IOException] when the connection is lost. */
    fun readLine(): String?
}

/** Opens long-lived answers, for every remote source that streams (today Pallino Cloud's events). */
fun interface EventStream {
    /** Sends [request] and waits for the answer's head; throws [IOException] when the server can't be reached. */
    fun open(request: HttpRequest): OpenStream
}

/**
 * [EventStream] on Android's HttpURLConnection. A stream silent for [readTimeoutMs] counts as lost: the server sends a
 * heartbeat every few seconds.
 */
class UrlConnectionEventStream(private val connectTimeoutMs: Int = 15_000, private val readTimeoutMs: Int = 30_000) : EventStream {
    override fun open(request: HttpRequest): OpenStream {
        val c = URL(request.url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = request.method
            c.connectTimeout = connectTimeoutMs
            c.readTimeout = readTimeoutMs
            c.useCaches = false
            request.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val status = c.responseCode
            return if (status in 200..299) {
                val reader = c.inputStream.bufferedReader(Charsets.UTF_8)
                Opened(c, status, "", reader)
            } else {
                Opened(c, status, c.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty(), null)
            }
        } catch (e: IOException) {
            c.disconnect()
            throw e
        }
    }

    private class Opened(
        private val c: HttpURLConnection,
        override val status: Int,
        override val errorBody: String,
        private val reader: BufferedReader?,
    ) : OpenStream {
        override fun readLine(): String? = reader?.readLine()
        override fun close() = c.disconnect()
    }
}
