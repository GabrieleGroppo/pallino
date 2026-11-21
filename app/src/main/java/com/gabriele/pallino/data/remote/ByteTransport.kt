package com.gabriele.pallino.data.remote

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A request whose body is bytes (a picture), where [HttpRequest] carries text. */
class ByteRequest(val method: String, val url: String, val headers: Map<String, String> = emptyMap(), val body: ByteArray? = null)

/** An answer as bytes, with the headers asked for ([ByteTransport.send]'s caller reads the ones it needs). */
class ByteResponse(val status: Int, val body: ByteArray, val headers: Map<String, String> = emptyMap())

/**
 * One HTTP exchange of bytes, for the pictures of the notes on Pallino Cloud. The app's goes through
 * [UrlConnectionByteTransport]; tests answer as the server would.
 */
fun interface ByteTransport {
    /** Sends [request] and waits for the answer; throws [IOException] when the server can't be reached. */
    fun send(request: ByteRequest): ByteResponse
}

/**
 * [ByteTransport] on Android's HttpURLConnection, with a longer wait than the JSON routes: a picture of 10 MB on a slow
 * network takes a while, and the server gives these routes 60 s.
 */
class UrlConnectionByteTransport(private val timeoutMs: Int = 60_000) : ByteTransport {
    override fun send(request: ByteRequest): ByteResponse {
        val c = URL(request.url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = request.method
            c.connectTimeout = 15_000
            c.readTimeout = timeoutMs
            c.useCaches = false
            request.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            request.body?.let { body ->
                c.doOutput = true
                // its length goes as Content-Length, which the server asks for
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val status = c.responseCode
            val stream = if (status >= 400) c.errorStream else c.inputStream
            val headers = c.headerFields.filterKeys { it != null }.mapValues { it.value.joinToString(",") }.mapKeys { it.key.lowercase() }
            return ByteResponse(status, stream?.use { it.readBytes() } ?: ByteArray(0), headers)
        } finally {
            c.disconnect()
        }
    }
}
